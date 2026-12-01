package eg.dictator.pharmacy

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import org.json.JSONObject
import eg.dictator.pharmacy.network.CommunityMedicineImageApi
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Shows verified pharmacy package photos plus globally shared community contributions.
 * Community images are cached locally after first download and carry the Dictator Pharmacy watermark.
 * No bulk catalogue download, Commons search, or generated package illustrations are used.
 */
@Composable
internal fun MedicineImageWithSeal(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    searchName: String? = null,
    refreshKey: Int = 0,
    onResolved: ((Boolean) -> Unit)? = null
) {
    val appContext = LocalContext.current.applicationContext
    var resolvedModel by remember(model, searchName, refreshKey) { mutableStateOf<Any?>(null) }
    var isResolving by remember(model, searchName, refreshKey) { mutableStateOf(true) }
    LaunchedEffect(model, searchName, refreshKey) {
        isResolving = true
        resolvedModel = null
        val resolved = resolveStoredModel(appContext, model)
            ?: if (!searchName.isNullOrBlank()) findTarshoubyPackagePhoto(appContext, searchName) else null
        resolvedModel = resolved
        isResolving = false
        onResolved?.invoke(resolved != null)
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (resolvedModel != null) {
            AsyncImage(
                model = resolvedModel,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        } else if (isResolving) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        }
    }
}

private const val TARSHOUBY_CDN_PREFIX = "https://cdn.supercommerce.io/tarshouby/uploads/"
private const val TARSHOUBY_SEARCH_ENDPOINT =
    "https://api.alabdellatif-tarshouby.com/api/customer/products/search?enable_search_side_filters=1"
private const val ALSAEED_SEARCH_ENDPOINT =
    "https://elsaeedpharmacyeg.com/wp-json/wc/store/v1/products"

private suspend fun resolveStoredModel(context: Context, model: Any?): Any? {
    if (model !is String) return model
    return when {
        model.startsWith(TARSHOUBY_CDN_PREFIX) ->
            MedicineImageStore.obtain(context, MedicineImageStore.urlId(model), model)
        model.startsWith("content://") || model.startsWith("file://") -> model
        else -> null
    }
}

private val tarshoubyLookupGate = Semaphore(6)
private const val COMMUNITY_LOOKUP_TTL_MS = 2L * 60L * 1000L
private val communityLookupCache = ConcurrentHashMap<String, Pair<Long, String?>>()

internal fun invalidateCommunityMedicineImageLookup(rawName: String) {
    communityLookupCache.remove(MedicineImageStore.nameId(rawName))
}

internal suspend fun findTarshoubyPackagePhoto(
    context: Context,
    rawName: String,
    forceRefresh: Boolean = false
): File? {
    val app = context.applicationContext
    val cacheId = MedicineImageStore.nameId(rawName)
    val communityCacheId = "community_$cacheId"
    if (forceRefresh) {
        MedicineImageStore.delete(app, cacheId)
        MedicineImageStore.delete(app, communityCacheId)
    }
    // Community-contributed photos take priority over website lookups and are shared globally.
    if (!forceRefresh) MedicineImageStore.cached(app, communityCacheId)?.let { return it }
    try {
        val nowMs = System.currentTimeMillis()
        val cachedLookup = communityLookupCache[cacheId]
            ?.takeIf { nowMs - it.first < COMMUNITY_LOOKUP_TTL_MS }
        val sharedUrl = if (cachedLookup != null) cachedLookup.second else {
            val found = withContext(Dispatchers.IO) {
                CommunityMedicineImageApi.findImageUrl(rawName)
            }
            communityLookupCache[cacheId] = nowMs to found
            found
        }
        if (!sharedUrl.isNullOrBlank()) {
            MedicineImageStore.obtain(app, communityCacheId, sharedUrl)?.let { return it }
        }
    } catch (_: Exception) {
        // Keep normal pharmacy-site photo lookup available if the community service is offline.
    }
    if (!forceRefresh) MedicineImageStore.cached(app, cacheId)?.let { return it }
    if (!forceRefresh && MedicineImageStore.recentlyMissed(app, cacheId)) return null

    val variants = rawName.split("|")
        .map { it.trim().replace(Regex("\\s+"), " ").take(120) }
        .filter { it.length >= 3 }
        .distinct()
    if (variants.isEmpty()) return null

    return try {
        tarshoubyLookupGate.acquire()
        try {
            for (query in variants) {
                val imageUrls = queryTarshoubyProductImages(query)
                if (imageUrls.isEmpty()) continue
                // Try another image attached to the same exact product if its first CDN file is broken.
                for (imageUrl in imageUrls.take(3)) {
                    val saved = MedicineImageStore.obtain(app, cacheId, imageUrl)
                    if (saved != null) return saved
                }
            }

            // Second source: public WooCommerce product catalogue of Al-Saeed Pharmacies (Egypt).
            // Only accept a closely matching product title and images hosted by the pharmacy itself.
            for (query in variants) {
                val imageUrls = queryAlSaeedProductImages(query)
                for (imageUrl in imageUrls.take(2)) {
                    val saved = MedicineImageStore.obtain(app, cacheId, imageUrl)
                    if (saved != null) return saved
                }
            }

            MedicineImageStore.markMissed(app, cacheId)
            null
        } finally {
            tarshoubyLookupGate.release()
        }
    } catch (_: Exception) {
        // Do not cache network/server failures as a missing product; retry next time online.
        null
    }
}

/** Public WooCommerce Store API fallback for real Egyptian medicine pack photos. */
private suspend fun queryAlSaeedProductImages(query: String): List<String> = withContext(Dispatchers.IO) {
    val encoded = java.net.URLEncoder.encode(query, "UTF-8")
    val connection = (URL("$ALSAEED_SEARCH_ENDPOINT?search=$encoded&per_page=24").openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 3500
        readTimeout = 6000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "DictatorPharmacy/0.4.3 (medicine package lookup)")
    }
    val response = try {
        val status = connection.responseCode
        if (status !in 200..299) return@withContext emptyList()
        connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally {
        connection.disconnect()
    }
    val products = try { org.json.JSONArray(response) } catch (_: Exception) { return@withContext emptyList() }
    val ranked = mutableListOf<Pair<Double, String>>()
    for (i in 0 until products.length()) {
        val product = products.optJSONObject(i) ?: continue
        val name = product.optString("name")
        val score = productNameScore(query, name)
        if (score < 0.60) continue
        val images = product.optJSONArray("images") ?: continue
        for (j in 0 until images.length()) {
            val image = images.optJSONObject(j) ?: continue
            val candidate = image.optString("src").ifBlank { image.optString("thumbnail") }
            val host = try { URL(candidate).host.lowercase() } catch (_: Exception) { "" }
            if (candidate.startsWith("https://") && (host == "elsaeedpharmacyeg.com" || host.endsWith(".elsaeedpharmacyeg.com"))) {
                ranked += score to candidate
            }
        }
    }
    ranked.sortedByDescending { it.first }.map { it.second }.distinct()
}

/** Search the pharmacy's own product API and accept only a strongly matching product name. */
private suspend fun queryTarshoubyProductImages(query: String): List<String> = withContext(Dispatchers.IO) {
    val payload = JSONObject()
        .put("q", query)
        .put("search", query)
        .put("brand_ids", org.json.JSONArray())
        .put("sub_categories", org.json.JSONArray())
        .put("sub_categories_slugs", org.json.JSONArray())
        .put("categories", org.json.JSONArray())
        .put("category_id", "")
        .put("category_slug", "medications")
        .put("price_from", JSONObject.NULL)
        .put("price_to", JSONObject.NULL)
        .put("page", 1)
        .put("page_size", "48")
        .put("sort", "")
        .put("attributes_ids", org.json.JSONArray())
        .put("vendor_ids", org.json.JSONArray())
        .put("options_values_ids", org.json.JSONArray())
        .put("group_id", org.json.JSONArray())
        .put("group_slugs", org.json.JSONArray())
        .put("list_ids", org.json.JSONArray())
        .put("list_slugs", org.json.JSONArray())
        .put("tags_slugs", org.json.JSONArray())
        .put("promotions", false)
        .put("in_stock", "")
        .put("disable_count", 1)
        .put("slug", org.json.JSONArray())
        .put("brand_slugs", org.json.JSONArray())

    val connection = (URL(TARSHOUBY_SEARCH_ENDPOINT).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 4500
        readTimeout = 7000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Origin", "https://alabdellatif-tarshouby.com")
        setRequestProperty("Referer", "https://alabdellatif-tarshouby.com/")
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
    }
    val response = try {
        connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        if (status !in 200..299) throw IOException("Tarshouby product search returned HTTP $status")
        connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally {
        connection.disconnect()
    }

    val products = JSONObject(response).optJSONObject("data")?.optJSONArray("products")
        ?: return@withContext emptyList()
    val ranked = mutableListOf<Pair<Double, String>>()
    for (i in 0 until products.length()) {
        val product = products.optJSONObject(i) ?: continue
        val names = listOf(
            product.optString("name_en"),
            product.optString("name_ar"),
            product.optString("name")
        ).filter { it.isNotBlank() }
        val score = names.maxOfOrNull { productNameScore(query, it) } ?: 0.0
        if (score < 0.60) continue
        productImageUrls(product)
            .filter { it.startsWith(TARSHOUBY_CDN_PREFIX) }
            .forEach { ranked += score to it }
    }
    ranked.sortedByDescending { it.first }.map { it.second }.distinct()
}

private fun productImageUrls(product: JSONObject): List<String> {
    val urls = mutableListOf<String>()
    product.optString("image").takeIf { it.isNotBlank() }?.let(urls::add)
    product.optString("image_url").takeIf { it.isNotBlank() }?.let(urls::add)
    product.optString("thumbnail_url").takeIf { it.isNotBlank() }?.let(urls::add)
    val images = product.optJSONArray("images")
    if (images != null) {
        for (i in 0 until images.length()) {
            val image = images.optJSONObject(i) ?: continue
            image.optString("url").takeIf { it.isNotBlank() }?.let(urls::add)
            image.optString("thumbnail").takeIf { it.isNotBlank() }?.let(urls::add)
        }
    }
    val productImages = product.optJSONArray("product_images")
    if (productImages != null) {
        for (i in 0 until productImages.length()) {
            val image = productImages.optJSONObject(i) ?: continue
            image.optString("url").takeIf { it.isNotBlank() }?.let(urls::add)
            image.optString("image").takeIf { it.isNotBlank() }?.let(urls::add)
        }
    }
    val variants = product.optJSONArray("product_variants")
    if (variants != null) {
        for (i in 0 until variants.length()) {
            val variant = variants.optJSONObject(i) ?: continue
            variant.optString("image").takeIf { it.isNotBlank() }?.let(urls::add)
            val variantImages = variant.optJSONArray("images") ?: continue
            for (j in 0 until variantImages.length()) {
                val image = variantImages.optJSONObject(j) ?: continue
                image.optString("url").takeIf { it.isNotBlank() }?.let(urls::add)
                image.optString("thumbnail").takeIf { it.isNotBlank() }?.let(urls::add)
            }
        }
    }
    return urls.distinct()
}

/** Reject same-brand but wrong-strength/pack products before their image can be displayed. */
private fun productNameScore(query: String, productName: String): Double {
    val queryTokens = medicineTokens(query)
    val productTokens = medicineTokens(productName)
    if (queryTokens.isEmpty() || productTokens.isEmpty()) return 0.0
    // The leading commercial brand must match, but the remaining descriptive words may
    // differ between the Egyptian catalogue and the pharmacy's product title.
    if (queryTokens.first() !in productTokens) return 0.0

    // Keep strength and pack counts strict while accepting attached units (e.g. 500 vs 500mg).
    val numbers = queryTokens.filter { token -> token.any(Char::isDigit) }
    if (numbers.any { number ->
            productTokens.none { token ->
                token == number || (token.startsWith(number) && token.getOrNull(number.length)?.isDigit() != true)
            }
        }) return 0.0

    val matched = queryTokens.count { it in productTokens }
    return matched.toDouble() / queryTokens.size
}

private fun medicineTokens(value: String): List<String> {
    val normalized = value.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
        .replace('ى', 'ي').replace('ة', 'ه')
        .map { ch ->
            when (ch) {
                '٠' -> '0'; '١' -> '1'; '٢' -> '2'; '٣' -> '3'; '٤' -> '4'
                '٥' -> '5'; '٦' -> '6'; '٧' -> '7'; '٨' -> '8'; '٩' -> '9'
                else -> ch
            }
        }.joinToString("")
    val ignored = setOf(
        "mg", "ml", "gm", "g", "mcg", "tablet", "tablets", "tab", "capsule", "capsules",
        "cap", "for", "oral", "powder", "suspension", "film", "coated", "solution",
        "the", "and", "of", "pack", "box"
    )
    return normalized.split(Regex("[^\\p{L}\\p{N}.]+"))
        .filter { it.length >= 2 && it !in ignored }
        .distinct()
}
