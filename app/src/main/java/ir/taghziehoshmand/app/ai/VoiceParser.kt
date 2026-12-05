package ir.taghziehoshmand.app.ai

import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.data.model.Food

/**
 * پارسر آفلاین جملهٔ صوتی فارسی (ثبت صوتی غذا بدون اینترنت — نسخه ۱.۵.۲):
 * «دو کباب و یک بشقاب برنج خوردم» → [کباب ×۲ سیخ، برنج ۳۵۰ گرم]
 *
 * نام غذا از پایگاه دادهٔ داخلی (۳۳۹ غذا) مطابقت داده می‌شود و مقدار با
 * واژه‌های رایج حجم (بشقاب، کف دست، قاشق، لیوان، تکه، حبه، سیخ…) یا تعداد
 * تخمین زده می‌شود. هیچ وابستگی شبکه‌ای ندارد.
 */
/** یک غذای پارس‌شده از جملهٔ صوتی/متنی (از نسخهٔ ۱.۹ اینجا تعریف می‌شود) */
data class ParsedFood(
    val name: String,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carb: Double,
    val fat: Double
)

object VoiceParser {

    /** نرمال‌سازی: حروف عربی→فارسی، نیم‌فاصله→فاصله، فشردگی فاصله‌ها */
    private fun norm(s: String): String = s
        .replace('\u200c', ' ')
        .replace('ي', 'ی').replace('ك', 'ک').replace('ة', 'ه')
        .replace('أ', 'ا').replace('إ', 'ا').replace('ؤ', 'و').replace('ئ', 'ی')
        .replace(Regex("\\s+"), " ").trim()

    /** واژه‌های کمیت — ترکیبی‌ها اول */
    private val qtyWords: List<Pair<String, Double>> = listOf(
        "دو و نیم" to 2.5, "یک و نیم" to 1.5, "یه و نیم" to 1.5,
        "نیم" to 0.5, "نصف" to 0.5, "ربع" to 0.25,
        "یه" to 1.0, "یک" to 1.0, "دو" to 2.0, "سه" to 3.0, "چهار" to 4.0,
        "پنج" to 5.0, "شش" to 6.0, "هفت" to 7.0, "هشت" to 8.0, "ده" to 10.0
    )

    /** واحد‌های حجم → گرم تقریبی؛ ترکیبی‌ها اول. مقدار -۱ یعنی «سیروینگ استاندارد غذایی» */
    private val unitGrams: List<Pair<String, Double>> = listOf(
        "قاشق غذاخوری" to 15.0, "قاشق چای خوری" to 7.0, "قاشق سرپول" to 10.0,
        "کف دست" to 100.0, "مشتی" to 30.0, "مشت" to 30.0,
        "بشقاب" to 350.0, "پشقاب" to 350.0, "کاسه" to 250.0, "ظرف" to 400.0,
        "لیوان" to 240.0, "استکان" to 200.0, "پیمانه" to 200.0, "پیاله" to 200.0,
        "سیخ" to 120.0, "تکه" to 60.0, "برش" to 50.0, "حبه" to 5.0, "قطعه" to 60.0,
        "عدد" to -1.0, "دانه" to -1.0
    )

    /** واژه‌های پرتکرار غیرغذایی که قبل از تطبیق از جمله پاک می‌شوند */
    private val fillers = listOf(
        "می خوردم", "می خورم", "می خورد", "خوردم", "خورد", "بخورم", "بخور",
        "امروز", "صبحانه", "صبح", "ناهار", "شام", "میان وعده", "میان وعده ام",
        "داشتم", "مقدار", "حدود", "تقریبا", "فقط", "لطفا", "ثبت", "کن",
        "را", "رو", "هم", "که", "با", "برای", "کم", "زیاد", "سفارش", "دادم",
        "تا", "از", "های", "اند"
    )

    /**
     * جملهٔ صوتی → لیست غذاها با مقدار تخمینی.
     * جمله بر اساس «و»/«با»/ویرگول به قطعه‌های غذایی شکسته می‌شود و هر قطعه
     * جداگانه به یک غذای پایگاه داده تطبیق داده می‌شود.
     */
    fun parse(text: String, foods: List<Food>): List<ParsedFood> {
        val clean = norm(Fa.latin(text))
        if (clean.isBlank()) return emptyList()
        val segments = clean.split(Regex("\\s+و\\s+|\\s+با\\s+|[،,؛;]"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val result = mutableListOf<ParsedFood>()
        segments.forEach { seg ->
            if (result.size >= 8) return result
            parseSegment(seg, foods)?.let { result.add(it) }
        }
        return result.distinctBy { it.name to (it.grams * 10).toInt() }.take(8)
    }

    /** پارس یک قطعه جمله مثل «دو کف دست مرغ» → Food + گرم تخمینی */
    private fun parseSegment(seg: String, foods: List<Food>): ParsedFood? {
        var work = " $seg "

        // ۱) کمیت عددی (ارقام قبلاً با Fa.latin لاتین شده‌اند) + پسوند «تا»
        var qty: Double? = null
        Regex("(\\d+(?:\\.\\d+)?)(\\s*تا)?").find(work)?.let { m ->
            qty = m.groupValues[1].toDoubleOrNull()
            work = work.removeRange(m.range.first, m.range.last + 1)
        }

        // ۲) کمیت واژه‌ای (دو، نیم، ربع…)
        if (qty == null) {
            for ((w, v) in qtyWords) {
                val i = work.indexOf(" $w ")
                if (i >= 0) {
                    qty = v
                    work = work.removeRange(i, i + w.length + 2)
                    break
                }
            }
        }

        // ۳) واحد حجم (بشقاب، کف دست، قاشق…)
        var unitLabel: String? = null
        var unitG = -1.0
        for ((u, g) in unitGrams) {
            val i = work.indexOf(u)
            if (i >= 0) {
                unitLabel = u
                unitG = g
                work = work.removeRange(i, i + u.length)
                break
            }
        }

        // ۴) پاک‌سازی واژه‌های پرتکرار غیرغذایی
        fillers.forEach { f -> work = work.replace(" $f ", " ") }
        val query = norm(work)
        if (query.isBlank()) return null

        val food = matchIn(query, foods) ?: return null

        // ۵) گرم تخمینی: واحد × تعداد، در نبود واحد تعداد × سیروینگ استاندارد
        val grams = when {
            unitG > 0.0 && qty != null -> unitG * qty!!
            unitG > 0.0 -> unitG
            qty != null -> food.servingGrams.toDouble() * qty!!
            else -> food.servingGrams.toDouble()
        }.coerceIn(1.0, 3000.0)

        val f = grams / 100.0
        return ParsedFood(
            name = food.name + (unitLabel?.takeIf { it != "عدد" && it != "دانه" }?.let { " ($it)" } ?: ""),
            grams = grams,
            kcal = food.kcal100 * f,
            protein = food.protein100 * f,
            carb = food.carb100 * f,
            fat = food.fat100 * f
        )
    }

    /** بهترین تطبیق جملهٔ باقیمانده با نام غذاهای پایگاه داده */
    private fun matchIn(query: String, foods: List<Food>): Food? {
        val q = norm(query)
        if (q.isBlank()) return null
        var best: Food? = null
        var bestScore = 0.0
        for (f in foods) {
            val fn = norm(f.name)
            if (fn.isBlank()) continue
            val s = when {
                q == fn -> 1.0
                containsWord(q, fn) -> 0.85
                containsWord(fn, q) -> 0.8
                else -> tokenScore(q, fn)
            }
            if (s > bestScore) {
                bestScore = s
                best = f
            }
        }
        return if (bestScore >= 0.5) best else null
    }

    /** تطبیق کلمه‌به‌کلمه با پوشانی نسبت به نام کوتاه‌تر */
    private fun tokenScore(q: String, fn: String): Double {
        val qt = q.split(' ').filter { it.length > 1 }.toSet()
        val ft = fn.split(' ').filter { it.length > 1 }.toSet()
        if (qt.isEmpty() || ft.isEmpty()) return 0.0
        val inter = qt.count { it in ft }
        return inter.toDouble() / minOf(qt.size, ft.size).toDouble()
    }

    /** شامل بودن دقیق کلمه (نه زیررشتهٔ ناقص) — برای جلوگیری از تطبیق نادرست */
    private fun containsWord(hay: String, needle: String): Boolean {
        if (needle.isBlank()) return false
        return Regex("(^| )" + Regex.escape(needle) + "($| )").containsMatchIn(hay)
    }
}
