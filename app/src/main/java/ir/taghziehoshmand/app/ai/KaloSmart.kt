package ir.taghziehoshmand.app.ai

import ir.taghziehoshmand.app.core.Fa
import kotlin.random.Random

/**
 * موتور هوشمندی کالو — نسخهٔ ۱.۱۳.۱۱، کاملاً آفلاین:
 *
 *  ۱) emotionReply   → ماتریس هوش هیجانی: تشخیص ۶ حس رایج کاربر (عذاب وجدان، ناامیدی،
 *     خوشحالی، تنبلی ورزش، پرخوری عصبی، سرگشتگی رستوران) و پاسخ همدلانه با
 *     جایگذاری نام کاربر و کالری واقعی امروز + چیپ‌های پیشنهادی ادامهٔ گفت‌وگو
 *  ۲) swapReply      → ۶۰ جایگزین هوشمند خوراکی‌های پرکالری و هله‌هوله ایرانی؛
 *     فقط وقتی واژهٔ هوس/جایگزین در جمله باشد فعال می‌شود تا از سؤال کالری‌محور جا نزند
 *  ۳) mealComboReply → ۵۰ ترکیب واقعی سفرهٔ ایرانی در ۴ بازهٔ کالری؛ بازه بر اساس
 *     وعدهٔ پرسیده‌شده و بودجهٔ کالری باقی‌ماندهٔ همان روز انتخاب می‌شود
 *  ۴) rememberTopic / contextReply → مکالمهٔ دنباله‌دار: موضوع آخر (برنج، نان، آب،
 *     قهوه، ورزش، خواب، شام، شیرینی…) به‌خاطر سپرده می‌شود و سؤال کوتاه بعدی
 *     («چند قاشق؟»، «چقدر آب؟») پاسخ موضوع‌محور می‌گیرد
 *
 * هیچ نیتی از چت‌بات قبلی یا لایه‌های تخصصی حذف نمی‌شود؛ این لایه فقط قبل از آن‌ها
 * فرصت دارد و اگر هیچ تطبیقی نداشت null برمی‌گرداند تا رفتار قبلی کامل حفظ شود.
 */
object KaloSmart {

    // ---------- ۱) هوش هیجانی ----------
    fun emotionReply(
        text: String,
        userName: String?,
        consumedKcal: Double,
        remainingKcal: Double
    ): String? {
        val pool = KaloAssets.moodTriggers
        if (pool.isEmpty()) return null
        val t = KaloAssets.norm(text).lowercase()
        if (t.isBlank()) return null
        val packed = t.replace(" ", "")
        var best: KaloMood? = null
        var bestHits = 0
        var bestLen = 0
        for (m in pool) {
            var hits = 0
            var longest = 0
            for (kw in m.keywords) {
                if (t.contains(kw) || packed.contains(kw.replace(" ", ""))) {
                    hits++
                    if (kw.length > longest) longest = kw.length
                }
            }
            if (hits == 0) continue
            if (best == null || hits > bestHits || (hits == bestHits && longest > bestLen)) {
                best = m; bestHits = hits; bestLen = longest
            }
        }
        best ?: return null
        val rs = best.responses
        var reply = rs[Random.nextInt(rs.size)]
        val name = userName?.trim()?.takeUnless { it.isEmpty() } ?: "دوست من"
        reply = reply
            .replace("{user_name}", name)
            .replace("{consumed_kcal}", Fa.kcal(consumedKcal))
            .replace("{remaining_kcal}", Fa.kcal(remainingKcal))
        if (best.chips.isNotEmpty()) {
            reply += "\n\n💬 می‌تونی بپرسی: «" + best.chips.joinToString("» یا «") + "»"
        }
        return reply
    }

    // ---------- ۲) جایگزین‌های هوشمند ----------
    /** فقط با این فعل‌ها فعال می‌شود تا سؤال‌های کالری‌محور دست‌نخورده بمانند */
    private val swapVerbs = listOf(
        "هوس", "دلم", "ولع", "جایگزین", "به جای", "بدل", "تعویض",
        "کمتر بخورم", "کنار بذارم", "کنار بزارم", "میل دارم", "دوست دارم بخورم"
    )

    fun swapReply(text: String): String? {
        val pool = KaloAssets.smartSwaps
        if (pool.isEmpty()) return null
        val t = KaloAssets.norm(text).lowercase()
        if (t.isBlank()) return null
        val packed = t.replace(" ", "")
        val hasVerb = swapVerbs.any { t.contains(it) || packed.contains(it.replace(" ", "")) }
        if (!hasVerb) return null
        var best: SmartSwapItem? = null
        var bestHits = 0
        var bestLen = 0
        for (item in pool) {
            var hits = 0
            var longest = 0
            for (kw in item.keywords) {
                if (t.contains(kw) || packed.contains(kw.replace(" ", ""))) {
                    hits++
                    if (kw.length > longest) longest = kw.length
                }
            }
            if (hits == 0) continue
            if (best == null || hits > bestHits || (hits == bestHits && longest > bestLen)) {
                best = item; bestHits = hits; bestLen = longest
            }
        }
        best ?: return null
        val it = best
        return buildString {
            append("🤔 هوس «")
            append(it.cravingFood)
            append("» کرده‌ای؟ کاملاً عادیه، من کنارتم 😊\n\nاین خوراکی حدود ")
            append(Fa.kcal(it.badKcalApprox.toDouble()))
            append(" کیلوکالری داره؛ اینا جایگزین‌های هوشمندش:\n")
            it.options.forEachIndexed { idx, op ->
                append("\n")
                append(if (idx == 0) "1️⃣ " else "2️⃣ ")
                append(op.name)
                append(" — حدود ")
                append(Fa.kcal(op.kcal.toDouble()))
                append(" کیلوکالری (")
                append(Fa.num(op.savedKcal))
                append(" کیلوکالری کمتر!)")
                if (op.tip.isNotBlank()) {
                    append("\n💡 ")
                    append(op.tip)
                }
            }
            if (it.compromiseRule.isNotBlank()) {
                append("\n\n⚖️ راه مصالحه: ")
                append(it.compromiseRule)
            }
        }
    }

    // ---------- ۳) پیشنهاد وعدهٔ واقعی ----------
    fun mealComboReply(text: String, remainingKcal: Double): String? {
        val pool = KaloAssets.mealCombos
        if (pool.isEmpty()) return null
        val t = KaloAssets.norm(text).lowercase()
        if (t.isBlank()) return null
        // شرایط پزشکی → لایهٔ تخصصی بعدی پاسخ بدهد
        if (t.contains("دیابت") || t.contains("فشار") || t.contains("کبد") || t.contains("کلسترول") ||
            t.contains("نقرس") || t.contains("کلیه") || t.contains("باردار") || t.contains("شیرده") ||
            t.contains("جایگزین") || t.contains("به جای")
        ) return null
        val packed = t.replace(" ", "")
        val asked = listOf("صبحانه", "سحری", "ناهار", "شام", "افطار", "میان وعده")
            .firstOrNull { t.contains(it) || packed.contains(it.replace(" ", "")) } ?: return null
        val suggestWords = listOf(
            "چی بخورم", "چی بخورام", "چی بخور", "چی درست کنم", "چی خوبه",
            "پیشنهاد", "سفارش", "چی بپزم", "دستور"
        )
        if (suggestWords.none { t.contains(it) }) return null
        val mealWord = when (asked) {
            "سحری" -> "صبحانه"
            "افطار" -> "شام"
            else -> asked
        }
        val rem = remainingKcal.toInt()
        val buckets = when (mealWord) {
            "صبحانه" -> listOf("200_to_350", "350_to_550", "under_200")
            "ناهار" -> if (rem >= 550) listOf("550_to_750", "350_to_550") else listOf("350_to_550", "200_to_350")
            else -> when {
                rem >= 350 -> listOf("350_to_550", "200_to_350")
                rem >= 150 -> listOf("200_to_350", "under_200")
                else -> listOf("under_200")
            }
        }
        val candidates = buckets.asSequence().flatMap { b ->
            pool.asSequence().filter { it.kcalBucket == b && it.mealTypes.any { m -> m == mealWord } }
        }.filter { m -> m.avoidForHabits.none { a -> t.contains(a) } }.toList()
        if (candidates.isEmpty()) return null
        val pick = candidates[Random.nextInt(candidates.size)]
        return buildString {
            append("🍽 پیشنهاد کالو برای ")
            append(mealWord)
            append(":\n\n«")
            append(pick.title)
            append("» — حدود ")
            append(Fa.kcal(pick.exactKcal.toDouble()))
            append(" کیلوکالری\n🥩 پروتئین ")
            append(Fa.num(pick.proteinG))
            append(" گرم • 🍞 کربوهیدرات ")
            append(Fa.num(pick.carbsG))
            append(" گرم • 🧈 چربی ")
            append(Fa.num(pick.fatG))
            append(" گرم\n🛒 مواد: ")
            append(pick.ingredients)
            append("\n💡 ")
            append(pick.why)
            if (rem > 0) {
                append("\n\nبا بودجهٔ باقی‌موندهٔ امروزت (")
                append(Fa.kcal(rem.toDouble()))
                append(" کیلوکالری) هم جور درمیاد ✅")
            }
        }
    }

    // ---------- ۴) مکالمهٔ دنباله‌دار ----------
    /** موضوع → واژه‌های آشکارساز (واژه‌های کوتاه فقط به‌صورت واژهٔ مستقل چک می‌شوند) */
    private val topicKeywords = linkedMapOf(
        "rice" to listOf("برنج", "کته", "چلو", "پلو", "ته دیگ"),
        "bread" to listOf("نان", "سنگک", "بربری", "تافتون", "لواش"),
        "water" to listOf("آب"),
        "coffee" to listOf("قهوه", "نسکافه", "کاپوچینو", "کافئین"),
        "exercise" to listOf("ورزش", "پیاده روی", "پیاده‌روی", "تمرین", "اسکوات", "گام"),
        "sleep" to listOf("خواب", "بی‌خوابی", "می خوابم"),
        "dinner" to listOf("شام"),
        "sweets" to listOf("شیرینی", "شکلات", "کیک", "دسر", "بستنی"),
        "breakfast" to listOf("صبحانه"),
        "snack" to listOf("میان وعده", "میان‌وعده", "اسنک"),
        "tea" to listOf("چای"),
        "fruit" to listOf("میوه"),
        "egg" to listOf("تخم مرغ", "تخم‌مرغ"),
        "cheese" to listOf("پنیر"),
        "restaurant" to listOf("رستوران", "کافه", "مهمونی", "دعوت"),
        "cheat_day" to listOf("روز آزاد", "جبران", "فستینگ")
    )

    @Volatile private var lastTopic: String? = null

    /** فراخوانی برای هر پیام کاربر — آخرین موضوع گفت‌وگو را به‌خاطر می‌سپارد */
    fun rememberTopic(text: String) {
        val t = KaloAssets.norm(text).lowercase()
        if (t.isBlank()) return
        val tokens = t.split(' ').filter { it.isNotBlank() }
        val packed = t.replace(" ", "")
        for ((topic, kws) in topicKeywords) {
            for (kw in kws) {
                val k = KaloAssets.norm(kw).lowercase()
                if (k.isBlank()) continue
                val hit = if (k.length <= 3) {
                    // واژه‌های کوتاه مثل «آب» و «چای» فقط به‌صورت واژهٔ مستقل تا «آبلیمو» و «چایخوری» اشتباه نشوند
                    tokens.any { it == k }
                } else {
                    t.contains(k) || packed.contains(k.replace(" ", ""))
                }
                if (hit) {
                    lastTopic = topic
                    return
                }
            }
        }
    }

    /** پاسخ دنباله‌دار اگر کاربر دربارهٔ موضوع قبلی سؤال کوتاه پرسیده باشد */
    fun contextReply(text: String): String? {
        val topic = lastTopic ?: return null
        val pool = KaloAssets.conversationContexts
        if (pool.isEmpty()) return null
        val t = KaloAssets.norm(text).lowercase()
        if (t.isBlank()) return null
        val packed = t.replace(" ", "")
        for (c in pool) {
            if (c.topic != topic) continue
            val hit = c.followUps.any { f ->
                val k = KaloAssets.norm(f).lowercase()
                k.isNotBlank() && (t.contains(k) || packed.contains(k.replace(" ", "")))
            }
            if (hit) return c.reply
        }
        return null
    }
}
