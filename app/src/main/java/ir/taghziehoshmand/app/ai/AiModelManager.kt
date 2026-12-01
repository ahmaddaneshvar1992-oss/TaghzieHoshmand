package ir.taghziehoshmand.app.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import java.io.File

/**
 * مدیریت دانلود اختیاری «مدل هوشمند پیشرفته» (~۱٫۶ گیگابایت) — نسخهٔ ۱.۵.۳
 *
 * مدل Qwen2.5-1.5B-Instruct (قالب رسمی .task برای MediaPipe) از مخزن رسمی Google AI Edge
 * (litert-community) دانلود می‌شود؛ کاملاً اختیاری است و اپ بدون آن هم کامل کار می‌کند.
 * دانلود با DownloadManager سیستم انجام می‌شود: ادامهٔ خودکار پس از قطع اینترنت،
 * نوتیفیکیشن پیشرفت، بدون نیاز به هیچ مجوز حافظه.
 */
object AiModelManager {

    const val MODEL_URL =
        "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task"
    const val MODEL_FILE_NAME = "qwen2.5-1.5b-instruct.task"
    const val MODEL_SIZE_FA = "۱٫۶ گیگابایت"
    const val MODEL_SIZE_BYTES = 1_598_556_720L

    /** حداقل فضای آزاد برای دانلود + فضای کار */
    const val MIN_FREE_BYTES = 4L * 1024 * 1024 * 1024

    private const val MIN_VALID_MODEL_BYTES = 1_000_000_000L

    fun modelDir(context: Context): File {
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        return File(root, "ai")
    }

    fun modelFile(context: Context): File = File(modelDir(context), MODEL_FILE_NAME)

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

    // شناسهٔ دانلود جاری در یک فایل کوچک ذخیره می‌شود (بدون تغییر اسکیمای تنظیمات)
    private fun idFile(context: Context) = File(context.filesDir, "ai_model_download_id")

    private fun pendingDownloadId(context: Context): Long {
        val f = idFile(context)
        return if (f.exists()) f.readText().trim().toLongOrNull() ?: -1L else -1L
    }

    private fun saveDownloadId(context: Context, id: Long) {
        runCatching { idFile(context).writeText(id.toString()) }
    }

    /** شروع دانلود با DownloadManager سیستم — allowMetered برای ادامه با دیتای موبایل */
    fun startDownload(context: Context, allowMetered: Boolean): Long {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        // دانلود قبلی نیمه‌کاره حذف می‌شود تا از نو شروع شود
        val prev = pendingDownloadId(context)
        if (prev > 0) runCatching { dm.remove(prev) }
        val request = DownloadManager.Request(Uri.parse(MODEL_URL)).apply {
            setTitle("مدل هوشمند تغذیه (Qwen ۱٫۵ میلیاردی)")
            setDescription("دانلود مدل هوش مصنوعی آفلاین — $MODEL_SIZE_FA")
            setMimeType("application/octet-stream")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(context, null, "ai/$MODEL_FILE_NAME")
            setAllowedOverRoaming(false)
            setAllowedOverMetered(allowMetered)
        }
        val id = dm.enqueue(request)
        saveDownloadId(context, id)
        return id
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

    /** وضعیت جاری — از DownloadManager سیستم پرس‌وجو می‌شود */
    fun progress(context: Context): Progress {
        val f = modelFile(context)
        if (f.exists() && f.length() >= MIN_VALID_MODEL_BYTES) {
            return Progress(State.DONE, f.length(), MODEL_SIZE_BYTES)
        }
        val id = pendingDownloadId(context)
        if (id <= 0) return Progress(State.NOT_STARTED, 0, 0)
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cursor = runCatching {
            dm.query(DownloadManager.Query().setFilterById(id))
        }.getOrNull()
        cursor?.use { c ->
            if (c.moveToFirst()) {
                val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val bytes = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                return when (status) {
                    DownloadManager.STATUS_SUCCESSFUL ->
                        if (isModelReady(context)) Progress(State.DONE, bytes, total)
                        else Progress(State.FAILED, 0, 0, "فایل مدل یافت نشد؛ دوباره دانلود کنید")

                    DownloadManager.STATUS_RUNNING -> Progress(State.DOWNLOADING, bytes, total)

                    DownloadManager.STATUS_PAUSED -> {
                        val why = when (reason) {
                            DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "در انتظار اتصال اینترنت…"
                            DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "در انتظار Wi-Fi… برای ادامه با دیتا، «ادامه با دیتا» را بزنید"
                            else -> "مکث موقت…"
                        }
                        Progress(State.WAITING_FOR_NETWORK, bytes, total, why)
                    }

                    DownloadManager.STATUS_FAILED ->
                        Progress(State.FAILED, bytes, total, "دانلود ناموفق بود؛ دوباره تلاش کنید")

                    else -> Progress(State.DOWNLOADING, bytes, total)
                }
            }
        }
        return Progress(State.NOT_STARTED, 0, 0)
    }

    /** حذف کامل مدل + لغو دانلود جاری + آزادسازی حافظهٔ موتور */
    fun deleteModel(context: Context) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = pendingDownloadId(context)
        if (id > 0) runCatching { dm.remove(id) }
        runCatching { idFile(context).delete() }
        runCatching { modelFile(context).delete() }
        runCatching { LocalLlm.unload() }
    }
}
