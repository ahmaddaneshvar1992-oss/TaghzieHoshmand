package ir.taghziehoshmand.app.core

/** تبدیل اعداد لاتین به فارسی و قالب‌بندی‌های رایج */
object Fa {
    private val faDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun num(v: Any?): String {
        val s = v?.toString() ?: return ""
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(if (c in '0'..'9') faDigits[c - '0'] else c)
        return sb.toString()
    }

    /** عدد اعشاری با حداکثر [digits] رقم، بدون صفرهای اضافه */
    fun d(v: Double, digits: Int = 1): String {
        val s = if (v == v.toLong().toDouble()) v.toLong().toString()
        else String.format(java.util.Locale.US, "%.${digits}f", v).removeSuffix("0").removeSuffix(".")
        return num(s)
    }

    fun kcal(v: Double): String = num(kotlin.math.round(v).toLong())

    /** وزن مثل ۷۸٫۵ */
    fun weight(v: Double): String = d(v, 1)

    fun gram(v: Double): String = d(v, 0)

    /** قالب‌بندی سه‌رقمی اعداد با جداکننده فارسی (مثلاً ۲۵۰٬۰۰۰) */
    fun grouped(amount: Int): String {
        val formatted = String.format(java.util.Locale.US, "%,d", amount).replace(',', '٬')
        return num(formatted)
    }

    /** مبلغ با واحد تومان (مثلاً ۲۵۰٬۰۰۰ تومان) */
    fun toman(amount: Int): String = "${grouped(amount)} تومان"

    /** تبدیل ارقام فارسی/عربی به لاتین + علامت اعشار فارسی — برای پارس خروجی مدل AI */
    fun latin(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) when (c) {
            in '۰'..'۹' -> sb.append(('0' + (c - '۰')))
            in '٠'..'٩' -> sb.append(('0' + (c - '٠')))
            '٫' -> sb.append('.')
            '،' -> sb.append(',')
            else -> sb.append(c)
        }
        return sb.toString()
    }
}

/** محاسبات ساده روی روز (epochDay) */
object DayUtil {
    fun today(): Long = java.time.LocalDate.now().toEpochDay()
    fun date(dayId: Long): java.time.LocalDate = java.time.LocalDate.ofEpochDay(dayId)
    fun addDays(dayId: Long, n: Int): Long = dayId + n

    /** شروع هفته شمسی (شنبه) */
    fun startOfJalaliWeek(dayId: Long): Long {
        val d = date(dayId)
        // DayOfWeek: MONDAY=1..SUNDAY=7 ؛ شنبه در ایران آغاز هفته است
        val back = when (d.dayOfWeek) {
            java.time.DayOfWeek.SATURDAY -> 0
            java.time.DayOfWeek.SUNDAY -> 1
            java.time.DayOfWeek.MONDAY -> 2
            java.time.DayOfWeek.TUESDAY -> 3
            java.time.DayOfWeek.WEDNESDAY -> 4
            java.time.DayOfWeek.THURSDAY -> 5
            else -> 6
        }
        return dayId - back
    }
}

/** نرمال‌سازی و اعتبارسنجی شماره موبایل (بدون نیاز به پیامک تأیید) */
object PhoneUtil {
    private val irMobileRegex = Regex("^09\\d{9}$")

    fun filterPhoneInput(raw: String): String {
        val latin = Fa.latin(raw)
        val digits = latin.filter { it.isDigit() }
        return digits.take(13)
    }

    fun normalizeIranianMobile(raw: String): String {
        val digits = Fa.latin(raw).filter { it.isDigit() }
        return when {
            digits.startsWith("0098") && digits.length >= 14 -> "0" + digits.drop(4).take(10)
            digits.startsWith("98") && digits.length == 12 -> "0" + digits.drop(2)
            digits.startsWith("9") && digits.length == 10 -> "0$digits"
            else -> digits.take(11)
        }
    }

    fun isValidIranianMobile(raw: String): Boolean =
        irMobileRegex.matches(normalizeIranianMobile(raw))

    fun formatForDisplay(raw: String): String {
        val norm = normalizeIranianMobile(raw)
        if (!irMobileRegex.matches(norm)) return Fa.num(raw)
        return Fa.num("${norm.substring(0, 4)} ${norm.substring(4, 7)} ${norm.substring(7, 11)}")
    }
}

