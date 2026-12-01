package eg.dictator.pharmacy.network

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class PharmacyRegistration(
    val pharmacyId: String,
    val pharmacyName: String,
    val deviceId: String,
    val token: String,
    val role: String
)

/**
 * Minimal HTTPS client for the deployed Cloudflare Worker.
 * Call from Dispatchers.IO; this class never persists credentials.
 */
object PharmacyApi {
    const val BASE_URL = "https://dictator-pharmacy.dictatoreg.workers.dev"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000

    fun requestEnrollment(inviteCode: String, deviceName: String): JSONObject {
        require(inviteCode.matches(Regex("^[A-Fa-f0-9]{16}$"))) { "رمز الدعوة يجب أن يتكون من 16 حرفًا ورقمًا" }
        require(deviceName.isNotBlank()) { "اكتب اسم الجهاز" }
        val payload = JSONObject().put("code", inviteCode.trim().uppercase()).put("deviceName", deviceName.trim())
        val connection = (URL("$BASE_URL/v1/enroll").openConnection() as HttpURLConnection)
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val response = try { JSONObject(text) } catch (_: Exception) {
                throw IOException("استجابة غير مفهومة من الخادم")
            }
            if (status !in 200..299) {
                val code = response.optString("error", "server_error")
                throw IOException(when (code) {
                    "invite_invalid_or_expired" -> "رمز الدعوة غير صالح أو انتهت صلاحيته"
                    "enrollment_rate_limited" -> "محاولات الانضمام كثيرة. حاول لاحقًا"
                    else -> "تعذر إرسال طلب الانضمام: $code"
                })
            }
            if (response.optString("status") != "pending" || response.optString("deviceId").isBlank()) {
                throw IOException("لم يؤكد الخادم تسجيل طلب الانضمام")
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    fun enrollmentStatus(token: String): String {
        require(token.matches(Regex("^[a-f0-9]{64}$"))) { "رمز تسجيل الموظف غير صالح" }
        val connection = URL("$BASE_URL/v1/enrollment/status").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = JSONObject(stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty())
            if (status !in 200..299) throw IOException("تعذر التحقق من طلب الانضمام")
            return response.optString("status")
        } finally {
            connection.disconnect()
        }
    }

    fun signInWithDeviceToken(token: String): PharmacyRegistration {
        require(token.matches(Regex("^[a-f0-9]{64}$"))) { "رمز الدخول غير صحيح" }
        val connection = (URL("$BASE_URL/v1/me").openConnection() as HttpURLConnection)
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val response = try { JSONObject(text) } catch (_: Exception) {
                throw IOException("استجابة غير مفهومة من الخادم")
            }
            if (status !in 200..299) {
                val code = response.optString("error", "server_error")
                throw IOException(if (code == "authentication_required") "رمز الدخول غير صالح أو تم إيقاف الجهاز" else "تعذر تسجيل الدخول: $code")
            }
            val pharmacyId = response.optString("pharmacyId")
            val deviceId = response.optString("deviceId")
            val role = response.optString("role")
            if (pharmacyId.isBlank() || deviceId.isBlank() || response.optString("status") != "active") {
                throw IOException("هذا الجهاز لم تتم الموافقة عليه بعد")
            }
            return PharmacyRegistration(
                pharmacyId = pharmacyId,
                pharmacyName = "صيدلية مرتبطة",
                deviceId = deviceId,
                token = token,
                role = role
            )
        } finally {
            connection.disconnect()
        }
    }

    @Throws(IOException::class)
    fun registerPharmacy(pharmacyName: String, deviceName: String): PharmacyRegistration {
        require(pharmacyName.isNotBlank()) { "اكتب اسم الصيدلية" }
        require(deviceName.isNotBlank()) { "اكتب اسم الجهاز" }

        val payload = JSONObject()
            .put("pharmacyName", pharmacyName.trim())
            .put("deviceName", deviceName.trim())
            .toString()

        val connection = (URL("$BASE_URL/v1/pharmacies").openConnection() as HttpURLConnection)
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val response = try {
                JSONObject(responseText)
            } catch (_: Exception) {
                throw IOException("استجابة غير مفهومة من الخادم")
            }

            if (status !in 200..299) {
                val code = response.optString("error", "server_error")
                val message = when (code) {
                    "registration_rate_limited" -> "تم تجاوز عدد محاولات التسجيل. حاول لاحقًا."
                    "registration_security_not_configured" -> "تسجيل الصيدليات متوقف مؤقتًا لإعدادات الحماية."
                    else -> "تعذر إنشاء الصيدلية: $code"
                }
                throw IOException(message)
            }

            val result = PharmacyRegistration(
                pharmacyId = response.optString("pharmacyId"),
                pharmacyName = response.optString("pharmacyName"),
                deviceId = response.optString("deviceId"),
                token = response.optString("token"),
                role = response.optString("role")
            )
            if (result.pharmacyId.isBlank() || result.deviceId.isBlank() ||
                !result.token.matches(Regex("^[a-f0-9]{64}$")) || result.role != "manager"
            ) {
                throw IOException("بيانات تسجيل الصيدلية غير مكتملة")
            }
            return result
        } finally {
            connection.disconnect()
        }
    }
}
