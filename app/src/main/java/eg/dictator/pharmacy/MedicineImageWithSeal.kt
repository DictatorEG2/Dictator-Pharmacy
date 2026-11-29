package eg.dictator.pharmacy

import android.graphics.Paint
import android.graphics.BitmapFactory
import android.graphics.Path
import android.graphics.RectF
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.LaunchedEffect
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
    var resolvedModel by remember(model, searchName) { mutableStateOf<Any?>(null) }
    LaunchedEffect(model, searchName) {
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
        // If a bundled asset cannot be decoded (or no local/curated image exists),
        // try the existing conservative online fallback instead of leaving a blank box.
        if (resolvedModel == null && !searchName.isNullOrBlank()) {
            resolvedModel = searchCommonsPackageImage(appContext, searchName)
        }
    }
    Box(modifier) {
        AsyncImage(
            model = resolvedModel,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale
        )
        Canvas(Modifier.fillMaxSize()) {
            val diameter = size.minDimension * 0.34f
            if (diameter < 24.dp.toPx()) return@Canvas
            val padding = size.minDimension * 0.035f
            val left = size.width - diameter - padding
            val top = size.height - diameter - padding
            val rect = RectF(left, top, left + diameter, top + diameter)
            val cx = rect.centerX()
            val cy = rect.centerY()
            val navy = android.graphics.Color.argb(190, 18, 43, 62)
            val crimson = android.graphics.Color.argb(190, 145, 28, 55)
            val gold = android.graphics.Color.argb(205, 205, 170, 105)
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = diameter * 0.035f
                    color = navy
                }
                native.drawCircle(cx, cy, diameter * 0.47f, paint)
                paint.strokeWidth = diameter * 0.018f
                paint.color = gold
                native.drawCircle(cx, cy, diameter * 0.405f, paint)

                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = navy
                    textSize = diameter * 0.105f
                    typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                    style = Paint.Style.FILL
                }
                val topPath = Path().apply {
                    addArc(RectF(cx - diameter * 0.36f, cy - diameter * 0.36f, cx + diameter * 0.36f, cy + diameter * 0.36f), 205f, 130f)
                }
                native.drawTextOnPath("AHMED FOULY PHARMACY", topPath, 0f, 0f, textPaint)

                val bottomPaint = Paint(textPaint).apply { color = crimson; textSize = diameter * 0.095f }
                val bottomPath = Path().apply {
                    addArc(RectF(cx - diameter * 0.36f, cy - diameter * 0.36f, cx + diameter * 0.36f, cy + diameter * 0.36f), 48f, 84f)
                }
                native.drawTextOnPath("Dictator_EG", bottomPath, 0f, 0f, bottomPaint)

                val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = crimson
                    style = Paint.Style.FILL
                }
                val arm = diameter * 0.105f
                val thick = diameter * 0.065f
                native.drawRoundRect(cx - thick / 2f, cy - arm, cx + thick / 2f, cy + arm, thick / 5f, thick / 5f, crossPaint)
                native.drawRoundRect(cx - arm, cy - thick / 2f, cx + arm, cy + thick / 2f, thick / 5f, thick / 5f, crossPaint)
            }
        }
    }
}


/**
 * Last-resort online package-photo lookup for catalogue entries without a curated/local photo.
 * Only Wikimedia Commons files whose title contains the medicine's leading trade-name token
 * are accepted. Successful URLs are persisted so Coil can keep its normal disk cache/offline copy.
 */
private suspend fun searchCommonsPackageImage(context: Context, rawName: String): String? = withContext(Dispatchers.IO) {
    val query = rawName.trim().replace(Regex("\\s+"), " ").take(100)
    if (query.length < 3) return@withContext null
    try {
        val key = query.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(70)
        val prefs = context.getSharedPreferences("medicine_package_photo_cache", Context.MODE_PRIVATE)
        prefs.getString(key, null)?.takeIf { it.startsWith("https://") }?.let { return@withContext it }
        val url = URL(
            "https://commons.wikimedia.org/w/api.php?action=query&generator=search" +
                "&gsrnamespace=6&gsrlimit=12&gsrsearch=" +
                Uri.encode("$query medicine package") +
                "&prop=imageinfo&iiprop=url&iiurlwidth=640&format=json"
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 7000
            readTimeout = 9000
            setRequestProperty("User-Agent", "DictatorPharmacy/0.3 (medicine package image lookup)")
        }
        val json = connection.inputStream.bufferedReader().use { it.readText() }
        connection.disconnect()
        val pages = JSONObject(json).optJSONObject("query")?.optJSONObject("pages")
            ?: return@withContext null
        val tokens = query.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }
        val candidates = pages.keys().asSequence().mapNotNull { pages.optJSONObject(it) }
            .mapNotNull { page ->
                val title = page.optString("title").lowercase()
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0)
                val thumb = info?.optString("thumburl").orEmpty()
                if (thumb.startsWith("https://") && tokens.any { title.contains(it) }) thumb else null
            }.toList()
        candidates.firstOrNull()?.also { imageUrl ->
            prefs.edit().putString(key, imageUrl).apply()
        }
    } catch (_: Exception) {
        null
    }
}
