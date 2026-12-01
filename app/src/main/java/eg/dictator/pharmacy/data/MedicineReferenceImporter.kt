package eg.dictator.pharmacy.data

import android.content.Context
import eg.dictator.pharmacy.MedicineClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Imports the CC BY 4.0 Egyptian medicine reference list into each pharmacy's local
 * Room database once, then classifies every drug into the pharmacy sections.
 * Reference prices are informational only; pharmacy selling prices are entered
 * separately when adding stock.
 */
object MedicineReferenceImporter {
    private const val CATALOGUE_URL = "https://raw.githubusercontent.com/mahmoudfalous/eg-drugs/main/data/eg_drugs.csv"
    private const val PREFS = "medicine_reference_sync"

    /** The bundled asset is downloaded during CI and may be absent in a hand-built APK. */
    private fun openAsset(context: Context): InputStream? =
        try { context.assets.open("egyptian-drugs.csv") } catch (_: Exception) { null }

    private fun openNetwork(): InputStream? = try {
        val connection = URL(CATALOGUE_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 10000
        connection.readTimeout = 30000
        connection.instanceFollowRedirects = true
        connection.connect()
        if (connection.responseCode !in 200..299) { connection.disconnect(); null } else connection.inputStream
    } catch (_: Exception) {
        null
    }

    suspend fun ensureImported(context: Context, dao: MedicineDao): Int = withContext(Dispatchers.IO) {
        val existing = dao.referenceCount()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastSync = prefs.getLong("last_sync", 0L)
        val catalogVersion = prefs.getInt("catalog_version", 0)
        val shouldRefresh = System.currentTimeMillis() - lastSync > 24L * 60L * 60L * 1000L
        // Force the larger barcode-enabled catalogue into databases created by older app versions.
        // When the bundled asset is missing or unreadable, fall back to the network instead of
        // leaving the catalogue empty.
        val sources: List<() -> InputStream?> = when {
            existing == 0 || catalogVersion < 2 -> listOf({ openAsset(context) }, { openNetwork() })
            shouldRefresh -> listOf({ openNetwork() })
            else -> emptyList()
        }
        var inserted = 0
        for (openSource in sources) {
            val stream = openSource() ?: continue
            val result = try { importStream(stream, dao) } catch (_: Exception) { null }
            if (result != null && result.first > 0) {
                dao.pruneMedicineReferences(result.second)
                prefs.edit().putLong("last_sync", System.currentTimeMillis()).putInt("catalog_version", 2).apply()
                inserted = result.first
                break
            }
        }
        val total = if (inserted > 0) dao.referenceCount() else existing
        ensureClassified(context, dao)
        total
    }

    /**
     * Makes sure every catalogue drug has a stored section. Cheap when already done: it only
     * recomputes when the rules changed or some drugs have no stored classification yet.
     */
    suspend fun ensureClassified(context: Context, dao: MedicineDao) = withContext(Dispatchers.IO) {
        val referenceCount = dao.referenceCount()
        if (referenceCount == 0) return@withContext
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val upToDate = prefs.getInt("classifier_version", 0) == MedicineClassifier.VERSION &&
            dao.classificationCount() == referenceCount
        if (upToDate) return@withContext
        var afterId = Int.MIN_VALUE
        while (true) {
            val page = dao.classificationInputs(afterId, 1000)
            if (page.isEmpty()) break
            dao.upsertReferenceClasses(page.map { row ->
                val result = MedicineClassifier.classify(row.drugClass, row.uses)
                MedicineReferenceClass(row.id, result.categoryKeys, result.subcategoryKeys)
            })
            afterId = page.last().id
        }
        dao.pruneReferenceClasses()
        prefs.edit().putInt("classifier_version", MedicineClassifier.VERSION).apply()
    }

    /** Returns (rows inserted, highest record id) or null when the file has no usable header. */
    private suspend fun importStream(input: InputStream, dao: MedicineDao): Pair<Int, Int>? {
        var inserted = 0
        var lastId = 0
        input.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                val header = readRecord(reader)?.let(::parseCsvLine) ?: return null
                val columns = header.mapIndexed { index, name -> name.trim().removePrefix("\uFEFF").lowercase() to index }.toMap()
                // Only the English name is mandatory; every other column is optional so that a
                // slightly different export of the catalogue still imports instead of being dropped.
                if ("name" !in columns) return null
                var rowId = 0
                val batch = ArrayList<MedicineReference>(500)
                while (true) {
                    val record = readRecord(reader) ?: break
                    if (record.isBlank()) continue
                    val cells = parseCsvLine(record)
                    fun value(key: String): String {
                        val index = columns[key] ?: return ""
                        return cells.getOrNull(index).orEmpty().trim()
                    }
                    val en = value("name")
                    if (en.isBlank()) continue
                    rowId++
                    val recordId = value("id").toIntOrNull() ?: rowId
                    lastId = maxOf(lastId, recordId)
                    batch += MedicineReference(
                        id = recordId,
                        commercialNameEn = en,
                        commercialNameAr = value("arabic"),
                        scientificName = value("active"),
                        manufacturer = value("company"),
                        drugClass = value("description"),
                        route = value("units"),
                        priceEgp = value("price").replace(",", "").toDoubleOrNull(),
                        barcode = value("barcode").takeIf { it.isNotBlank() },
                        uses = value("uses")
                    )
                    if (batch.size == 500) {
                        dao.insertMedicineReferences(batch.toList())
                        inserted += batch.size
                        batch.clear()
                    }
                }
                if (batch.isNotEmpty()) {
                    dao.insertMedicineReferences(batch)
                    inserted += batch.size
                }
            }
        }
        return inserted to lastId
    }

    /**
     * Reads one CSV record. A quoted field may contain line breaks, so keep reading while a quote
     * is still open (at most 10 extra lines, so one stray quote cannot swallow the whole file).
     */
    private fun readRecord(reader: BufferedReader): String? {
        val first = reader.readLine() ?: return null
        fun open(text: String) = text.count { it == '"' } % 2 == 1
        if (!open(first)) return first
        reader.mark(1 shl 16)
        var record = first
        var extra = 0
        while (open(record) && extra < 10) {
            val next = reader.readLine() ?: break
            record += "\n" + next
            extra++
        }
        if (open(record)) {
            reader.reset()
            return first
        }
        return record
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = ArrayList<String>()
        val field = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                char == '"' && quoted && index + 1 < line.length && line[index + 1] == '"' -> {
                    field.append('"')
                    index++
                }
                char == '"' -> quoted = !quoted
                char == ',' && !quoted -> {
                    result += field.toString()
                    field.setLength(0)
                }
                else -> field.append(char)
            }
            index++
        }
        result += field.toString()
        return result
    }
}
