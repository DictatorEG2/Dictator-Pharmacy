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
import java.io.File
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
    // True when no real photo could be found: a generated illustration is shown instead of a blank box.
    var showIllustration by remember(model, searchName) { mutableStateOf(false) }
    LaunchedEffect(model, searchName) {
        fallbackAttempted = false
        showIllustration = false
        // 1) Photo bundled in the APK, a photo already saved on the phone, or one saved right now.
        var resolved = resolveStoredModel(appContext, model)
        // 2) Otherwise search by name; a found photo is saved permanently so it works offline later.
        if (resolved == null && !searchName.isNullOrBlank()) {
            resolved = findPackagePhoto(appContext, searchName)
        }
        resolvedModel = resolved
        if (resolved == null) showIllustration = true
    }
    Box(modifier) {
        if (showIllustration && resolvedModel == null) {
            MedicineIllustration(name = searchName ?: contentDescription, modifier = Modifier.fillMaxSize())
            return@Box
        }
        AsyncImage(
            model = resolvedModel,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            onError = {
                if (!fallbackAttempted && !searchName.isNullOrBlank()) {
                    fallbackAttempted = true
                    scope.launch {
                        val retry = findPackagePhoto(appContext, searchName, forceRefresh = true)
                        resolvedModel = retry
                        if (retry == null) showIllustration = true
                    }
                } else {
                    resolvedModel = null
                    showIllustration = true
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


private const val ASSET_PREFIX = "file:///android_asset/"

/**
 * Turns a model into something that displays without internet:
 *  - bundled asset      -> decoded bitmap
 *  - https address      -> the photo saved on the phone (downloaded and saved first if needed)
 *  - anything else (content://, file://, File, Bitmap) -> unchanged
 * Returns null when an https photo is not saved yet and cannot be downloaded now.
 */
private suspend fun resolveStoredModel(context: Context, model: Any?): Any? {
    if (model !is String) return model
    return when {
        model.startsWith(ASSET_PREFIX) -> withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(model.removePrefix(ASSET_PREFIX)).use { stream -> BitmapFactory.decodeStream(stream) }
            }.getOrNull()
        }
        model.startsWith("https://") -> MedicineImageStore.obtain(context, MedicineImageStore.urlId(model), model)
        else -> model
    }
}

/**
 * Online fallback for medicines without a bundled exact package photo.
 * English and Arabic trade names are tried separately. Candidates must match the
 * leading brand token and the strength/name tokens; generic drug illustrations are rejected.
 * The photo that is found is saved on the phone (see [MedicineImageStore]) and the saved file is
 * returned, so the next display needs no internet.
 */
private val lookupGate = Semaphore(3)

internal suspend fun findPackagePhoto(context: Context, rawName: String, forceRefresh: Boolean = false): File? {
    val app = context.applicationContext
    val id = MedicineImageStore.nameId(rawName)
    if (forceRefresh) MedicineImageStore.delete(app, id)
    else MedicineImageStore.cached(app, id)?.let { return it }
    // Do not hit the network again for every scroll when a lookup recently found nothing.
    if (!forceRefresh && MedicineImageStore.recentlyMissed(app, id)) return null
    val url = try {
        lookupGate.withPermit { queryCommonsThumbnail(rawName) }
    } catch (_: Exception) {
        // Network errors are not remembered as misses so the lookup is retried when back online.
        return null
    }
    if (url == null) {
        MedicineImageStore.markMissed(app, id)
        return null
    }
    return MedicineImageStore.obtain(app, id, url)
}

/** Returns the best matching thumbnail address, null when Commons has no suitable photo; throws on network errors. */
private suspend fun queryCommonsThumbnail(rawName: String): String? = withContext(Dispatchers.IO) {
    val variants = rawName.split("|").map { it.trim().replace(Regex("\\s+"), " ").take(100) }
        .filter { it.length >= 3 }.distinct()
    if (variants.isEmpty()) return@withContext null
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
            setRequestProperty("User-Agent", "DictatorPharmacy/0.4.2 (medicine package image lookup)")
        }
        val json = try {
            if (connection.responseCode !in 200..299) null
            else connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        if (json == null) continue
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
                // Raster photos only: SVG/PDF/audio files on Commons are diagrams, not package photos.
                if (thumb.startsWith("https://") && mime.startsWith("image/") && mime != "image/svg+xml" &&
                    title.contains(brandToken) && matched >= requiredMatches) {
                    Triple(thumb, matched, title.length)
                } else null
            }.sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenBy { it.third })
            .firstOrNull()?.first
        if (candidate != null) return@withContext candidate
    }
    null
}
