package eg.dictator.pharmacy

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Permanent on-device storage for medicine photos.
 *
 * Before this existed the app only remembered the *address* of an online photo and relied on
 * Coil's disk cache, which Android may evict at any time; a medicine whose photo had been seen
 * could look blank again once the phone was offline. Now the photo itself is downloaded once,
 * resized (max 640 px) and saved as a JPEG in the app's private files folder, so it keeps
 * displaying with no internet at all.
 *
 * Also keeps a small "no photo found" ledger so a medicine without any photo is not searched
 * again on every scroll (entries expire after 3 days so new photos are eventually found).
 */
internal object MedicineImageStore {
    private const val DIR = "medicine_photos"
    private const val MISS_FILE = "medicine_photo_misses.txt"
    private const val MAX_DOWNLOAD_BYTES = 6 * 1024 * 1024
    private const val MAX_SIDE = 640
    private const val MISS_TTL_MS = 3L * 24L * 60L * 60L * 1000L
    private const val USER_AGENT = "DictatorPharmacy/0.4.2 (offline medicine photo cache)"

    private val downloadGate = Semaphore(3)
    private val missLock = Any()
    @Volatile private var misses: ConcurrentHashMap<String, Long>? = null
    private var unsavedMisses = 0

    fun hash(value: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    /** Id used for photos found by searching a medicine name. */
    fun nameId(rawName: String): String = "tarshouby_n2_" + hash(rawName.trim().lowercase())

    /** Id used for photos downloaded from one fixed address. */
    fun urlId(url: String): String = "u_" + hash(url)

    private fun dir(context: Context): File =
        File(context.applicationContext.filesDir, DIR).also { if (!it.isDirectory) it.mkdirs() }

    fun cached(context: Context, id: String): File? =
        File(dir(context), "$id.jpg").takeIf { it.isFile && it.length() > 0L }

    fun delete(context: Context, id: String) {
        File(dir(context), "$id.jpg").delete()
    }

    fun storedCount(context: Context): Int =
        dir(context).list()?.count { it.endsWith(".jpg") } ?: 0

    /** Returns the saved photo, downloading and saving it first when needed. Null when offline/unavailable. */
    suspend fun obtain(context: Context, id: String, url: String): File? {
        cached(context, id)?.let { return it }
        return withContext(Dispatchers.IO) { downloadGate.withPermit { downloadAndSave(context, id, url) } }
    }

    private fun downloadAndSave(context: Context, id: String, url: String): File? {
        if (!url.startsWith("https://")) return null
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 10000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "image/*")
            }
            if (connection.responseCode !in 200..299) return null
            if (connection.contentLengthLong > MAX_DOWNLOAD_BYTES) return null
            val bytes = connection.inputStream.use { readLimited(it) } ?: return null
            val bitmap = decodeScaled(bytes) ?: return null
            val target = File(dir(context), "$id.jpg")
            val temp = File(dir(context), "$id.tmp")
            temp.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out) }
            bitmap.recycle()
            if (!temp.renameTo(target)) {
                temp.delete()
                return null
            }
            return target
        } catch (_: Exception) {
            return null
        } finally {
            connection?.disconnect()
        }
    }

    private fun readLimited(stream: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_DOWNLOAD_BYTES) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /** Decodes, shrinks to MAX_SIDE and flattens transparency onto white (JPEG has no alpha). */
    private fun decodeScaled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val scale = MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else decoded
        val flat = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flat)
        canvas.drawColor(android.graphics.Color.WHITE)
        canvas.drawBitmap(scaled, 0f, 0f, null)
        if (scaled !== decoded) decoded.recycle()
        scaled.recycle()
        return flat
    }

    // ---- "no photo found" ledger ----

    private fun missMap(context: Context): ConcurrentHashMap<String, Long> {
        misses?.let { return it }
        synchronized(missLock) {
            misses?.let { return it }
            val map = ConcurrentHashMap<String, Long>()
            try {
                val file = File(context.applicationContext.filesDir, MISS_FILE)
                if (file.isFile) {
                    file.forEachLine { line ->
                        val parts = line.split('\t')
                        if (parts.size == 2) parts[1].toLongOrNull()?.let { map[parts[0]] = it }
                    }
                }
            } catch (_: Exception) {
                // An unreadable ledger only means some lookups are repeated.
            }
            misses = map
            return map
        }
    }

    fun recentlyMissed(context: Context, id: String): Boolean {
        val at = missMap(context)[id] ?: return false
        return System.currentTimeMillis() - at < MISS_TTL_MS
    }

    fun markMissed(context: Context, id: String) {
        missMap(context)[id] = System.currentTimeMillis()
        synchronized(missLock) {
            unsavedMisses++
            if (unsavedMisses >= 100) writeMisses(context)
        }
    }

    fun flushMisses(context: Context) {
        synchronized(missLock) { writeMisses(context) }
    }

    private fun writeMisses(context: Context) {
        val map = misses ?: return
        unsavedMisses = 0
        try {
            val now = System.currentTimeMillis()
            val text = map.entries.filter { now - it.value < MISS_TTL_MS }
                .joinToString("\n") { it.key + "\t" + it.value }
            File(context.applicationContext.filesDir, MISS_FILE).writeText(text)
        } catch (_: Exception) {
            // Best effort only.
        }
    }
}
