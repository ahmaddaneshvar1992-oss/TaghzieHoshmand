package ir.taghziehoshmand.app.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import ir.taghziehoshmand.app.core.ImageDecodeUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.roundToInt

private const val TAG = "GeminiAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/** یک قلم غذای شناسایی‌شده از عکس غذا */
data class AnalyzedFoodItem(
    val name: String,
    val grams: Int,
    val kcal: Int,
    val protein: Double,
    val carb: Double,
    val fat: Double,
    val portionLabel: String = ""
) {
    fun scaledTo(newGrams: Int): AnalyzedFoodItem {
        val safeTarget = newGrams.coerceIn(5, 3000)
        val base = grams.coerceAtLeast(1)
        val factor = safeTarget.toDouble() / base.toDouble()
        return copy(
            grams = safeTarget,
            kcal = (kcal * factor).roundToInt().coerceAtLeast(0),
            protein = (protein * factor * 10.0).roundToInt() / 10.0,
            carb = (carb * factor * 10.0).roundToInt() / 10.0,
            fat = (fat * factor * 10.0).roundToInt() / 10.0
        )
    }
}

/** نتیجه کامل تحلیل تصویر غذا */
data class MealPhotoAnalysis(
    val dishSummary: String,
    val confidence: String,
    val items: List<AnalyzedFoodItem>,
    val tip: String = "",
    val fromCloud: Boolean = true,
    val isFallbackOffline: Boolean = false
) {
    val totalKcal: Int get() = items.sumOf { it.kcal }
    val totalGrams: Int get() = items.sumOf { it.grams }
    val totalProtein: Double get() = items.sumOf { it.protein }
    val totalCarb: Double get() = items.sumOf { it.carb }
    val totalFat: Double get() = items.sumOf { it.fat }
}

/**
 * لایه ارتباط با Gemini از طریق Firebase AI Logic (بدون نیاز به کلید API، محافظت‌شده با App Check).
 * از gemini-4-hydrogen (ThinkingLevel.LOW) به عنوان مدل اصلی و gemini-3.5-flash-lite (ThinkingLevel.MINIMAL)
 * برای فال‌بک خودکار در خطاهای موقت و تایم‌اوت استفاده می‌کند.
 */
class GeminiAiService {

    private val defaultPrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val defaultFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val voiceParseSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "name" to Schema.string(description = "Persian food or drink name"),
                            "grams" to Schema.integer(description = "Estimated weight in grams"),
                            "kcal" to Schema.integer(description = "Estimated calories (kcal)"),
                            "protein" to Schema.double(description = "Estimated protein in grams"),
                            "carb" to Schema.double(description = "Estimated carbohydrates in grams"),
                            "fat" to Schema.double(description = "Estimated fat in grams")
                        )
                    ),
                    description = "Foods extracted from the user sentence; empty list if none"
                )
            )
        )
    }

    private fun voiceParseConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = voiceParseSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val voiceParsePrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = voiceParseConfig(ThinkingLevel.LOW)
        )
    }

    private val voiceParseFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = voiceParseConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val photoAnalysisSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "dishSummary" to Schema.string(description = "Short Persian summary of the meal in the photo"),
                "confidence" to Schema.enumeration(
                    values = listOf("high", "medium", "low"),
                    description = "Confidence in recognizing the food and portion"
                ),
                "tip" to Schema.string(description = "One short practical Persian nutrition tip for this meal"),
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "name" to Schema.string(description = "Persian name of this food item"),
                            "portionLabel" to Schema.string(description = "Persian visual portion description such as یک کفگیر برنج"),
                            "grams" to Schema.integer(description = "Estimated weight in grams"),
                            "kcal" to Schema.integer(description = "Estimated calories (kcal) for this portion"),
                            "protein" to Schema.double(description = "Estimated protein in grams"),
                            "carb" to Schema.double(description = "Estimated carbohydrates in grams"),
                            "fat" to Schema.double(description = "Estimated fat in grams")
                        ),
                        optionalProperties = listOf("portionLabel")
                    ),
                    description = "All distinct food and drink items visible in the photo"
                )
            ),
            optionalProperties = listOf("tip")
        )
    }

    private fun photoAnalysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = photoAnalysisSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val photoPrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = photoAnalysisConfig(ThinkingLevel.LOW)
        )
    }

    private val photoFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = photoAnalysisConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun chatModel(modelName: String, level: ThinkingLevel, systemInstruction: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemInstruction) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = defaultPrimaryModel,
        fallback: GenerativeModel = defaultFallbackModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamChat(
        systemInstruction: String,
        historyPairs: List<Pair<String, String>>,
        userMessage: String,
        onPartial: (String) -> Unit
    ): String {
        val primary = chatModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction)
        val fallback = chatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)
        val historyContent: List<Content> = historyPairs.map { (role, text) ->
            val mappedRole = if (role == "assistant" || role == "model") "model" else "user"
            content(mappedRole) { text(text) }
        }
        return runWithFallback(primary = primary, fallback = fallback) { model ->
            val chat = model.startChat(history = historyContent)
            val sb = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onPartial(sb.toString())
                }
            }
            sb.toString().trim()
        }
    }

    suspend fun streamText(
        systemInstruction: String?,
        prompt: String,
        onPartial: (String) -> Unit = {}
    ): String {
        val primary = if (systemInstruction.isNullOrBlank()) {
            defaultPrimaryModel
        } else {
            chatModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction)
        }
        val fallback = if (systemInstruction.isNullOrBlank()) {
            defaultFallbackModel
        } else {
            chatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)
        }
        return runWithFallback(primary = primary, fallback = fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onPartial(sb.toString())
                }
            }
            sb.toString().trim()
        }
    }

    suspend fun streamQuickInsight(prompt: String): String =
        runWithFallback(primary = defaultFallbackModel, fallback = defaultPrimaryModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                }
            }
            sb.toString().trim()
        }

    suspend fun parseMealTextStructured(transcript: String): List<ParsedFood> {
        val prompt = buildString {
            append("متن فارسی کاربر درباره غذا/نوشیدنی مصرف‌شده را تحلیل کن و اقلام را با وزن تقریبی و ارزش غذایی واقعی استخراج کن.\n")
            append("اگر غذاهای ایرانی مثل چلوکباب، قورمه‌سبزی، قیمه، عدسی، نیمرو، نان سنگک/بربری/لواش است مقدار متعارف ایرانی بگذار.\n")
            append("اگر هیچ خوراکی یا نوشیدنی مشخصی در جمله نبود، آرایه items را خالی برگردان.\n")
            append("متن کاربر: ").append(transcript)
        }
        val jsonStr = runWithFallback(
            primary = voiceParsePrimaryModel,
            fallback = voiceParseFallbackModel
        ) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) sb.append(delta)
            }
            sb.toString()
        }
        if (jsonStr.isBlank()) return emptyList()
        val root = JSONObject(jsonStr)
        val arr = root.optJSONArray("items") ?: return emptyList()
        val out = mutableListOf<ParsedFood>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            val grams = obj.optDouble("grams", 100.0).coerceIn(5.0, 3000.0)
            val kcal = obj.optDouble("kcal", 0.0).coerceAtLeast(0.0)
            if (name.isBlank() || kcal <= 0.0) continue
            out.add(
                ParsedFood(
                    name = name,
                    grams = grams,
                    kcal = kcal,
                    protein = obj.optDouble("protein", 0.0).coerceAtLeast(0.0),
                    carb = obj.optDouble("carb", 0.0).coerceAtLeast(0.0),
                    fat = obj.optDouble("fat", 0.0).coerceAtLeast(0.0)
                )
            )
            if (out.size >= 8) break
        }
        return out
    }

    suspend fun analyzeMealPhotoStructured(
        bitmap: Bitmap,
        userHint: String = "",
        ramadanMode: Boolean = false
    ): MealPhotoAnalysis {
        val scaledBitmap = ImageDecodeUtil.scaleDown(bitmap, 1024)
        val promptText = buildString {
            append("این عکس را به عنوان متخصص تغذیه ایرانی بررسی کن و همه غذاها، نان، برنج، خورش، سالاد یا نوشیدنی‌های قابل مشاهده را جداگانه شناسایی کن.\n")
            append("وزن هر قلم را بر حسب گرم و بر اساس اندازه ظرف/قاشق/بشقاب واقع‌بینانه تخمین بزن و کالری، پروتئین، کربوهیدرات و چربی آن سهم را بنویس.\n")
            if (userHint.isNotBlank()) {
                append("توضیح یا اصلاح کاربر درباره عکس: ").append(userHint.trim()).append("\n")
            }
            if (ramadanMode) {
                append("کاربر در حالت رمضان است؛ در نکته تغذیه‌ای، تعادل افطار یا سحر و نوشیدن آب را در نظر بگیر.\n")
            }
            append("تمام متن‌ها (dishSummary، name، portionLabel، tip) به فارسی روان باشد.")
        }
        val prompt = content {
            image(scaledBitmap)
            text(promptText)
        }
        val jsonStr = runWithFallback(
            primary = photoPrimaryModel,
            fallback = photoFallbackModel
        ) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) sb.append(delta)
            }
            sb.toString()
        }
        if (jsonStr.isBlank()) {
            throw IllegalStateException("پاسخ تحلیل تصویر از Gemini خالی بود.")
        }
        val root = JSONObject(jsonStr)
        val dishSummary = root.optString("dishSummary", "").trim().ifBlank { "وعده غذایی" }
        val confidence = root.optString("confidence", "medium").trim()
        val tip = root.optString("tip", "").trim()
        val arr = root.optJSONArray("items")
        val items = mutableListOf<AnalyzedFoodItem>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                val kcal = obj.optInt("kcal", 0).coerceAtLeast(0)
                val grams = obj.optInt("grams", 100).coerceIn(5, 3000)
                if (name.isBlank() || kcal <= 0) continue
                items.add(
                    AnalyzedFoodItem(
                        name = name,
                        grams = grams,
                        kcal = kcal,
                        protein = obj.optDouble("protein", 0.0).coerceAtLeast(0.0),
                        carb = obj.optDouble("carb", 0.0).coerceAtLeast(0.0),
                        fat = obj.optDouble("fat", 0.0).coerceAtLeast(0.0),
                        portionLabel = obj.optString("portionLabel", "").trim()
                    )
                )
                if (items.size >= 10) break
            }
        }
        return MealPhotoAnalysis(
            dishSummary = dishSummary,
            confidence = confidence,
            items = items,
            tip = tip,
            fromCloud = true,
            isFallbackOffline = false
        )
    }

    fun friendlyError(e: Throwable): String {
        if (e is CancellationException) throw e
        val raw = e.message.orEmpty().lowercase()
        return when {
            e is TimeoutCancellationException || e is RequestTimeoutException || "timeout" in raw || "timed out" in raw ->
                "زمان پاسخ‌گویی Gemini به پایان رسید؛ لطفاً دوباره تلاش کنید."
            e is QuotaExceededException || "quota" in raw || "429" in raw || "resource_exhausted" in raw ->
                "سهمیه لحظه‌ای Gemini پر شده است؛ لطفاً چند لحظه بعد دوباره امتحان کنید."
            e is ResponseStoppedException ->
                "پاسخ مدل ناقص متوقف شد؛ لطفاً دوباره امتحان کنید."
            "app check" in raw || "403" in raw ->
                "تأیید امنیتی App Check برای Gemini انجام نشد؛ اینترنت را بررسی کرده و دوباره امتحان کنید."
            "unable to resolve host" in raw || "network" in raw || "connect" in raw ->
                "اتصال اینترنت برقرار نیست؛ از ابزارهای آفلاین استفاده می‌شود."
            else -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: "خطا در ارتباط با سرویس ابری Gemini"
        }
    }
}
