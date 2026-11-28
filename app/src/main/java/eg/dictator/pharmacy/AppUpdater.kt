package eg.dictator.pharmacy

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AppRelease(
    val tag: String,
    val name: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String?
)

object AppUpdater {
    private const val UPDATE_PREFERENCES = "dictator_pharmacy_updates"
    private const val PENDING_APK_PATH = "pending_apk_path"
    private const val LATEST_RELEASE =
        "https://api.github.com/repos/DictatorEG2/Dictator-Pharmacy/releases/latest"
    private const val MAX_APK_BYTES = 200L * 1024L * 1024L
    private const val MAX_REDIRECTS = 5
    private val releaseHosts = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    fun checkForUpdate(): AppRelease? {
        val connection = (URL(LATEST_RELEASE).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Dictator-Pharmacy-Android")
            instanceFollowRedirects = false
        }
        try {
            val responseCode = connection.responseCode
            // GitHub returns 404 when no non-draft release exists yet. This is a
            // normal first-install state, not a network failure.
            if (responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("تعذر فحص التحديثات (HTTP $responseCode).")
            }

            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name").removePrefix("v").removePrefix("V")
            if (tag.isBlank()) throw IOException("بيانات الإصدار غير مكتملة.")

            val current = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")
            if (compareVersions(tag, current) <= 0) return null

            val assets = json.optJSONArray("assets")
                ?: throw IOException("الإصدار لا يحتوي على ملفات تنزيل.")
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                if (!asset.optString("name").endsWith(".apk", ignoreCase = true)) continue

                val downloadUrl = asset.optString("browser_download_url")
                validateReleaseUrl(downloadUrl)
                val size = asset.optLong("size", -1L)
                if (size <= 0L || size > MAX_APK_BYTES) {
                    throw IOException("حجم ملف التحديث غير صالح.")
                }

                val digest = asset.optString("digest").removePrefix("sha256:")
                    .takeIf { it.matches(Regex("^[a-fA-F0-9]{64}$")) }
                    ?: throw IOException("الإصدار لا يحتوي على بصمة SHA-256 موثوقة.")

                return AppRelease(
                    tag = tag,
                    name = json.optString("name").takeIf { it.isNotBlank() } ?: "الإصدار $tag",
                    apkUrl = downloadUrl,
                    apkSize = size,
                    sha256 = digest
                )
            }
            throw IOException("الإصدار الجديد منشور لكن ملف APK غير مرفق به.")
        } finally {
            connection.disconnect()
        }
    }

    fun downloadRelease(context: Context, release: AppRelease): File {
        validateReleaseUrl(release.apkUrl)
        if (release.apkSize <= 0L || release.apkSize > MAX_APK_BYTES) {
            throw IOException("حجم ملف التحديث غير صالح.")
        }
        val expectedHash = release.sha256
            ?.takeIf { it.matches(Regex("^[a-fA-F0-9]{64}$")) }
            ?: throw IOException("لا يمكن تثبيت تحديث دون بصمة SHA-256 موثوقة.")

        val directory = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
            ?: throw IOException("مساحة التنزيل غير متاحة.")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("تعذر تجهيز مجلد التحديث.")
        }

        val safeTag = release.tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val apk = File(directory, "dictator-pharmacy-$safeTag.apk")
        val partial = File(directory, "dictator-pharmacy-$safeTag.apk.part")
        partial.delete()

        val connection = openReleaseAsset(release.apkUrl)
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("فشل تنزيل التحديث (HTTP ${connection.responseCode}).")
            }
            val responseLength = connection.contentLengthLong
            if (responseLength > 0L && responseLength != release.apkSize) {
                throw IOException("حجم ملف التحديث لا يطابق بيانات الإصدار.")
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            connection.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_APK_BYTES || total > release.apkSize) {
                            throw IOException("ملف التحديث تجاوز الحجم المعلن.")
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }
            }

            if (total != release.apkSize) {
                throw IOException("اكتمل التنزيل بحجم غير مطابق.")
            }
            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                throw IOException("فشل التحقق من سلامة ملف التحديث.")
            }

            val hasZipHeader = partial.inputStream().use { input ->
                val header = ByteArray(4)
                input.read(header) == 4 &&
                    header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
            }
            if (!hasZipHeader) throw IOException("الملف الذي تم تنزيله ليس حزمة APK صالحة.")

            if (apk.exists() && !apk.delete()) throw IOException("تعذر استبدال ملف التحديث القديم.")
            if (!partial.renameTo(apk)) throw IOException("تعذر حفظ ملف التحديث بعد التحقق.")
            context.getSharedPreferences(UPDATE_PREFERENCES, Context.MODE_PRIVATE)
                .edit().putString(PENDING_APK_PATH, apk.absolutePath).apply()
            return apk
        } catch (error: Exception) {
            partial.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    fun installOrRequestPermission(context: Context, apk: File): Boolean {
        if (!apk.isFile || apk.length() == 0L) {
            throw IOException("ملف التحديث غير موجود أو فارغ.")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            context.getSharedPreferences(UPDATE_PREFERENCES, Context.MODE_PRIVATE)
                .edit().putString(PENDING_APK_PATH, apk.absolutePath).apply()
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settings)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        val install = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.getSharedPreferences(UPDATE_PREFERENCES, Context.MODE_PRIVATE)
            .edit().remove(PENDING_APK_PATH).apply()
        context.startActivity(install)
        return true
    }

    fun installPendingIfPermitted(context: Context): Boolean {
        val preferences = context.getSharedPreferences(UPDATE_PREFERENCES, Context.MODE_PRIVATE)
        val path = preferences.getString(PENDING_APK_PATH, null) ?: return false
        return try {
            val downloadDirectory = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
                ?.canonicalFile ?: return false
            val apk = File(path).canonicalFile
            if (apk.parentFile != downloadDirectory || !apk.isFile || apk.length() == 0L) {
                preferences.edit().remove(PENDING_APK_PATH).apply()
                return false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) return false
            installOrRequestPermission(context, apk)
        } catch (_: Exception) {
            false
        }
    }

    private fun validateReleaseUrl(value: String) {
        val uri = Uri.parse(value)
        if (uri.scheme != "https" || uri.host !in releaseHosts || uri.userInfo != null || (uri.port != -1 && uri.port != 443)) {
            throw IOException("رابط تنزيل التحديث غير موثوق.")
        }
    }

    private fun openReleaseAsset(value: String): HttpURLConnection {
        var current = URL(value)
        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            validateReleaseUrl(current.toString())
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Dictator-Pharmacy-Android")
                setRequestProperty("Accept", "application/vnd.android.package-archive")
            }
            val status = connection.responseCode
            if (status in setOf(301, 302, 303, 307, 308)) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank() || redirectCount == MAX_REDIRECTS) {
                    throw IOException("تعذر التحقق من مسار تنزيل التحديث.")
                }
                current = URL(current, location)
                validateReleaseUrl(current.toString())
            } else {
                return connection
            }
        }
        throw IOException("تجاوز رابط التحديث عدد التحويلات المسموح.")
    }

    private data class Version(
        val major: Long,
        val minor: Long,
        val patch: Long,
        val prerelease: List<String>?
    )

    private fun parseVersion(value: String): Version {
        val match = Regex(
            "^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)(?:-([0-9A-Za-z.-]+))?(?:\\+[0-9A-Za-z.-]+)?$"
        ).matchEntire(value)
            ?: throw IOException("صيغة رقم الإصدار غير صالحة: $value")

        val prerelease = match.groupValues[4].takeIf { it.isNotEmpty() }?.split(".")
        if (prerelease.orEmpty().any { it.isEmpty() || (it.all(Char::isDigit) && it.length > 1 && it.startsWith("0")) }) {
            throw IOException("صيغة الإصدار التجريبي غير صالحة.")
        }

        return Version(
            major = match.groupValues[1].toLongOrNull() ?: throw IOException("رقم إصدار خارج النطاق."),
            minor = match.groupValues[2].toLongOrNull() ?: throw IOException("رقم إصدار خارج النطاق."),
            patch = match.groupValues[3].toLongOrNull() ?: throw IOException("رقم إصدار خارج النطاق."),
            prerelease = prerelease
        )
    }

    private fun compareVersions(left: String, right: String): Int {
        val a = parseVersion(left)
        val b = parseVersion(right)
        compareValues(a.major, b.major).takeIf { it != 0 }?.let { return it }
        compareValues(a.minor, b.minor).takeIf { it != 0 }?.let { return it }
        compareValues(a.patch, b.patch).takeIf { it != 0 }?.let { return it }

        if (a.prerelease == null && b.prerelease == null) return 0
        if (a.prerelease == null) return 1
        if (b.prerelease == null) return -1

        for (index in 0 until maxOf(a.prerelease.size, b.prerelease.size)) {
            val leftPart = a.prerelease.getOrNull(index) ?: return -1
            val rightPart = b.prerelease.getOrNull(index) ?: return 1
            val leftNumeric = leftPart.all(Char::isDigit)
            val rightNumeric = rightPart.all(Char::isDigit)
            val comparison = when {
                leftNumeric && rightNumeric -> {
                    val leftTrimmed = leftPart.trimStart('0')
                    val rightTrimmed = rightPart.trimStart('0')
                    compareValues(leftTrimmed.length, rightTrimmed.length).takeIf { it != 0 }
                        ?: leftTrimmed.compareTo(rightTrimmed)
                }
                leftNumeric -> -1
                rightNumeric -> 1
                else -> leftPart.compareTo(rightPart)
            }
            if (comparison != 0) return comparison
        }
        return 0
    }
}
