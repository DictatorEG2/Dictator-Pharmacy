package eg.dictator.pharmacy.network

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class CommunityImageUploadResult(val imageUrl: String, val uploaded: Boolean)

/**
 * App-wide medicine photo catalogue. Reads are public so every pharmacy can reuse a
 * contributed image; writes require an active pharmacy device credential.
 */
object CommunityMedicineImageApi {
    private val baseUrl = PharmacyApi.BASE_URL

    fun findImageUrl(medicineName: String): String? {
        val name = medicineName.trim().take(160)
        if (name.length < 3) return null
        val connection = URL("$baseUrl/v1/community-medicine-images?name=${encode(name)}")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 4500
            connection.readTimeout = 6500
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            if (status == 404) return null
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw IOException("تعذر البحث في مكتبة صور الأدوية")
            return JSONObject(text).optString("imageUrl").takeIf { it.startsWith("https://") }
        } finally {
            connection.disconnect()
        }
    }

    fun uploadImage(token: String, medicineName: String, jpegBytes: ByteArray): CommunityImageUploadResult {
        require(jpegBytes.isNotEmpty() && jpegBytes.size <= 350 * 1024) {
            "حجم الصورة بعد الضغط يجب ألا يتجاوز 350 كيلوبايت"
        }
        val name = medicineName.trim().take(160)
        require(name.length >= 3) { "اسم الدواء غير كافٍ لإضافة الصورة" }
        val connection = URL("$baseUrl/v1/community-medicine-images?name=${encode(name)}")
            .openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "PUT"
            connection.connectTimeout = 15000
            connection.readTimeout = 25000
            connection.doOutput = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "image/jpeg")
            connection.outputStream.use { it.write(jpegBytes) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val response = try { JSONObject(responseText) } catch (_: Exception) {
                throw IOException("استجابة رفع الصورة غير مفهومة")
            }
            if (status !in 200..299) {
                val code = response.optString("error", "server_error")
                throw IOException("تعذر نشر صورة الدواء: $code")
            }
            val imageUrl = response.optString("imageUrl").takeIf { it.startsWith("https://") }
                ?: throw IOException("لم يصل رابط الصورة المشتركة")
            return CommunityImageUploadResult(imageUrl, response.optBoolean("uploaded"))
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())
}
