package ir.taghziehoshmand.app.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * کلاینت سبک HTTP — نسخهٔ ۱.۱۳.۸: پس از حذف کامل هوش مصنوعی آنلاین،
 * فقط متد GET برای سرویس‌های دادهٔ عمودی غیر هوش مصنوعی (مانند OpenFoodFacts) نگه داشته شد.
 */
object AiHttp {

    suspend fun get(urlStr: String, headers: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 30000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            stream?.let {
                BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).use { r -> r.readText() }
            } ?: ""
        } finally {
            conn.disconnect()
        }
    }
}
