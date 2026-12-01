package ir.taghziehoshmand.app.ai

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * موتور «مدل هوشمند روی دستگاه» — نسخهٔ ۱.۵.۳
 *
 * مدل Qwen2.5-1.5B-Instruct (قالب .task برای MediaPipe) که کاربر به‌صورت اختیاری
 * از تنظیمات دانلود می‌کند (AiModelManager)، در همین‌جا روی خود گوشی اجرا می‌شود:
 * پاسخ‌های چت در حالت آفلاین از این مدل تولید می‌شود و در خطا، زنجیرهٔ فال‌بک
 * (متخصص آفلاین داخلی) ادامه می‌یابد. بدون اینترنت کامل و بدون ارسال داده به هیچ سروری.
 */
object LocalLlm {

    /** آیا مدل دانلودشده و آمادهٔ اجراست؟ */
    fun isInstalled(context: Context): Boolean = AiModelManager.isModelReady(context)

    @Volatile private var engine: LlmInference? = null
    private val mutex = Mutex()

    /**
     * تولید پاسخ با مدل روی دستگاه.
     * بارگذاری اولیهٔ مدل چند ده ثانیه و تولید پاسخ نیز زمان‌بر است؛
     * کل اجرا روی Dispatchers.IO انجام می‌شود و UI قفل نمی‌شود.
     * در هر خطا (مدل نیست، حافظه کم است، ...) null برمی‌گردد تا فال‌بک داخلی پاسخ دهد.
     */
    suspend fun generate(context: Context, prompt: String, maxTokens: Int = 1024): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val llm = mutex.withLock { ensureEngineLocked(appCtx, maxTokens) }
                    ?: return@runCatching null
                val session = LlmInferenceSession.createFromOptions(
                    llm,
                    LlmInferenceSession.LlmInferenceSessionOptions.builder()
                        .setTemperature(0.7f)
                        .setTopK(40)
                        .build()
                )
                try {
                    session.addQueryChunk(prompt)
                    session.generateResponse()?.trim()?.takeIf { it.isNotBlank() }
                } finally {
                    runCatching { session.close() }
                }
            }.getOrElse {
                // خطای رایج: کمبود حافظه هنگام بارگذاری مدل — موتور آزاد و فال‌بک می‌شود
                runCatching { engine?.close() }
                engine = null
                null
            }
        }

    /** بارگذاری یک‌بارهٔ مدل و نگه‌داشتن آن در حافظه برای پاسخ‌های بعدی */
    private fun ensureEngineLocked(appCtx: Context, maxTokens: Int): LlmInference? {
        engine?.let { return it }
        if (!AiModelManager.isModelReady(appCtx)) return null
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(AiModelManager.modelFile(appCtx).absolutePath)
            .setMaxTokens(maxTokens)
            .build()
        return try {
            LlmInference.createFromOptions(appCtx, options).also { engine = it }
        } catch (e: Exception) {
            engine = null
            null
        }
    }

    /** آزادسازی حافظهٔ مدل (هنگام حذف مدل یا شروع دانلود جدید) */
    fun unload() {
        runCatching { engine?.close() }
        engine = null
    }
}
