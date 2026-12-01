package eg.dictator.pharmacy

import android.content.Context
import eg.dictator.pharmacy.data.MedicineDao
import eg.dictator.pharmacy.data.MedicineReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

internal data class ImagePrefetchState(
    val running: Boolean = false,
    val total: Int = 0,
    val processed: Int = 0,
    /** Photos newly saved to the phone in this run. */
    val saved: Int = 0,
    /** Photos that were already available offline (bundled in the app or saved earlier). */
    val alreadyOffline: Int = 0,
    /** Medicines for which no suitable photo exists online; they show the illustrated pack. */
    val noPhoto: Int = 0,
    /** Lookups that failed because of the network; they are retried on the next run. */
    val failed: Int = 0,
    val storedOnDevice: Int = 0,
    val message: String? = null
)

/**
 * Downloads photos for the medicines in advance and saves them permanently on the phone, so they
 * show without internet. The run can be stopped at any time and started again: medicines that are
 * already saved are skipped quickly and medicines with no photo are remembered for 3 days.
 */
internal object MedicineImagePrefetcher {
    private const val BATCH = 3
    private const val MAX_CONSECUTIVE_NETWORK_FAILURES = 12

    private enum class Outcome { SAVED, ALREADY, NO_PHOTO, FAILED }

    suspend fun run(
        context: Context,
        dao: MedicineDao,
        wholeCatalogue: Boolean,
        onState: (ImagePrefetchState) -> Unit
    ) {
        val app = context.applicationContext
        var state = ImagePrefetchState(
            running = true,
            storedOnDevice = withContext(Dispatchers.IO) { MedicineImageStore.storedCount(app) }
        )
        onState(state)
        try {
            val stockNames = dao.stockNames()
            val catalogueTotal = if (wholeCatalogue) dao.referenceCount() else 0
            state = state.copy(total = stockNames.size + catalogueTotal)
            onState(state)
            var consecutiveFailures = 0

            suspend fun handle(items: List<suspend () -> Outcome>): Boolean {
                coroutineContext.ensureActive()
                val outcomes = coroutineScope { items.map { task -> async { task() } }.awaitAll() }
                for (outcome in outcomes) {
                    state = when (outcome) {
                        Outcome.SAVED -> state.copy(saved = state.saved + 1)
                        Outcome.ALREADY -> state.copy(alreadyOffline = state.alreadyOffline + 1)
                        Outcome.NO_PHOTO -> state.copy(noPhoto = state.noPhoto + 1)
                        Outcome.FAILED -> state.copy(failed = state.failed + 1)
                    }
                    consecutiveFailures = if (outcome == Outcome.FAILED) consecutiveFailures + 1 else 0
                }
                state = state.copy(
                    processed = state.processed + outcomes.size,
                    storedOnDevice = MedicineImageStore.storedCount(app)
                )
                onState(state)
                if (outcomes.any { it == Outcome.SAVED || it == Outcome.FAILED }) delay(120)
                return consecutiveFailures < MAX_CONSECUTIVE_NETWORK_FAILURES
            }

            var stopped = false
            for (chunk in stockNames.chunked(BATCH)) {
                if (!handle(chunk.map { name -> suspend { fetchForName(app, name) } })) { stopped = true; break }
            }
            if (wholeCatalogue && !stopped) {
                var afterId = Int.MIN_VALUE
                outer@ while (true) {
                    val page = dao.referencesAfter(afterId, 300)
                    if (page.isEmpty()) break
                    for (chunk in page.chunked(BATCH)) {
                        if (!handle(chunk.map { reference -> suspend { fetchForReference(app, reference) } })) {
                            stopped = true
                            break@outer
                        }
                    }
                    afterId = page.last().id
                }
            }
            MedicineImageStore.flushMisses(app)
            onState(
                state.copy(
                    running = false,
                    message = if (stopped) "توقف التنزيل لأن الاتصال بالإنترنت ضعيف أو مفقود. شغّله مرة أخرى عند توفر الإنترنت." else "اكتمل التنزيل."
                )
            )
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            MedicineImageStore.flushMisses(app)
            throw cancelled
        } catch (_: Exception) {
            MedicineImageStore.flushMisses(app)
            onState(state.copy(running = false, message = "تعذر إكمال التنزيل."))
        }
    }

    private suspend fun fetchForName(context: Context, name: String): Outcome =
        resolve(context, MedicinePackageImages.forName(context, name), name)

    private suspend fun fetchForReference(context: Context, reference: MedicineReference): Outcome {
        val searchName = listOf(reference.commercialNameEn, reference.commercialNameAr)
            .filter { it.isNotBlank() }.joinToString(" | ")
        return resolve(context, MedicinePackageImages.forReference(context, reference), searchName)
    }

    private suspend fun resolve(context: Context, model: String?, searchName: String): Outcome {
        // 1) Photo bundled inside the app: already offline.
        if (model != null && model.startsWith("file:///android_asset/")) return Outcome.ALREADY
        // 2) Curated online address: save the picture itself.
        if (model != null && model.startsWith("https://")) {
            val id = MedicineImageStore.urlId(model)
            if (MedicineImageStore.cached(context, id) != null) return Outcome.ALREADY
            if (MedicineImageStore.obtain(context, id, model) != null) return Outcome.SAVED
        }
        // 3) Search by name.
        if (searchName.isBlank()) return Outcome.NO_PHOTO
        val id = MedicineImageStore.nameId(searchName)
        if (MedicineImageStore.cached(context, id) != null) return Outcome.ALREADY
        if (findPackagePhoto(context, searchName) != null) return Outcome.SAVED
        return if (MedicineImageStore.recentlyMissed(context, id)) Outcome.NO_PHOTO else Outcome.FAILED
    }
}
