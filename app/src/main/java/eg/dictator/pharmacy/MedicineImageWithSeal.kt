package eg.dictator.pharmacy

import android.graphics.Paint
import android.graphics.BitmapFactory
import android.graphics.Path
import android.graphics.RectF
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale

/**
 * Displays a medicine pack with a small circular pharmacy ownership seal.
 * The source image is never modified; the seal is composited at render time.
 */
@Composable
internal fun MedicineImageWithSeal(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    searchName: String? = null
) {
    val appContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var resolvedModel by remember(model, searchName) { mutableStateOf<Any?>(null) }
    var fallbackAttempted by remember(model, searchName) { mutableStateOf(false) }
    LaunchedEffect(model, searchName) {
        fallbackAttempted = false
        // Decode bundled Android assets directly. This avoids relying on Coil's URI
        // fetcher for file:///android_asset paths, which can leave a blank image view.
        val assetPrefix = "file:///android_asset/"
        resolvedModel = if (model is String && model.startsWith(assetPrefix)) {
            withContext(Dispatchers.IO) {
                runCatching {
                    appContext.assets.open(model.removePrefix(assetPrefix)).use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }.getOrNull()
            }
        } else {
            model
        }
        // Search automatically only when no bundled/curated image is available.
        if (resolvedModel == null && !searchName.isNullOrBlank()) {
            resolvedModel = searchCommonsPackageImage(appContext, searchName)
        }
    }
    Box(modifier) {
        AsyncImage(
            model = resolvedModel,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            onError = {
                if (!fallbackAttempted && !searchName.isNullOrBlank()) {
                    fallbackAttempted = true
                    scope.launch {
                        resolvedModel = searchCommonsPackageImage(appContext, searchName, forceRefresh = true)
                    }
                }
            }
        )
        Canvas(Modifier.fillMaxSize()) {
            // The pharmacy mark is a translucent overlay; the original medicine
            // packaging and manufacturer marks remain completely untouched.
            val diameter = size.minDimension * 0.46f
            if (diameter < 14.dp.toPx()) return@Canvas
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val radius = diameter * 0.48f
            val ring = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val blue = android.graphics.Color.argb(92, 28, 93, 151)
                val crimson = android.graphics.Color.argb(112, 116, 35, 104)
                val pale = android.graphics.Color.argb(78, 255, 255, 255)
                val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = blue
                    style = Paint.Style.STROKE
                    strokeWidth = diameter * 0.018f
                }
                native.drawCircle(cx, cy, radius, outer)
                outer.strokeWidth = diameter * 0.009f
                native.drawCircle(cx, cy, radius * 0.91f, outer)

                val upper = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = blue
                    textSize = diameter * 0.105f
                    typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val upperPath = Path().apply {
                    addArc(RectF(cx - radius * 0.79f, cy - radius * 0.79f, cx + radius * 0.79f, cy + radius * 0.79f), 205f, 130f)
                }
                native.drawTextOnPath("Ahmed Fouly", upperPath, 0f, 0f, upper)

                val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = blue
                    textSize = diameter * 0.12f
                    textAlign = Paint.Align.CENTER
                }
                native.drawText("★", cx - radius * 0.72f, cy + diameter * 0.05f, starPaint)
                native.drawText("★", cx + radius * 0.72f, cy + diameter * 0.05f, starPaint)

                // Simplified bowl-and-serpent pharmacy emblem matching the approved mark.
                val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = blue
                    style = Paint.Style.STROKE
                    strokeWidth = diameter * 0.045f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val bowl = Path().apply {
                    moveTo(cx - diameter * 0.25f, cy - diameter * 0.02f)
                    lineTo(cx + diameter * 0.25f, cy - diameter * 0.02f)
                    lineTo(cx + diameter * 0.17f, cy + diameter * 0.13f)
                    lineTo(cx - diameter * 0.17f, cy + diameter * 0.13f)
                    close()
                }
                native.drawPath(bowl, iconPaint)
                val snake = Path().apply {
                    moveTo(cx, cy + diameter * 0.13f)
                    cubicTo(cx - diameter * 0.17f, cy - diameter * 0.02f, cx + diameter * 0.20f, cy - diameter * 0.12f, cx + diameter * 0.06f, cy - diameter * 0.27f)
                    cubicTo(cx - diameter * 0.02f, cy - diameter * 0.35f, cx - diameter * 0.14f, cy - diameter * 0.29f, cx - diameter * 0.10f, cy - diameter * 0.20f)
                }
                native.drawPath(snake, iconPaint)
                native.drawCircle(cx + diameter * 0.06f, cy - diameter * 0.29f, diameter * 0.025f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blue })

                val pharmacy = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = blue
                    textSize = diameter * 0.105f
                    typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                native.drawText("pharmacy &", cx, cy + diameter * 0.29f, pharmacy)

                val bottomPath = Path().apply {
                    addArc(RectF(cx - radius * 0.78f, cy - radius * 0.78f, cx + radius * 0.78f, cy + radius * 0.78f), 48f, 84f)
                }
                val dictator = Paint(pharmacy).apply {
                    color = crimson
                    textSize = diameter * 0.115f
                }
                native.drawTextOnPath("Dictator_EG", bottomPath, 0f, 0f, dictator)
            }
        }
    }
}


/**
 * Online fallback for medicines without a bundled exact package photo.
 * English and Arabic trade names are tried separately. Candidates must match the
 * leading brand token and the strength/name tokens; generic drug illustrations are rejected.
 */
private suspend fun searchCommonsPackageImage(context: Context, rawName: String, forceRefresh: Boolean = false): String? = withContext(Dispatchers.IO) {
    val variants = rawName.split("|").map { it.trim().replace(Regex("\\s+"), " ").take(100) }
        .filter { it.length >= 3 }.distinct()
    if (variants.isEmpty()) return@withContext null
    try {
        val key = "v3_" + rawName.lowercase().hashCode().toUInt().toString(16)
        val prefs = context.getSharedPreferences("medicine_package_photo_cache", Context.MODE_PRIVATE)
        if (forceRefresh) prefs.edit().remove(key).apply()
        if (!forceRefresh) prefs.getString(key, null)?.takeIf { it.startsWith("https://") }?.let {
            return@withContext it
        }
        val ignored = setOf("medicine", "medicines", "tablet", "tablets", "capsule", "capsules",
            "package", "packaging", "photo", "image", "drug", "drugs", "mg", "ml", "tab", "cap")
        for (query in variants) {
            val tokens = query.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.length >= 3 && it !in ignored }
            if (tokens.isEmpty()) continue
            val url = URL(
                "https://commons.wikimedia.org/w/api.php?action=query&generator=search" +
                    "&gsrnamespace=6&gsrlimit=30&gsrsearch=" + Uri.encode(query + " medicine") +
                    "&prop=imageinfo&iiprop=url|mime&iiurlwidth=640&format=json"
            )
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("User-Agent", "DictatorPharmacy/0.4 (medicine package image lookup)")
            }
            if (connection.responseCode !in 200..299) {
                connection.disconnect()
                continue
            }
            val json = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()
            val pages = JSONObject(json).optJSONObject("query")?.optJSONObject("pages") ?: continue
            val brandToken = tokens.first()
            val requiredMatches = if (tokens.size <= 2) tokens.size else (tokens.size + 1) / 2
            val candidate = pages.keys().asSequence().mapNotNull { pages.optJSONObject(it) }
                .mapNotNull { page ->
                    val title = page.optString("title").lowercase()
                    val info = page.optJSONArray("imageinfo")?.optJSONObject(0)
                    val thumb = info?.optString("thumburl").orEmpty()
                    val mime = info?.optString("mime").orEmpty()
                    val matched = tokens.count { title.contains(it) }
                    if (thumb.startsWith("https://") && mime.startsWith("image/") &&
                        title.contains(brandToken) && matched >= requiredMatches) {
                        Triple(thumb, matched, title.length)
                    } else null
                }.sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenBy { it.third })
                .firstOrNull()?.first
            if (candidate != null) {
                prefs.edit().putString(key, candidate).apply()
                return@withContext candidate
            }
        }
        null
    } catch (_: Exception) {
        null
    }
}
