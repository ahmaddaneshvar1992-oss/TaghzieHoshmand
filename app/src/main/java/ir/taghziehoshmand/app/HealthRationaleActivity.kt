package ir.taghziehoshmand.app

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

/** توضیح مجوزهای Health Connect برای اندروید ۱۳ و پایین‌تر (نسخهٔ ۱.۹) */
class HealthRationaleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(0xFF10243A.toInt())
        }
        val tv = TextView(this).apply {
            text = getString(ir.taghziehoshmand.app.R.string.health_privacy_desc)
            setTextColor(0xFFEAF2FA.toInt())
            textSize = 15f
            gravity = Gravity.CENTER
        }
        box.addView(tv)
        setContentView(box)
    }
}
