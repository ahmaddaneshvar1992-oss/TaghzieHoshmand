package ir.taghziehoshmand.app.ai

import android.content.Context
import kotlin.random.Random

/** یک نیت چت‌بات کالو (از kalo_chatbot_intents_fa.json) */
data class KaloIntent(
    val id: String,
    val keywords: List<String>,
    val priority: Int,
    val responses: List<String>
)

/** یک گزینهٔ جایگزین هوشمند (از calro_smart_swaps_fa.json) */
data class SmartSwapOption(val name: String, val kcal: Int, val savedKcal: Int, val tip: String)

/** یک خوراکی پرکالری با جایگزین‌هایش */
data class SmartSwapItem(
    val id: String,
    val category: String,
    val cravingFood: String,
    val keywords: List<String>,
    val badKcalApprox: Int,
    val options: List<SmartSwapOption>,
    val compromiseRule: String
)

/** یک ترکیب غذایی واقعی ایرانی (از calro_meal_combos_fa.json) */
data class MealCombo(
    val id: String,
    val title: String,
    val mealTypes: List<String>,
    val kcalBucket: String,
    val exactKcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val goalTags: List<String>,
    val avoidForHabits: List<String>,
    val ingredients: String,
    val why: String
)

/** یک حس احساسی با واکنش‌های همدلانه (از kalo_emotion_matrix_fa.json) */
data class KaloMood(
    val mood: String,
    val keywords: List<String>,
    val tone: String,
    val responses: List<String>,
    val chips: List<String>
)

/** یک مکالمهٔ دنباله‌دار موضوع‌محور */
data class KaloContext(val topic: String, val followUps: List<String>, val reply: String)

/**
 * بارگذار داده‌های واژگان هوش مصنوعی آفلاین از assets (نسخهٔ ۱.۱۳.۹):
 *  - kalo_chatbot_intents_fa.json → ۸۰ نیت پرتکرار کاربران ایرانی برای چت‌بات کالو
 *  - calro_food_extraction_fa.json → دیکشنری استخراج غذا از گفتار محاوره‌ای فارسی
 *    (اعداد گفتاری و کسری، واحدهای خانگی با وزن پیش‌فرض، جداکننده‌ها و استاپ‌وردها)
 *
 * همه‌چیز فقط یک‌بار در اولین استفاده بارگذاری و در حافظه نگه داشته می‌شود؛
 * اگر فایل‌ها در دسترس نباشند لیست‌ها خالی می‌مانند و رفتار قبلی برنامه دقیقاً حفظ می‌شود.
 */
object KaloAssets {

    @Volatile private var inited = false

    /** ۸۰ نیت چت‌بات مرتب‌شده بر اساس اولویت (۱ = مهم‌ترین) */
    var intents: List<KaloIntent> = emptyList(); private set

    /** اعداد چندواژه‌ای جدید از دیکشنری (مثل «سه چهار تا») — قبل از واژه‌های تکی بررسی می‌شوند */
    var qtyMulti: List<Pair<String, Double>> = emptyList(); private set

    /** اعداد تکی جدید (مثل «شیش»، «هفده»، «جفت») — بعد از لیست داخلی پارسر */
    var qtySingle: List<Pair<String, Double>> = emptyList(); private set

    /** واحدهای خانگی جدید (کفگیر، ملاقه، پیش‌دستی، ران، سینه، بسته، قاچ، پارچ، …) */
    var unitExtra: List<Pair<String, Double>> = emptyList(); private set

    /** استاپ‌وردهای بی‌خطر اضافه‌شده به لیست پاک‌سازی پارسر */
    var fillersExtra: List<String> = emptyList(); private set

    /** جداکننده‌های چندغذایی اضافه («همراه با»، «کنارش»، «بعدش»، …) */
    var splitsExtra: List<String> = emptyList(); private set

    /** ۶۰ جایگزین هوشمند خوراکی‌های پرکالری (نسخهٔ ۱.۱۳.۱۱) */
    var smartSwaps: List<SmartSwapItem> = emptyList(); private set

    /** ۵۰ ترکیب غذایی واقعی در ۴ بازهٔ کالری (نسخهٔ ۱.۱۳.۱۱) */
    var mealCombos: List<MealCombo> = emptyList(); private set

    /** ماتریس هوش هیجانی — ۶ حس با واکنش همدلانه (نسخهٔ ۱.۱۳.۱۱) */
    var moodTriggers: List<KaloMood> = emptyList(); private set

    /** مکالمه‌های دنباله‌دار موضوع‌محور (نسخهٔ ۱.۱۳.۱۱) */
    var conversationContexts: List<KaloContext> = emptyList(); private set

    /** همان نرمال‌سازی استاندارد پارسرها: نیم‌فاصله→فاصله، عربی→فارسی، حذف نشانه‌ها */
    internal fun norm(s: String): String = s
        .replace('\u200c', ' ')
        .replace("ـ", "")
        .replace('ي', 'ی').replace('ك', 'ک').replace('ة', 'ه')
        .replace('أ', 'ا').replace('إ', 'ا').replace('ؤ', 'و').replace('ئ', 'ی')
        .replace(Regex("[؟?!.,،:؛«»\\[\\]()]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun init(context: Context) {
        if (inited) return
        synchronized(this) {
            if (inited) return
            runCatching { load(context) }
            inited = true
        }
    }

    private fun readAsset(context: Context, name: String): String? =
        runCatching { context.assets.open(name).bufferedReader().use { it.readText() } }.getOrNull()

    private fun load(context: Context) {
        loadIntents(context)
        loadExtraction(context)
        loadSwaps(context)
        loadMeals(context)
        loadEmotion(context)
    }

    // ---------- ۸۰ نیت چت‌بات کالو ----------
    private fun loadIntents(context: Context) {
        val raw = readAsset(context, "kalo_chatbot_intents_fa.json") ?: return
        val root = runCatching { org.json.JSONArray(raw) }.getOrNull() ?: return
        val list = mutableListOf<KaloIntent>()
        for (i in 0 until root.length()) {
            val o = root.optJSONObject(i) ?: continue
            val id = o.optString("intent_id").trim()
            val ka = o.optJSONArray("keywords") ?: continue
            val ra = o.optJSONArray("responses") ?: continue
            if (id.isBlank() || ka.length() == 0 || ra.length() == 0) continue
            val kws = (0 until ka.length()).mapNotNull { j ->
                val w = norm(ka.optString(j))
                if (w.isBlank()) null else w
            }
            val rs = (0 until ra.length()).mapNotNull { j ->
                val r = ra.optString(j).trim()
                if (r.isBlank()) null else r
            }
            if (kws.isNotEmpty() && rs.isNotEmpty()) {
                list.add(KaloIntent(id, kws, o.optInt("priority", 3), rs))
            }
        }
        intents = list.sortedBy { it.priority }
    }

    // ---------- دیکشنری استخراج غذا از گفتار ----------
    private fun loadExtraction(context: Context) {
        val raw = readAsset(context, "calro_food_extraction_fa.json") ?: return
        val root = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return

        // ۱) اعداد گفتاری → کمیت پارسر صوتی
        val existingQty = VoiceParser.qtyKeys
        val multi = LinkedHashMap<String, Double>()
        val single = LinkedHashMap<String, Double>()
        val numbers = root.optJSONObject("spoken_numbers") ?: return
        val nk = numbers.keys()
        while (nk.hasNext()) {
            val k = nk.next()
            val v = numbers.optDouble(k, Double.NaN)
            if (v.isNaN()) continue
            val w = norm(k).lowercase()
            if (w.isEmpty() || w in existingQty) continue
            if (w.matches(Regex("\\d+(\\.\\d+)?"))) continue // ارقام را گام ۱ پارسر خودش می‌فهمد
            if (w.contains(' ')) multi.putIfAbsent(w, v) else single.putIfAbsent(w, v)
        }
        // چندواژه‌ای‌ها (مثل «سه چهار تا»، «دوتا و نصف») باید قبل از واژه‌های تکی چک شوند
        qtyMulti = multi.entries.sortedByDescending { it.key.length }.map { it.key to it.value }
        qtySingle = single.entries.sortedByDescending { it.key.length }.map { it.key to it.value }

        // ۲) واحدهای خانگی → گرم پیش‌فرض
        val existingUnits = VoiceParser.unitKeys.toMutableSet()
        val unitsMap = LinkedHashMap<String, Double>()

        // واحدهای آب از water_patterns (پارچ، کتری، شیشه، جرعه، قلپ، …) —
        // عبارت‌های فعلی («آب خوردم») و واژهٔ خالی «آب» واحد نیستند
        val verbBase = setOf("خوردن", "خوردم", "می خورم", "می نوشم", "زدم", "نوشیدم", "کشیدم")
        val water = root.optJSONObject("water_patterns")
        if (water != null) {
            val wk = water.keys()
            while (wk.hasNext()) {
                val k = wk.next()
                val v = water.optDouble(k, Double.NaN)
                if (v.isNaN()) continue
                val w = norm(k)
                val base = if (w.contains("آب")) {
                    w.replace("آب", " ").replace(Regex("\\s+"), " ").trim()
                } else w
                if (base.isEmpty() || base in verbBase || base in existingUnits) continue
                if (base.count { it == ' ' } >= 2) continue // عبارت‌های طولانی مثل «نیم لیتر» واحد تک‌واژه‌ای نیستند
                existingUnits.add(base)
                unitsMap.putIfAbsent(base, v)
            }
        }

        // گروه‌های واحدی که در پارسر فعلی نیستند (کفگیر، ملاقه، پیش‌دستی، ران، سینه، بسته، قاچ)
        val hu = root.optJSONArray("home_units")
        if (hu != null) {
            for (i in 0 until hu.length()) {
                val u = hu.optJSONObject(i) ?: continue
                val g = u.optDouble("default_grams", Double.NaN)
                if (g.isNaN() || g <= 0) continue
                val syns = u.optJSONArray("synonyms") ?: continue
                for (j in 0 until syns.length()) {
                    val s = norm(syns.optString(j))
                    if (s.isEmpty() || s in existingUnits) continue
                    existingUnits.add(s)
                    unitsMap.putIfAbsent(s, g)
                }
            }
        }
        // واژه‌های بلندتر اول تا «ملاقه برنج» قبل از «ملاقه» تطبیق شود
        unitExtra = unitsMap.entries.sortedByDescending { it.key.length }.map { it.key to it.value }

        // ۳) استاپ‌وردهای بی‌خطر — واژهٔ ۳ حرفی به بالا، غیرواحدی، غیرغذایی، غیرعددی
        val protectedWords = setOf(
            "چای", "شیر", "نان", "ماست", "پنیر", "مرغ", "ماهی", "برنج", "خورش",
            "کشمش", "خرما", "دوغ", "سوپ", "آش", "حلیم", "سلام", "دسر", "کباب", "میو"
        )
        val qtyWordsAll = existingQty + qtyMulti.map { it.first } + qtySingle.map { it.first }
        val sw = root.optJSONArray("stopwords_and_verbs")
        val fillers = LinkedHashSet<String>()
        if (sw != null) {
            for (i in 0 until sw.length()) {
                val w = norm(sw.optString(i)).lowercase()
                if (w.length < 3 || w in protectedWords || w in qtyWordsAll || w in existingUnits) continue
                if (w.any { it.isDigit() || it in '۰'..'۹' }) continue
                fillers.add(w)
            }
        }
        fillersExtra = fillers.toList()

        // ۴) جداکننده‌های چندغذایی — «و» و «با» از قبل در پارسر هستند
        val sc = root.optJSONArray("split_connectors")
        val splits = LinkedHashSet<String>()
        if (sc != null) {
            for (i in 0 until sc.length()) {
                val w = norm(sc.optString(i))
                if (w.length >= 2 && w != "و" && w != "با") splits.add(w)
            }
        }
        splitsExtra = splits.toList()
    }

    // ---------- ۶۰ جایگزین هوشمند (نسخهٔ ۱.۱۳.۱۱) ----------
    private fun loadSwaps(context: Context) {
        val raw = readAsset(context, "calro_smart_swaps_fa.json") ?: return
        val root = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return
        val arr = root.optJSONArray("swaps") ?: return
        val list = mutableListOf<SmartSwapItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val food = o.optString("craving_food").trim()
            val ka = o.optJSONArray("keywords") ?: continue
            val sa = o.optJSONArray("smart_swaps") ?: continue
            if (food.isBlank() || ka.length() == 0 || sa.length() == 0) continue
            val kws = (0 until ka.length()).mapNotNull { j ->
                val w = norm(ka.optString(j)).lowercase()
                if (w.isBlank()) null else w
            }
            val bad = o.optInt("bad_kcal_approx", 0).takeIf { it > 0 } ?: 400
            val opts = (0 until sa.length()).mapNotNull { j ->
                val so = sa.optJSONObject(j) ?: return@mapNotNull null
                val n = so.optString("swap_name").trim()
                val kcal = so.optInt("kcal", 0)
                val tip = so.optString("kalo_tip").trim()
                if (n.isBlank() || kcal <= 0) null
                else SmartSwapOption(n, kcal, maxOf(0, so.optInt("saved_kcal", maxOf(0, bad - kcal))), tip)
            }
            if (kws.isNotEmpty() && opts.isNotEmpty()) {
                list.add(
                    SmartSwapItem(
                        id = o.optString("id", "swap_" + (i + 1)),
                        category = o.optString("category").trim(),
                        cravingFood = food,
                        keywords = kws,
                        badKcalApprox = bad,
                        options = opts,
                        compromiseRule = o.optString("compromise_rule").trim()
                    )
                )
            }
        }
        smartSwaps = list
    }

    // ---------- ۵۰ ترکیب غذایی در ۴ بازهٔ کالری (نسخهٔ ۱.۱۳.۱۱) ----------
    private fun loadMeals(context: Context) {
        val raw = readAsset(context, "calro_meal_combos_fa.json") ?: return
        val root = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return
        val arr = root.optJSONArray("meals") ?: return
        val list = mutableListOf<MealCombo>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            val mt = o.optJSONArray("meal_types") ?: continue
            if (title.isBlank() || mt.length() == 0) continue
            val types = (0 until mt.length()).mapNotNull { j ->
                val w = norm(mt.optString(j))
                if (w.isBlank()) null else w
            }
            val tags = o.optJSONArray("goal_tags")?.let { ta ->
                (0 until ta.length()).mapNotNull { j -> ta.optString(j).trim().takeIf { it.isNotBlank() } }
            } ?: emptyList()
            val avoid = o.optJSONArray("avoid_for_habits")?.let { aa ->
                (0 until aa.length()).mapNotNull { j -> aa.optString(j).trim().takeIf { it.isNotBlank() } }
            } ?: emptyList()
            list.add(
                MealCombo(
                    id = o.optString("id", "meal_" + (i + 1)),
                    title = title,
                    mealTypes = types,
                    kcalBucket = o.optString("kcal_bucket").trim(),
                    exactKcal = o.optInt("exact_kcal", 0),
                    proteinG = o.optInt("protein_g", 0),
                    carbsG = o.optInt("carbs_g", 0),
                    fatG = o.optInt("fat_g", 0),
                    goalTags = tags,
                    avoidForHabits = avoid,
                    ingredients = o.optString("ingredients_home_units").trim(),
                    why = o.optString("why_kalo_suggests").trim()
                )
            )
        }
        mealCombos = list
    }

    // ---------- ماتریس هوش هیجانی (نسخهٔ ۱.۱۳.۱۱) ----------
    private fun loadEmotion(context: Context) {
        val raw = readAsset(context, "kalo_emotion_matrix_fa.json") ?: return
        val root = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return
        val moods = mutableListOf<KaloMood>()
        root.optJSONArray("mood_triggers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val mood = o.optString("mood").trim()
                val ka = o.optJSONArray("keywords") ?: continue
                val ra = o.optJSONArray("responses") ?: continue
                if (mood.isBlank() || ka.length() == 0 || ra.length() == 0) continue
                val kws = (0 until ka.length()).mapNotNull { j ->
                    val w = norm(ka.optString(j)).lowercase()
                    if (w.isBlank()) null else w
                }
                val rs = (0 until ra.length()).mapNotNull { j ->
                    val r = ra.optString(j).trim()
                    if (r.isBlank()) null else r
                }
                val chips = o.optJSONArray("next_action_chips")?.let { ca ->
                    (0 until ca.length()).mapNotNull { j -> ca.optString(j).trim().takeIf { it.isNotBlank() } }
                } ?: emptyList()
                if (kws.isNotEmpty() && rs.isNotEmpty()) {
                    moods.add(KaloMood(mood, kws, o.optString("tone").trim(), rs, chips))
                }
            }
        }
        moodTriggers = moods

        val contexts = mutableListOf<KaloContext>()
        root.optJSONArray("conversation_contexts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val topic = o.optString("previous_topic").trim()
                val fa = o.optJSONArray("user_follow_up_keywords") ?: continue
                val reply = o.optString("contextual_reply").trim()
                if (topic.isBlank() || fa.length() == 0 || reply.isBlank()) continue
                val fws = (0 until fa.length()).mapNotNull { j ->
                    val w = norm(fa.optString(j)).lowercase()
                    if (w.isBlank()) null else w
                }
                if (fws.isNotEmpty()) contexts.add(KaloContext(topic, fws, reply))
            }
        }
        conversationContexts = contexts
    }
}

/**
 * چت‌بات نیت‌محور «کالو» — مربی لاغری اپ کالرو، کاملاً آفلاین.
 *
 * متن کاربر با کلیدواژه‌های ۸۰ نیت محاوره‌ای تطبیق داده می‌شود؛ برنده نیت با
 * اولویت بالاتر (عدد کوچک‌تر)، تعداد کلیدواژه بیشتر و تطبیق طولانی‌تر است و
 * از بین پاسخ‌های همان نیت یکی تصادفی انتخاب می‌شود تا مکالمه تکراری نشود.
 * اگر هیچ نیتی تطبیق نکرد null برمی‌گردد تا لایه‌های تخصصی بعدی (پایگاه دانش،
 * حل‌کننده محاسباتی و پایگاه غذایی) فرصت پاسخ داشته باشند.
 */
object KaloIntents {

    /**
     * پاسخ بر اساس نیت‌ها.
     * @param skipIds نیت‌هایی که باید این لایه را رد کنند (مثلاً گرسنگی عمومی،
     * تا پیشنهاد میان‌وعدهٔ شخصی‌سازی‌شده با بودجهٔ کالری اول پاسخ دهد).
     */
    fun reply(text: String, skipIds: Set<String> = emptySet()): String? {
        val pool = KaloAssets.intents
        if (pool.isEmpty()) return null
        val t = KaloAssets.norm(text).lowercase()
        if (t.isBlank()) return null
        val packed = t.replace(" ", "") // تطبیق محاوره‌ای چسبیده («دلمشکلات»)
        var best: KaloIntent? = null
        var bestPri = Int.MAX_VALUE
        var bestHits = 0
        var bestLen = 0
        for (intent in pool) {
            if (intent.id in skipIds) continue
            // چون pool بر اساس اولویت مرتب است، با بدتر شدن اولویت از برندهٔ فعلی می‌توان قطع کرد
            if (best != null && intent.priority > bestPri) break
            var hits = 0
            var longest = 0
            for (kw in intent.keywords) {
                if (t.contains(kw) || packed.contains(kw.replace(" ", ""))) {
                    hits++
                    if (kw.length > longest) longest = kw.length
                }
            }
            if (hits == 0) continue
            val better = best == null || intent.priority < bestPri ||
                (intent.priority == bestPri && (hits > bestHits || (hits == bestHits && longest > bestLen)))
            if (better) {
                best = intent; bestPri = intent.priority; bestHits = hits; bestLen = longest
            }
        }
        best ?: return null
        val rs = best.responses
        return rs[Random.nextInt(rs.size)]
    }
}
