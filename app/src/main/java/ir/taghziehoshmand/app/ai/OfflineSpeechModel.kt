package ir.taghziehoshmand.app.ai

import android.app.DownloadManager
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * موتور تشخیص گفتار کاملاً آفلاین فارسی (Vosk) — نسخهٔ ۱.۵.۳
 *
 * مدل سبک فارسی vosk-model-small-fa-0.42 (حدود ۵۳ مگابایت) به‌صورت «اختیاری» و با درخواست خود کاربر
 * دانلود و روی دستگاه نصب می‌شود (نسخهٔ ۱.۱۲.۱ — جایگزین مدل بزرگ ۱٫۷ گیگابایتی)؛ پس از آن ثبت صوتی غذا بدون اینترنت و
 * بدون سرویس گفتار گوگل (که روی بسیاری از گوشی‌ها خطا می‌دهد) کار می‌کند.
 *
 * جریان کار:
 *  ۱) startDownload → دانلود با DownloadManager سیستم (ادامه در پس‌زمینه + نوتیفیکیشن)
 *  ۲) unpack خودکار پس از اتمام دانلود + حذف فایل زیپ برای آزادسازی فضا
 *  ۳) startListeningAsync → تشخیص روی دستگاه با موتور Vosk
 *     (onPartial: جملهٔ در حال شنیده‌شدن، onFinal: پایان گفتار کاربر)
 */
object OfflineSpeechModel {

    private const val MODEL_NAME = "vosk-model-small-fa-0.42"
    private const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-fa-0.42.zip"
    const val MODEL_SIZE_BYTES = 53_431_220L // حجم فایل زیپ — حدود ۵۳ مگابایت
    // نسخهٔ ۱.۹: SHA-256 واقعی فایل رسمی (اگر خالی باشد، فقط اندازه + CRC استخراج بررسی می‌شود)
    // نسخهٔ ۱.۱۲.۱: SHA-256 مدل سبک رسمی vosk-model-small-fa-0.42
    private const val EXPECTED_SHA256 = "977cb5faa538f3a835ccfd35f5f6d8284b5c450b89c700b9bd4736b66536ad46"
    // مدل بزرگ ۱٫۷ گیگابایتی نسخه‌های قبل از ۱.۱۲.۱ — پس از ارتقا یک‌بار حذف می‌شود
    private const val LEGACY_MODEL_NAME = "vosk-model-fa-0.42"
    private const val PREFS_NAME = "vosk_offline_prefs"
    private const val KEY_DOWNLOAD_ID = "download_id"
    private const val KEY_READY = "model_ready"
    private const val KEY_LEGACY_CLEANED = "legacy_big_model_cleaned"

    sealed class Status {
        object Idle : Status()
        data class Downloading(val downloaded: Long, val total: Long) : Status()
        data class Unpacking(val done: Long, val total: Long) : Status()
        object Ready : Status()
        data class Error(val message: String) : Status()
    }

    private class Callbacks(
        val onReady: () -> Unit,
        val onPartial: (String) -> Unit,
        val onFinal: (String) -> Unit,
        val onError: (String) -> Unit
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status

    @Volatile private var voskModel: Model? = null
    @Volatile private var speechService: SpeechService? = null
    @Volatile private var callbacks: Callbacks? = null
    @Volatile private var unpacking = false
    private val utterances = ArrayDeque<String>()

    // ===== وضعیت مدل =====

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** پوشهٔ اصلی مدل — حافظهٔ خارجی مخصوص اپ (بدون نیاز به مجوز) */
    private fun rootDir(context: Context): File =
        context.getExternalFilesDir(null) ?: context.filesDir

    fun modelDir(context: Context): File = File(rootDir(context), MODEL_NAME)
    private fun zipFile(context: Context): File = File(rootDir(context), "$MODEL_NAME.zip")

    /** آیا مدل دانلود و آمادهٔ استفاده است؟ */
    fun isReady(context: Context): Boolean {
        val appCtx = context.applicationContext
        if (prefs(appCtx).getBoolean(KEY_READY, false) && modelDir(appCtx).isDirectory) return true
        val dir = modelDir(appCtx)
        val ok = dir.isDirectory && (
            File(dir, "am/final.mdl").isFile ||
                File(dir, "conf/model.conf").isFile ||
                File(dir, "graph/HCLG.fst").isFile
            )
        if (ok) prefs(appCtx).edit().putBoolean(KEY_READY, true).apply()
        return ok
    }

    /** فضای خالی موجود روی محل نصب مدل */
    fun freeSpaceBytes(context: Context): Long {
        val dir = rootDir(context)
        return if (dir.exists() || dir.mkdirs()) dir.usableSpace else 0L
    }

    // ===== دانلود و آماده‌سازی =====

    /** شروع دانلود مدل؛ اگر دانلود قبلی در جریان باشد همان ادامه می‌یابد */
    fun startDownload(context: Context): Boolean {
        val appCtx = context.applicationContext
        if (isReady(appCtx)) {
            _status.value = Status.Ready
            return true
        }
        val cur = _status.value
        if (cur is Status.Downloading || cur is Status.Unpacking) return true

        migrateLegacyModel(appCtx)
        val free = freeSpaceBytes(appCtx)
        if (free < MODEL_SIZE_BYTES + 500_000_000L) {
            _status.value = Status.Error(
                "فضای خالی گوشی کافی نیست؛ حدود ۵۵۰ مگابایت فضا لازم است. فضای آزاد فعلی: ${(free / 1_000_000L)} مگابایت"
            )
            return false
        }
        val dm = appCtx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (dm == null) {
            _status.value = Status.Error("سرویس دانلود سیستم در دسترس نیست")
            return false
        }
        // ادامهٔ دانلود قبلی در صورت وجود
        val savedId = prefs(appCtx).getLong(KEY_DOWNLOAD_ID, -1L)
        if (savedId != -1L && queryStatus(appCtx, savedId) != null) {
            _status.value = Status.Downloading(0, MODEL_SIZE_BYTES)
            watch(appCtx, savedId)
            return true
        }
        prefs(appCtx).edit().remove(KEY_DOWNLOAD_ID).apply()

        val request = DownloadManager.Request(Uri.parse(MODEL_URL)).apply {
            setTitle("مدل گفتار آفلاین فارسی — تغذیه هوشمند")
            setDescription("دانلود یک‌بارهٔ موتور تشخیص گفتار روی دستگاه")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(appCtx, null, "$MODEL_NAME.zip")
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
        }
        val id = try {
            dm.enqueue(request)
        } catch (e: Exception) {
            _status.value = Status.Error("شروع دانلود ناموفق بود: ${e.message ?: "خطای نامشخص"}")
            return false
        }
        prefs(appCtx).edit().putLong(KEY_DOWNLOAD_ID, id).apply()
        _status.value = Status.Downloading(0, MODEL_SIZE_BYTES)
        watch(appCtx, id)
        return true
    }

    /** لغو دانلود در جریان */
    fun cancelDownload(context: Context) {
        val appCtx = context.applicationContext
        val id = prefs(appCtx).getLong(KEY_DOWNLOAD_ID, -1L)
        if (id != -1L) {
            runCatching {
                val dm = appCtx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                dm?.remove(id)
            }
            prefs(appCtx).edit().remove(KEY_DOWNLOAD_ID).apply()
        }
        _status.value = Status.Idle
    }

    /** حذف کامل مدل از دستگاه */
    fun deleteModel(context: Context) {
        cancelInternal()
        runCatching { voskModel?.close() }
        voskModel = null
        runCatching { modelDir(context).deleteRecursively() }
        runCatching { zipFile(context).delete() }
        prefs(context.applicationContext).edit().putBoolean(KEY_READY, false).remove(KEY_DOWNLOAD_ID).apply()
        _status.value = Status.Idle
    }

    /** نسخهٔ ۱.۱۲.۱: حذف یک‌بارهٔ مدل بزرگ ۱٫۷ گیگابایتی نسخه‌های قبلی — با ارتقای اپ خودکار انجام می‌شود */
    private fun migrateLegacyModel(context: Context) {
        val appCtx = context.applicationContext
        val p = prefs(appCtx)
        if (p.getBoolean(KEY_LEGACY_CLEANED, false)) return
        p.edit().putBoolean(KEY_LEGACY_CLEANED, true).apply()
        val root = rootDir(appCtx)
        runCatching { File(root, "$LEGACY_MODEL_NAME.zip").delete() }
        runCatching { File(root, LEGACY_MODEL_NAME).deleteRecursively() }
    }

    /**
     * اگر دانلود قبلی تمام شده ولی هنوز باز نشده (یا اپ وسط کار بسته شده)،
     * فرایند را از همان‌جا ادامه می‌دهد — در LaunchedEffect صفحهٔ تنظیمات صدا زده می‌شود.
     */
    fun resumePending(context: Context) {
        val appCtx = context.applicationContext
        migrateLegacyModel(appCtx)
        if (isReady(appCtx)) {
            if (_status.value != Status.Ready) _status.value = Status.Ready
            return
        }
        val id = prefs(appCtx).getLong(KEY_DOWNLOAD_ID, -1L)
        if (id == -1L) return
        val cur = _status.value
        if (cur is Status.Downloading || cur is Status.Unpacking) return
        when (queryStatus(appCtx, id)) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                _status.value = Status.Unpacking(0, MODEL_SIZE_BYTES)
                scope.launch { unpack(appCtx, id, MODEL_SIZE_BYTES) }
            }
            DownloadManager.STATUS_RUNNING,
            DownloadManager.STATUS_PENDING,
            DownloadManager.STATUS_PAUSED -> {
                _status.value = Status.Downloading(0, MODEL_SIZE_BYTES)
                watch(appCtx, id)
            }
            DownloadManager.STATUS_FAILED -> {
                prefs(appCtx).edit().remove(KEY_DOWNLOAD_ID).apply()
                _status.value = Status.Error("دانلود قبلی ناموفق بود؛ دوباره تلاش کنید")
            }
        }
    }

    private fun queryStatus(context: Context, id: Long): Int? {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return null
        val c = dm.query(DownloadManager.Query().setFilterById(id))
        return c?.use {
            if (it.moveToFirst()) it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) else null
        }
    }

    /** پایش پیشرفت دانلود و باز کردن بسته پس از پایان */
    private fun watch(context: Context, id: Long) {
        scope.launch {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            if (dm == null) {
                _status.value = Status.Error("سرویس دانلود سیستم در دسترس نیست")
                return@launch
            }
            var iterations = 0
            while (iterations++ < 60 * 60 * 8) { // حداکثر ۸ ساعت پایش
                val c = dm.query(DownloadManager.Query().setFilterById(id))
                var handled = false
                if (c != null) c.use {
                    if (it.moveToFirst()) {
                        handled = true
                        val st = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val soFar = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                            .takeIf { t -> t > 0 } ?: MODEL_SIZE_BYTES
                        when (st) {
                            DownloadManager.STATUS_SUCCESSFUL -> {
                                unpack(context, id, total)
                                return@launch
                            }
                            DownloadManager.STATUS_FAILED -> {
                                prefs(context).edit().remove(KEY_DOWNLOAD_ID).apply()
                                _status.value = Status.Error("دانلود ناموفق بود؛ اتصال اینترنت را بررسی کنید و دوباره تلاش کنید")
                                return@launch
                            }
                            DownloadManager.STATUS_PENDING -> _status.value = Status.Downloading(0, total)
                            else -> _status.value = Status.Downloading(soFar, total)
                        }
                    }
                }
                if (!handled) {
                    // رکورد دانلود حذف شده است (لغو دستی از نوار سیستم)
                    prefs(context).edit().remove(KEY_DOWNLOAD_ID).apply()
                    if (_status.value is Status.Downloading) _status.value = Status.Idle
                    return@launch
                }
                delay(1_000)
            }
        }
    }

    /** صحت‌سنجی اندازهٔ دقیق و SHA-256 فایل زیپ (نسخهٔ ۱.۹) — استخراج با ZipInputStream خودش CRC ورودی‌ها را چک می‌کند */
    private fun verifyModelZip(ctx: Context, downloadId: Long) {
        val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        val local = zipFile(ctx).takeIf { it.isFile }
        val target = dm?.getUriForDownloadedFile(downloadId)
            ?: (local?.let { android.net.Uri.fromFile(it) })
            ?: return
        ctx.contentResolver.openInputStream(target)?.use { input ->
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            var size = 0L
            val buf = ByteArray(1 shl 20)
            while (true) {
                val r = input.read(buf)
                if (r < 0) break
                if (r > 0) { digest.update(buf, 0, r); size += r }
            }
            if (EXPECTED_SHA256.isNotBlank()) {
                val hex = digest.digest().joinToString("") { "%02x".format(it) }
                require(hex == EXPECTED_SHA256) { "sha256 mismatch: $hex" }
            } else {
                require(size == MODEL_SIZE_BYTES) { "size mismatch: $size" }
            }
        }
    }

    /** باز کردن بستهٔ زیپ مدل (استریم‌شده — مصرف کم حافظه) + حذف زیپ پس از موفقیت */
    private suspend fun unpack(context: Context, downloadId: Long, totalBytes: Long) {
        if (unpacking) return
        unpacking = true
        try {
            val appCtx = context.applicationContext
            // نسخهٔ ۱.۹: صحت‌سنجی فایل زیپ پیش از استخراج — اندازهٔ دقیق + SHA-256 رسمی
            runCatching { verifyModelZip(appCtx, downloadId) }.onFailure {
                cleanupDownload(appCtx, downloadId)
                _status.value = Status.Error("فایل دانلودشده کامل یا سالم نیست؛ لطفاً دانلود را دوباره انجام دهید")
                return
            }
            if (isReady(appCtx)) {
                cleanupDownload(appCtx, downloadId)
                _status.value = Status.Ready
                return
            }
            _status.value = Status.Unpacking(0, totalBytes)
            val dm = appCtx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            val uri = dm?.getUriForDownloadedFile(downloadId)
            val localZip = zipFile(appCtx)
            val input: InputStream = when {
                uri != null -> appCtx.contentResolver.openInputStream(uri)
                localZip.isFile -> localZip.inputStream()
                else -> null
            } ?: throw IOException("فایل دانلودشده پیدا نشد")

            val root = rootDir(appCtx).apply { mkdirs() }.canonicalFile
            var written = 0L
            var lastReport = 0L
            ZipInputStream(input.buffered(1024 * 1024)).use { zip ->
                val buf = ByteArray(1024 * 1024)
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    if (name.contains("..")) { zip.closeEntry(); continue } // محافظت zip-slip
                    val out = File(root, name)
                    if (!out.canonicalPath.startsWith(root.canonicalPath)) { zip.closeEntry(); continue }
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { fo ->
                            while (true) {
                                val n = zip.read(buf, 0, buf.size)
                                if (n <= 0) break
                                fo.write(buf, 0, n)
                                written += n
                            }
                        }
                        if (written - lastReport >= 32L * 1024 * 1024) {
                            lastReport = written
                            _status.value = Status.Unpacking(written, totalBytes)
                        }
                    }
                    zip.closeEntry()
                }
            }
            // اگر محتوای زیپ داخل یک پوشهٔ تودرتو باز شد، به جای استاندارد منتقل می‌کنیم
            if (!modelDir(appCtx).isDirectory) {
                val nested = root.listFiles()?.filter {
                    it.isDirectory && it.name.startsWith("vosk-model")
                } ?: emptyList()
                if (nested.size == 1) nested[0].renameTo(modelDir(appCtx))
            }
            if (!isReady(appCtx)) throw IOException("ساختار فایل‌های مدل معتبر نیست")
            prefs(appCtx).edit().putBoolean(KEY_READY, true).apply()
            cleanupDownload(appCtx, downloadId)
            runCatching { localZip.delete() }
            _status.value = Status.Ready
        } catch (e: Exception) {
            _status.value = Status.Error("آماده‌سازی مدل ناموفق بود: ${e.message ?: "خطای نامشخص"}")
        } finally {
            unpacking = false
        }
    }

    private fun cleanupDownload(context: Context, downloadId: Long) {
        runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            dm?.remove(downloadId)
        }
        prefs(context).edit().remove(KEY_DOWNLOAD_ID).apply()
    }

    // ===== تشخیص گفتار روی دستگاه =====

    private suspend fun ensureModel(appCtx: Context): Model = withContext(Dispatchers.IO) {
        val existing = voskModel
        if (existing != null) return@withContext existing
        LibVosk.setLogLevel(LogLevel.WARNINGS)
        Model(modelDir(appCtx).absolutePath).also { voskModel = it }
    }

    fun isListening(): Boolean = speechService != null

    /**
     * شروع تشخیص گفتار آفلاین — مدل باید قبلاً دانلود شده باشد.
     * بارگذاری مدل چند ثانیه طول می‌کشد؛ پس از آماده‌شدن onReady صدا زده می‌شود.
     * onPartial: جملهٔ در حال شنیده‌شدن (جمع همهٔ عبارت‌های گفت‌شده).
     * onFinal: پایان گفتار (توقف توسط کاربر) — متن کامل شنیده‌شده.
     * بازخوردها روی thread اصلی ارسال می‌شوند.
     */
    fun startListeningAsync(
        context: Context,
        onReady: () -> Unit,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val appCtx = context.applicationContext
        if (!isReady(appCtx)) {
            onError("مدل گفتار آفلاین هنوز دانلود نشده است")
            return
        }
        cancelInternal()
        val cb = Callbacks(onReady, onPartial, onFinal, onError)
        callbacks = cb
        synchronized(utterances) { utterances.clear() }
        scope.launch {
            try {
                val model = ensureModel(appCtx)
                val recognizer = Recognizer(model, 16000.0f)
                runCatching { recognizer.setWords(false) }
                val svc = SpeechService(recognizer, 16000.0f)
                callbacks = cb
                val started = svc.startListening(listener)
                if (callbacks !== cb) {
                    // کاربر در فاصلهٔ بارگذاری مدل، فرایند را لغو کرده است
                    svc.shutdown()
                    return@launch
                }
                if (!started) {
                    callbacks = null
                    svc.shutdown()
                    cb.onError("میکروفن در دسترس نیست؛ اگر برنامهٔ دیگری از آن استفاده می‌کند ببندید و دوباره تلاش کنید.")
                } else {
                    speechService = svc
                    cb.onReady()
                }
            } catch (e: Exception) {
                callbacks = null
                speechService = null
                cb.onError("شروع تشخیص گفتار آفلاین ناموفق بود: ${e.message ?: "میکروفن در دسترس نیست"}")
            }
        }
    }

    /** پایان گفتار توسط کاربر — نتیجهٔ نهایی از طریق onFinal برمی‌گردد */
    fun stopListening() {
        val svc = speechService ?: run {
            callbacks = null
            return
        }
        speechService = null
        scope.launch {
            runCatching { svc.stop() }      // نتیجهٔ نهایی به listener داده می‌شود
            runCatching { svc.shutdown() }
        }
    }

    /** توقف بدون تحویل نتیجهٔ نهایی */
    private fun cancelInternal() {
        val svc = speechService ?: return
        speechService = null
        scope.launch {
            runCatching { svc.cancel() }
            runCatching { svc.shutdown() }
        }
    }

    private fun accumulated(): String = synchronized(utterances) { utterances.joinToString("، ") }

    private fun pushUtterance(t: String) {
        if (t.isNotBlank()) synchronized(utterances) { utterances.addLast(t.trim()) }
    }

    private fun textOf(json: String, key: String): String = runCatching {
        JSONObject(json).optString(key, "").trim()
    }.getOrDefault("")

    private val listener = object : RecognitionListener {
        override fun onPartialResult(hypothesis: String) {
            val cb = callbacks ?: return
            val t = textOf(hypothesis, "partial")
            if (t.isNotBlank()) {
                val acc = accumulated()
                cb.onPartial((if (acc.isNotBlank()) "$acc، " else "") + t)
            }
        }

        override fun onResult(hypothesis: String) {
            val cb = callbacks ?: return
            val t = textOf(hypothesis, "text")
            if (t.isNotBlank()) {
                pushUtterance(t)
                cb.onPartial(accumulated())
            }
        }

        override fun onFinalResult(hypothesis: String) {
            val cb = callbacks ?: return
            val t = textOf(hypothesis, "text")
            pushUtterance(t)
            val all = accumulated()
            callbacks = null
            synchronized(utterances) { utterances.clear() }
            cancelInternal()
            cb.onFinal(all)
        }

        override fun onError(exception: Exception) {
            val cb = callbacks
            val all = accumulated()
            callbacks = null
            synchronized(utterances) { utterances.clear() }
            cancelInternal()
            if (all.isNotBlank()) cb?.onFinal(all)
            else cb?.onError("خطای تشخیص گفتار: ${exception.message ?: "نامشخص"}")
        }

        override fun onTimeout() {
            val cb = callbacks
            val all = accumulated()
            callbacks = null
            synchronized(utterances) { utterances.clear() }
            cancelInternal()
            cb?.onFinal(all)
        }
    }
}
