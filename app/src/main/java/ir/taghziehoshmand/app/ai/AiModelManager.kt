package ir.taghziehoshmand.app.ai

import android.content.Context
import android.net.ConnectivityManager
import android.os.StatFs
import ir.taghziehoshmand.app.core.Fa
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * مدیریت دانلود اختیاری «مدل هوشمند پیشرفته» (~۱٫۶ گیگابایت) — نسخهٔ ۱.۶
 *
 * مدل Qwen2.5-1.5B-Instruct (قالب رسمی .task برای MediaPipe) از مخزن رسمی Google AI Edge
 * (litert-community) دانلود می‌شود؛ کاملاً اختیاری است و اپ بدون آن هم کامل کار می‌کند.
 *
 * جدید در نسخهٔ ۱.۶ — «دانلود قابل‌ادامه»:
 *  • دانلود با HTTP Range انجام می‌شود: هر بار اتصال قطع شود (اینترنت، برداشتن گوشی،
 *    بسته‌شدن اپ) فایل نیمه‌کاره در «.part» باقی می‌ماند و تلاش بعدی دقیقاً از همان
 *    بایتِ توقف ادامه می‌یابد؛ هیچ‌گاه از صفر شروع نمی‌شود.
 *  • پس از هر قطع‌شدگی، خودکار با تاخیر کوتاه دوباره تلاش می‌شود (بدون نیاز به لمس دکمه)
 *    تا وقتی دانلود کامل شود یا کاربر آن را لغو کند.
 *  • در حالت «فقط Wi-Fi» اگر اینترنت دیتای موبایل باشد، دانلود مکث و با برگشتن Wi-Fi
 *    خودکار ادامه می‌یابد (دکمهٔ «ادامه با دیتا» هم بدون از نو شروع‌کردن، همان دانلود را ادامه می‌دهد).
 *  • ریدایرکت‌های Hugging Face به CDN به‌صورت دستی مدیریت می‌شود تا هدر Range در هر
 *    مرحله حفظ بماند.
 */
object AiModelManager {

    /** مسیر مدل روی سرور — همهٔ سرورها (اصلی و آینه) همین مسیر را ارائه می‌دهند */
    private const val MODEL_PATH =
        "/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task"

    /**
     * سرورهای دانلود (نسخهٔ ۱.۷) — پیش از شروع، هر سرور با یک نمونهٔ کوچک سنجیده
     * می‌شود و سریع‌ترین خودکار انتخاب می‌گردد. اگر یکی وسط کار خطا بدهد، دانلود
     * با همان فایل نیمه‌کاره و همان Range بی‌وقفه روی سرور بعدی ادامه می‌یابد.
     */
    val DOWNLOAD_SERVERS = listOf(
        "https://hf-mirror.com" to "آینهٔ hf-mirror",
        "https://huggingface.co" to "سرور اصلی Hugging Face"
    )

    /** سازگاری با مراجع قدیمی — URL سرور اصلی */
    const val MODEL_URL =
        "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task"
    const val MODEL_FILE_NAME = "qwen2.5-1.5b-instruct.task"
    const val MODEL_SIZE_FA = "۱٫۶ گیگابایت"
    const val MODEL_SIZE_BYTES = 1_598_556_720L

    /** حداقل فضای آزاد برای دانلود + فضای کار */
    const val MIN_FREE_BYTES = 4L * 1024 * 1024 * 1024

    private const val MIN_VALID_MODEL_BYTES = 1_000_000_000L
    private const val PART_SUFFIX = ".part"
    private const val MAX_REDIRECTS = 5
    private const val MAX_ATTEMPTS = 40

    fun modelDir(context: Context): File {
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        return File(root, "ai")
    }

    fun modelFile(context: Context): File = File(modelDir(context), MODEL_FILE_NAME)

    /** فایل نیمه‌کارهٔ دانلود — در همین فایل «ادامه» نوشته می‌شود */
    private fun partFile(context: Context): File = File(modelDir(context), MODEL_FILE_NAME + PART_SUFFIX)

    /** آیا مدل آمادهٔ استفاده است؟ (فایل موجود و حجم کافی) */
    fun isModelReady(context: Context): Boolean {
        val f = modelFile(context)
        return f.exists() && f.length() >= MIN_VALID_MODEL_BYTES
    }

    fun freeBytes(context: Context): Long = try {
        val dir = modelDir(context).apply { mkdirs() }
        StatFs(dir.absolutePath).availableBytes
    } catch (e: Exception) {
        0L
    }

    enum class State { NOT_STARTED, DOWNLOADING, WAITING_FOR_NETWORK, DONE, FAILED }

    data class Progress(
        val state: State,
        val bytes: Long,
        val total: Long,
        val reasonFa: String? = null
    ) {
        val percent: Int
            get() = if (total > 0) ((bytes * 100) / total).toInt().coerceIn(0, 100) else 0
    }

    // ===== وضعیت زندهٔ دانلود (منبع حقیقت در حین اجرا) =====
    @Volatile private var live: Progress? = null
    @Volatile private var allowMeteredNow = false
    // سرور انتخابی نشست جاری — سریع‌ترین پروب‌شده؛ در خطا به سرور بعدی می‌رود
    @Volatile private var preferredServer = 0
    @Volatile private var serverProbed = false
    @Volatile var activeServerFa: String? = null
        private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var job: Job? = null

    private fun currentBytes(context: Context): Long = try {
        val p = partFile(context)
        if (p.exists()) p.length() else 0L
    } catch (e: Exception) {
        0L
    }

    /** وضعیت جاری — برای پایش دوره‌ای UI (هر ثانیه) */
    fun progress(context: Context): Progress {
        val f = modelFile(context)
        if (f.exists() && f.length() >= MIN_VALID_MODEL_BYTES) {
            return Progress(State.DONE, f.length(), MODEL_SIZE_BYTES)
        }
        live?.let { if (job?.isActive == true || it.state == State.DONE || it.state == State.FAILED) return it }
        // اپ بسته شده و فایل نیمه‌کاره مانده است — «ادامه از همان نقطه» ممکن است
        val bytes = currentBytes(context)
        if (bytes > 0) {
            return Progress(
                State.FAILED, bytes, MODEL_SIZE_BYTES,
                "دانلود نیمه‌کاره متوقف شده (${Fa.num((bytes / 1_000_000L).toInt())} مگابایت) — با «تلاش دوباره» از همان‌جا ادامه می‌یابد، نه از صفر"
            )
        }
        return Progress(State.NOT_STARTED, 0, 0)
    }

    /**
     * شروع یا ادامهٔ دانلود.
     * اگر دانلودی در جریان است فقط سیاست شبکه به‌روز می‌شود (بدون شکستن دانلود).
     * فایل نیمه‌کارهٔ قبلی هرگز حذف نمی‌شود — با Range از همان بایت ادامه می‌یابد.
     */
    fun startDownload(context: Context, allowMetered: Boolean): Long {
        val appCtx = context.applicationContext
        // اگر دانلودی فعال است، فقط اجازهٔ دیتای موبایل به‌روزرسانی شود — ادامهٔ همان دانلود
        if (job?.isActive == true) {
            allowMeteredNow = allowMetered
            live = Progress(State.DOWNLOADING, currentBytes(appCtx), MODEL_SIZE_BYTES, null)
            return 1
        }
        if (isModelReady(appCtx)) {
            live = Progress(State.DONE, MODEL_SIZE_BYTES, MODEL_SIZE_BYTES, null)
            return 1
        }
        modelDir(appCtx).apply { mkdirs() }
        if (freeBytes(appCtx) < MIN_FREE_BYTES) {
            live = Progress(
                State.FAILED, currentBytes(appCtx), MODEL_SIZE_BYTES,
                "فضای خالی کمتر از ۴ گیگابایت است؛ کمی فضا آزاد کنید و دوباره تلاش کنید"
            )
            return 1
        }
        allowMeteredNow = allowMetered
        val bytes = currentBytes(appCtx)
        live = if (bytes > 0)
            Progress(State.DOWNLOADING, bytes, MODEL_SIZE_BYTES, "ادامه از نقطهٔ توقف…")
        else
            Progress(State.DOWNLOADING, 0, MODEL_SIZE_BYTES, null)
        job = scope.launch { downloadLoop(appCtx) }
        return 1
    }

    /** حلقهٔ دانلود با تلاش مجدد خودکار پس از هر قطع‌شدگی — همیشه از نقطهٔ توقف ادامه می‌دهد */
    private suspend fun downloadLoop(context: Context) {
        var attempt = 0
        while (coroutineContext.isActive) {
            try {
                if (!allowMeteredNow && isMetered(context)) {
                    live = Progress(
                        State.WAITING_FOR_NETWORK, currentBytes(context), MODEL_SIZE_BYTES,
                        "در انتظار Wi-Fi… برای ادامه با دیتا، «ادامه با دیتا» را بزنید"
                    )
                    delay(4000)
                    continue
                }
                downloadOnceMulti(context)
                return // دانلود کامل و فایل نهایی آماده شد
            } catch (e: Exception) {
                if (!coroutineContext.isActive) return // لغو شده (حذف مدل) — بی‌صدا
                attempt++
                val bytes = currentBytes(context)
                if (attempt >= MAX_ATTEMPTS) {
                    live = Progress(
                        State.FAILED, bytes, MODEL_SIZE_BYTES,
                        "اتصال پایدار نشد — با «تلاش دوباره» از نقطهٔ ${Fa.num((bytes / 1_000_000L).toInt())} مگابایتی ادامه می‌یابد"
                    )
                    return
                }
                live = Progress(
                    State.WAITING_FOR_NETWORK, bytes, MODEL_SIZE_BYTES,
                    "اینترنت قطع شد؛ چند ثانیه دیگر خودکار از نقطهٔ توقف ادامه می‌دهیم…"
                )
                delay((3000L * attempt).coerceAtMost(30_000L))
            }
        }
    }

    private fun isMetered(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.isActiveNetworkMetered
    }.getOrDefault(false)

    /**
     * یک مرحلهٔ کامل دانلود (مسدودکننده، روی IO):
     *  - اگر فایل نیمه‌کاره به حداقل حجم معتبر رسیده → فقط نامش به فایل نهایی تغییر می‌کند
     *  - با Range: bytes=N- سرور از بایت N می‌فرستد (پاسخ ۲۰۶) و به «.part» اضافه می‌شود
     *  - پاسخ ۲۰۰ یعنی سرور Range را پشتیبانی نکرده — از نو (فقط این حالت از صفر است)
     *  - پاسخ ۴۱۶ یعنی فایل نیمه‌کاره خراب یا کامل است — اگر کامل نبود پاک و از نو
     */
    private fun downloadOnce(context: Context, base: String) {
        val part = partFile(context)
        // حالت نادر: دانلود کامل شده اما بین نوشتن و تغییر نام، اپ بسته شده — بدون دانلود دوباره آماده می‌شود
        if (part.exists() && part.length() >= MIN_VALID_MODEL_BYTES) {
            finish(context, part)
            return
        }
        var current = URL(base + MODEL_PATH)
        var hops = 0
        while (true) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 45_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "TaghzieHoshmand/1.7")
                setRequestProperty("Accept", "application/octet-stream")
                val already = if (part.exists()) part.length() else 0L
                if (already > 0) setRequestProperty("Range", "bytes=$already-")
                connect()
            }
            val code = conn.responseCode
            when {
                code in 300..399 -> {
                    val loc = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (loc.isNullOrBlank()) throw IOException("ریدایرکت بدون مقصد (HTTP $code)")
                    current = URL(current, loc)
                    hops++
                    if (hops > MAX_REDIRECTS) throw IOException("تعداد ریدایرکت زیاد است")
                }
                code == 206 -> {
                    // ادامهٔ دانلود — سرور Range را پذیرفت
                    val total = parseTotal(conn.getHeaderField("Content-Range")) ?: MODEL_SIZE_BYTES
                    val already = if (part.exists()) part.length() else 0L
                    live = Progress(State.DOWNLOADING, already, total, "ادامهٔ دانلود…")
                    appendStream(conn.inputStream, part, already, total)
                    conn.disconnect()
                    finish(context, part)
                    return
                }
                code == 200 -> {
                    // سرور Range را نادیده گرفت — دانلود کامل از نو (تنها حالت از صفر)
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: MODEL_SIZE_BYTES
                    if (part.exists()) part.delete()
                    live = Progress(State.DOWNLOADING, 0, total, null)
                    appendStream(conn.inputStream, part, 0, total)
                    conn.disconnect()
                    finish(context, part)
                    return
                }
                code == 416 -> {
                    conn.disconnect()
                    // فایل نیمه‌کاره از حد فایل واقعی جلوتر است — خراب؛ پاک و از نو
                    if (part.exists()) part.delete()
                    throw IOException("بازهٔ دانلود نامعتبر شد؛ از نو شروع می‌شود")
                }
                else -> {
                    conn.disconnect()
                    throw IOException("خطای سرور HTTP $code")
                }
            }
        }
    }

    /** ترتیب تلاش سرورها — سریع‌ترینِ پروب‌شده اول، بقیه پشت آن */
    private fun serverOrder(): List<Int> {
        val all = DOWNLOAD_SERVERS.indices.toList()
        return listOf(preferredServer) + all.filter { it != preferredServer }
    }

    /** سنجش سرعت اولیهٔ یک سرور با نمونهٔ کوچک (۲۵۶ کیلوبایت، سقف ۱۲ ثانیه) — میلی‌ثانیه یا null */
    private fun probeMs(base: String): Long? {
        var result: Long? = null
        try {
            var current = URL(base + MODEL_PATH)
            var hops = 0
            val t0 = System.currentTimeMillis()
            var done = false
            while (!done) {
                val conn = (current.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12_000
                    readTimeout = 12_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "TaghzieHoshmand/1.7")
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("Range", "bytes=0-262143")
                    connect()
                }
                val code = conn.responseCode
                when {
                    code in 300..399 -> {
                        val loc = conn.getHeaderField("Location")
                        conn.disconnect()
                        if (loc.isNullOrBlank()) done = true
                        else {
                            current = URL(current, loc)
                            hops++
                            if (hops > MAX_REDIRECTS) done = true
                        }
                    }
                    code in 200..299 -> {
                        val s = conn.inputStream
                        val buf = ByteArray(32 * 1024)
                        var got = 0
                        while (got < 64 * 1024) {
                            val r = s.read(buf)
                            if (r < 0) break
                            got += r
                        }
                        s.close()
                        conn.disconnect()
                        result = System.currentTimeMillis() - t0
                        done = true
                    }
                    else -> {
                        conn.disconnect()
                        done = true
                    }
                }
            }
        } catch (e: Exception) {
            result = null
        }
        return result
    }

    /**
     * دانلود یک مرحله با چرخش هوشمند سرور (نسخهٔ ۱.۷):
     * در نخستین تلاشِ هر نشست، سرعت همهٔ سرورها سنجیده و سریع‌ترین انتخاب می‌شود؛
     * اگر سرور جاری وسط کار شکست بخورد، دانلود با همان فایل نیمه‌کاره روی سرور بعدی ادامه می‌یابد.
     */
    private fun downloadOnceMulti(context: Context) {
        if (!serverProbed) {
            live = Progress(State.DOWNLOADING, currentBytes(context), MODEL_SIZE_BYTES, "سنجش سریع‌ترین سرور دانلود…")
            var bestIdx = -1
            var bestMs = Long.MAX_VALUE
            DOWNLOAD_SERVERS.forEachIndexed { idx, pair ->
                val ms = probeMs(pair.first)
                if (ms != null && ms < bestMs) { bestMs = ms; bestIdx = idx }
            }
            if (bestIdx >= 0) preferredServer = bestIdx
            serverProbed = true
            val label = DOWNLOAD_SERVERS.getOrNull(preferredServer)?.second
            activeServerFa = label
            live = Progress(
                State.DOWNLOADING, currentBytes(context), MODEL_SIZE_BYTES,
                if (label != null) "سرور «$label» انتخاب شد (سریع‌ترین) — دانلود…" else null
            )
        }
        var lastErr: IOException? = null
        for (idx in serverOrder()) {
            val (base, label) = DOWNLOAD_SERVERS[idx]
            try {
                activeServerFa = label
                downloadOnce(context, base)
                preferredServer = idx
                return
            } catch (e: IOException) {
                lastErr = e
                live = Progress(
                    State.DOWNLOADING, currentBytes(context), MODEL_SIZE_BYTES,
                    "سرور «$label» پاسخ نداد؛ ادامهٔ همان دانلود روی سرور بعدی…"
                )
            }
        }
        throw lastErr ?: IOException("هیچ‌یک از سرورهای دانلود در دسترس نبودند")
    }

    /** «bytes 12345-67890/1598556720» → 1598556720 */
    private fun parseTotal(contentRange: String?): Long? {
        if (contentRange.isNullOrBlank()) return null
        val idx = contentRange.lastIndexOf('/')
        if (idx < 0 || idx >= contentRange.length - 1) return null
        return contentRange.substring(idx + 1).trim().toLongOrNull()
    }

    /** افزودن دادهٔ دریافتی به انتهای فایل «.part» — هیچ‌گاه بخش قبلی بازنویسی نمی‌شود */
    private fun appendStream(input: InputStream, part: File, already: Long, total: Long) {
        part.parentFile?.mkdirs()
        val out = FileOutputStream(part, true) // append — ادامهٔ فایل
        var written = already
        var lastUpdate = written
        val buf = ByteArray(64 * 1024)
        try {
            while (true) {
                val r = input.read(buf)
                if (r < 0) break
                out.write(buf, 0, r)
                written += r
                if (total > 0 && written >= total) break
                if (written - lastUpdate >= 1_000_000) {
                    lastUpdate = written
                    live = Progress(State.DOWNLOADING, written, total, null)
                }
            }
            out.flush()
            if (total > 0 && written < total) {
                throw IOException("اتصال در میانهٔ کار قطع شد (${Fa.num((written / 1_000_000L).toInt())} از ${Fa.num((total / 1_000_000L).toInt())} مگابایت)")
            }
            live = Progress(State.DOWNLOADING, written, total, null)
        } finally {
            runCatching { out.close() }
            runCatching { input.close() }
        }
    }

    /** اعتبارسنجی حجم و تغییر نام «.part» به فایل نهایی مدل */
    private fun finish(context: Context, part: File) {
        val len = part.length()
        if (len < MIN_VALID_MODEL_BYTES) {
            throw IOException("فایل ناقص است (${Fa.num((len / 1_000_000L).toInt())} مگابایت) — ادامه از همان نقطه…")
        }
        val target = modelFile(context)
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            runCatching { part.copyTo(target, overwrite = true) }
            runCatching { part.delete() }
        }
        if (!isModelReady(context)) throw IOException("اعتبارسنجی فایل مدل ناموفق بود — ادامه از همان نقطه…")
        live = Progress(State.DONE, target.length(), MODEL_SIZE_BYTES, null)
    }

    /** حذف کامل مدل + لغو دانلود جاری + آزادسازی حافظهٔ موتور */
    fun deleteModel(context: Context) {
        job?.cancel()
        job = null
        live = null
        runCatching { partFile(context).delete() }
        runCatching { modelFile(context).delete() }
        // بقایای نسخه‌های قدیمی (DownloadManager) — بی‌ضرر، فقط پاک می‌شود
        runCatching { File(context.filesDir, "ai_model_download_id").delete() }
        runCatching { LocalLlm.unload() }
    }
}