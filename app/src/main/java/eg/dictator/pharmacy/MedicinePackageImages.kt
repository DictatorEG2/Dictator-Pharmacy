package eg.dictator.pharmacy

import android.content.Context
import eg.dictator.pharmacy.data.MedicineReference

/**
 * Exact catalogue-indexed offline package photos plus conservative static remote fallbacks.
 *
 * The local CC BY 4.0 map is keyed by exact catalogue record name; remote fallback matches
 * remain brand/strength constrained. Do not broaden a match to an ingredient-only match:
 * package identity matters. Attribution is kept in docs/MEDICINE_IMAGE_ATTRIBUTION.md.
 */
internal object MedicinePackageImages {
    private data class Match(
        val aliases: Set<String>,
        val file: String,
        val accepts: (String) -> Boolean = { true },
        val externalUrl: String? = null
    ) {
        val url: String get() = externalUrl?.let { source ->
            if (source.startsWith("https://cdn.supercommerce.io/tarshouby/uploads/")) {
                "file:///android_asset/pharmacy_site_images/${source.substringAfterLast('/').substringBefore('?')}"
            } else source
        } ?: "https://commons.wikimedia.org/wiki/Special:FilePath/${file.replace(" ", "%20")}?width=512"
    }

    private val matches = listOf(
        // Exact product-pack photos captured from the approved pharmacy website.
        // Each match is constrained by brand plus pack/strength/form to avoid wrong variants.
        Match(setOf("panadol joint", "بانادول جوينت"), "", { it.contains("24") && (it.contains("er") || it.contains("extended")) }, "https://cdn.supercommerce.io/tarshouby/uploads/91409.JPG"),
        Match(setOf("augmentin", "اوجمنتين", "أوجمنتين"), "", { it.contains("62.5") && it.contains("20") && (it.contains("infant") || it.contains("drops") || it.contains("نقط")) }, "https://cdn.supercommerce.io/tarshouby/uploads/15890-1706201309.jpg"),
        Match(setOf("augmentin", "اوجمنتين", "أوجمنتين"), "", { it.contains("228") && it.contains("70") }, "https://cdn.supercommerce.io/tarshouby/uploads/15842.jpg"),
        Match(setOf("panadol cold", "panadol flu", "بانادول"), "", { it.contains("10") && it.contains("sachet") }, "https://cdn.supercommerce.io/tarshouby/uploads/35049.JPG"),
        Match(setOf("augmentin", "اوجمنتين", "أوجمنتين"), "", { it.contains("600") && it.contains("75") }, "https://cdn.supercommerce.io/tarshouby/uploads/1715-1-1706201698.jpg"),
        Match(setOf("augmentin", "اوجمنتين", "أوجمنتين"), "", { it.contains("312.5") && it.contains("80") }, "https://cdn.supercommerce.io/tarshouby/uploads/104008-1-1706201781.jpg"),
        Match(setOf("augmentin", "اوجمنتين", "أوجمنتين"), "", { it.contains("625") && it.contains("10") }, "https://cdn.supercommerce.io/tarshouby/uploads/104038-1-1706201427.jpg"),
        Match(setOf("controloc", "كونترولوك"), "", { it.contains("20") && it.contains("14") }, "https://cdn.supercommerce.io/tarshouby/uploads/85727-1.jpg"),
        Match(setOf("augmentin", "اوجمنتين", "أوجمنتين"), "", { it.contains("457") && it.contains("70") }, "https://cdn.supercommerce.io/tarshouby/uploads/111998-1731780112.jpg"),
        Match(setOf("augmentin", "اوجمنتين", "أوجمنتين"), "", { (it.contains("1 gm") || it.contains("1g") || it.contains("1000")) && it.contains("14") }, "https://cdn.supercommerce.io/tarshouby/uploads/99877-1-1706201513.jpg"),
        Match(setOf("otrivin baby", "otrivin", "اوتريفين"), "", { it.contains("saline") && it.contains("15") }, "https://cdn.supercommerce.io/tarshouby/uploads/28975-(1).jpg"),
        Match(setOf("panadol cold", "panadol flu", "بانادول"), "", { it.contains("day") && it.contains("24") }, "https://cdn.supercommerce.io/tarshouby/uploads/126458_-1787484503.jpg"),
        Match(setOf("otrivin", "اوتريفين"), "", { it.contains("0.05") && it.contains("15") }, "https://cdn.supercommerce.io/tarshouby/uploads/125844_-1787182218.jpg"),
        Match(setOf("otrivin", "اوتريفين"), "", { it.contains("0.1") && it.contains("15") }, "https://cdn.supercommerce.io/tarshouby/uploads/124661-1787181788.jpg"),
        Match(setOf("panadol advance", "بانادول"), "", { it.contains("500") && it.contains("48") }, "https://cdn.supercommerce.io/tarshouby/uploads/117941--1731939836.jpg"),
        Match(setOf("voltaren", "فولتارين"), "", { it.contains("1%") && it.contains("25") && it.contains("gel") }, "https://cdn.supercommerce.io/tarshouby/uploads/128669-1785470952.png"),
        Match(setOf("voltaren", "فولتارين"), "", { it.contains("1%") && it.contains("100") && it.contains("gel") }, "https://cdn.supercommerce.io/tarshouby/uploads/126398-1784587476.jpg"),
        Match(setOf("voltaren", "فولتارين"), "", { it.contains("50") && it.contains("gel") }, "https://cdn.supercommerce.io/tarshouby/uploads/126396-1785470716.png"),
        Match(setOf("panadol acute", "بانادول"), "", { it.contains("20") && (it.contains("head") || it.contains("cold")) }, "https://cdn.supercommerce.io/tarshouby/uploads/125712-1772885046.jpg"),
        Match(setOf("epirizine", "ابيريزين", "إبيريزين"), "", { it.contains("drop") && it.contains("10") }, "https://cdn.supercommerce.io/tarshouby/uploads/131524--1744211483.jpg"),
        Match(setOf("linex", "لاينكس"), "", { it.contains("10") && it.contains("sachet") }, "https://cdn.supercommerce.io/tarshouby/uploads/42231-1754165377.jpg"),
        Match(setOf("zyrtec", "زيرتك"), "", { it.contains("drop") && it.contains("10") }, "https://cdn.supercommerce.io/tarshouby/uploads/121104-1-1720371911.jpg"),
        Match(setOf("zyrtec", "زيرتك"), "", { it.contains("10mg") || it.contains("10 mg") }, "https://cdn.supercommerce.io/tarshouby/uploads/118125-1-1720372063.jpg"),
        Match(setOf("atarax", "اتاراكس"), "Atarax.JPG", accepts = { name ->
            name.contains("25mg") || name.contains("25 mg") || name.contains("٢٥")
        }),
        Match(setOf("bactroban", "باكتروبان"), "Bactroban.JPG", accepts = { name ->
            (name.contains("20mg") || name.contains("2%") || name.contains("20 mg") || name.contains("٢٪")) &&
                (name.contains("ointment") || name.contains("مرهم") || name.contains("pomada"))
        }),
        Match(setOf("betadine", "بيتادين"), "Betadine.jpg", accepts = { name ->
            (name.contains("30ml") || name.contains("30 ml") || name.contains("٣٠")) &&
                (name.contains("solution") || name.contains("محلول"))
        }),
        Match(setOf("canesten", "كانستين"), "Canesten.jpg", accepts = { name ->
            (name.contains("50g") || name.contains("50 g") || name.contains("٥٠")) &&
                (name.contains("1%") || name.contains("1 %") || name.contains("١٪")) &&
                (name.contains("cream") || name.contains("كريم"))
        }),
        Match(setOf("augmentin", "اوجمنتين", "أوجمنتين"), "Augmentin 1 g tbl.jpg", accepts = { name ->
            (name.contains("875") && name.contains("125")) || name.contains("1g") ||
                name.contains("1 g") || name.contains("1000mg") || name.contains("1000 mg")
        }),
        Match(setOf("betaserc", "بيتاسيرك"), "Betaserc 24 mg tbl.jpg", accepts = { name ->
            name.contains("24mg") || name.contains("24 mg") || name.contains("٢٤")
        }),
        Match(setOf("buspar", "بوسبار"), "Buspar.jpg", accepts = { name ->
            name.contains("10mg") || name.contains("10 mg") || name.contains("١٠")
        }),
        Match(setOf("avodart", "أفودارت", "افودارت"), "Avodart.jpg", accepts = { name ->
            name.contains("0.5mg") || name.contains("0.5 mg") ||
                name.contains("٠٫٥")
        }),
        Match(setOf("ciproxine", "سيبروكسين"), "Ciproxine 500.JPG", accepts = { name ->
            name.contains("500mg") || name.contains("500 mg") || name.contains("٥٠٠")
        }),
        Match(setOf("amlator", "أمليتور", "امليتور"), "Amlator 10-5 mg tbl.jpg", accepts = { name ->
            (name.contains("10") && name.contains("5")) || name.contains("١٠") && name.contains("٥")
        }),
        Match(setOf("duphalac", "دوفالاك"), "Duphalac 200 ml.jpg", accepts = { name ->
            name.contains("200ml") || name.contains("200 ml") || name.contains("٢٠٠")
        }),
        Match(setOf("fucicort", "فيوسيكورت"), "Fucicort 20 g crm.jpg", accepts = { name ->
            (name.contains("20g") || name.contains("20 g") || name.contains("٢٠")) && (name.contains("cream") || name.contains("كريم") || name.contains("crm"))
        }),
        Match(setOf("fromilid", "فروميلد"), "Fromilid 500 mg tbl.jpg", accepts = { name ->
            name.contains("500mg") || name.contains("500 mg") || name.contains("٥٠٠")
        }),
        Match(setOf("ebixa", "إيبيكسا", "ايبيكسا"), "Ebixa 20 mg tbl.jpg", accepts = { name ->
            name.contains("20mg") || name.contains("20 mg") || name.contains("٢٠")
        }),
        // Manufacturer-hosted Egyptian pack photos (SEDICO).
        Match(
            setOf("spiromide", "سبيروميد", "سبيرومايد"),
            "",
            { name ->
                (name.contains("50/20") || name.contains("50 / 20") ||
                    (name.contains("50") && name.contains("20"))) &&
                    (name.contains("10") || name.contains("١٠")) &&
                    (name.contains("tab") || name.contains("قرص") || name.contains("اقراص") || name.contains("أقراص"))
            },
            "https://sedicopharma.com/_next/image?q=75&url=https%3A%2F%2Fcontrol-panel.sedicopharma.com%2Fuploads%2Fproducts%2Fen%2F1700735784.spiromide-english.png&w=640"
        ),
        Match(
            setOf("visceralgine", "فيسرالجين", "فيسيرالجين"),
            "",
            { name ->
                (name.contains("5mg") || name.contains("5 mg") || name.contains("٥")) &&
                    (name.contains("2ml") || name.contains("2 ml") || name.contains("٢")) &&
                    (name.contains("amp") || name.contains("امبول") || name.contains("أمبول"))
            },
            "https://sedicopharma.com/_next/image?q=75&url=https%3A%2F%2Fcontrol-panel.sedicopharma.com%2Fuploads%2Fproducts%2Fen%2F1700745535.viscralgine-amp-En.png&w=640"
        ),
        // Official EIPICO manufacturer pack image for Cetal 1000 mg tablets.
        // This mapping is restricted to the 1000 mg / 15-tablet pack.
        Match(
            setOf("cetal", "سيتال"),
            "",
            { name ->
                (name.contains("1000") || name.contains("١٠٠٠")) &&
                    (name.contains("15") || name.contains("١٥")) &&
                    (name.contains("tab") || name.contains("tablet") ||
                        name.contains("قرص") || name.contains("اقراص") || name.contains("أقراص"))
            },
            "https://www.eipico.com.eg/DataImages/PRDS/Product_SmallImage455.png"
        ),
        Match(
            setOf("toco", "توكو"),
            "",
            { name ->
                (name.contains("1000") || name.contains("١٠٠٠")) &&
                    (name.contains("20") || name.contains("٢٠")) &&
                    (name.contains("cap") || name.contains("كبسول"))
            },
            "https://api.c0umyt3cda-pharmaove1-p1-public.model-t.cc.commerce.ondemand.com/medias/000000000000006278.jpg?context=bWFzdGVyfGltYWdlc3wzNjEzMzB8aW1hZ2UvanBlZ3xhREJpTDJneE15OHhNRGc1TmpRMk1qUTNPVE01TUM4d01EQXdNREF3TURBd01EQXdNRFl5TnpndWFuQm58ZWZmOGRjYTUyMjM2MDk4YWNkNDZiNDc0MzExZjU2MzJiMmNhMDMzOGZjOGZhZTQ5ZmVlYmFkMzg0Y2Y5YmFmMA"
        )
    )

    private data class DatasetImage(val catalogueName: String, val assetFile: String)

    @Volatile
    private var datasetImageCache: List<DatasetImage>? = null

    fun forReference(context: Context, reference: MedicineReference): String? =
        datasetImage(context, reference.commercialNameEn)
            ?: bulkImage(context, reference.id, reference.commercialNameEn)
            ?: find(listOf(reference.commercialNameEn, reference.commercialNameAr))

    fun forName(context: Context, name: String): String? =
        datasetImage(context, name)
            ?: bulkImage(context, null, name)
            ?: find(listOf(name) + name.split('/'))

    // Compatibility overloads retain the previously curated remote-photo resolver.
    fun forReference(reference: MedicineReference): String? =
        find(listOf(reference.commercialNameEn, reference.commercialNameAr))

    fun forName(name: String): String? = find(listOf(name) + name.split('/'))

    fun isDatasetImage(image: String?): Boolean =
        image?.startsWith("file:///android_asset/medicine_images/") == true

    fun isPharmacySiteImage(image: String?): Boolean =
        image?.startsWith("file:///android_asset/pharmacy_site_images/") == true

    fun isBulkImage(image: String?): Boolean =
        image?.startsWith("file:///android_asset/$BULK_DIR/") == true

    /**
     * Photos collected in bulk by tools/bulk_fetch_medicine_images.py (run by the
     * "Collect medicine package photos" workflow). The tab-separated map is keyed by
     * catalogue record id and by normalised English name. Missing/empty map is fine.
     */
    private const val BULK_DIR = "medicine_images_bulk"
    private const val BULK_MAP = "medicine-bulk-image-map.tsv"

    private class BulkIndex(val byId: Map<Int, String>, val byName: Map<String, String>)

    @Volatile
    private var bulkIndex: BulkIndex? = null

    private fun bulkIndex(context: Context): BulkIndex {
        bulkIndex?.let { return it }
        synchronized(this) {
            bulkIndex?.let { return it }
            val byId = HashMap<Int, String>()
            val byName = HashMap<String, String>()
            try {
                context.applicationContext.assets.open(BULK_MAP).bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.drop(1).forEach { line ->
                        val cells = line.split('\t')
                        if (cells.size >= 3 && cells[2].isNotBlank()) {
                            val file = cells[2].trim()
                            cells[0].trim().toIntOrNull()?.let { byId[it] = file }
                            val key = catalogueKey(cells[1])
                            if (key.isNotBlank()) byName.putIfAbsent(key, file)
                        }
                    }
                }
            } catch (_: Exception) {
                // No bulk map bundled in this build.
            }
            return BulkIndex(byId, byName).also { bulkIndex = it }
        }
    }

    private fun bulkImage(context: Context, id: Int?, name: String): String? {
        val index = bulkIndex(context)
        if (index.byId.isEmpty() && index.byName.isEmpty()) return null
        val file = id?.let { index.byId[it] } ?: index.byName[catalogueKey(name)] ?: return null
        return "file:///android_asset/$BULK_DIR/$file"
    }

    private fun datasetImage(context: Context, value: String): String? {
        val key = catalogueKey(value)
        if (key.isBlank()) return null
        val match = datasetImages(context).firstOrNull { catalogueKey(it.catalogueName) == key }
            ?: return null
        return "file:///android_asset/medicine_images/${match.assetFile}"
    }

    private fun datasetImages(context: Context): List<DatasetImage> {
        datasetImageCache?.let { return it }
        synchronized(this) {
            datasetImageCache?.let { return it }
            val loaded = try {
                context.applicationContext.assets.open("medicine-package-image-map.csv")
                    .bufferedReader(Charsets.UTF_8).useLines { lines ->
                        lines.drop(1).mapNotNull { line ->
                            val cells = line.split(',', limit = 3)
                            if (cells.size != 3) null
                            else DatasetImage(cells[1].trim(), imageFileName(cells[0].trim()))
                        }.toList()
                    }
            } catch (_: Exception) {
                emptyList()
            }
            datasetImageCache = loaded
            return loaded
        }
    }

    private fun imageFileName(label: String): String =
        label.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(80) + ".jpg"

    private fun catalogueKey(value: String): String =
        value.lowercase().replace(Regex("[^a-z0-9]+"), " ")
            .trim().replace(Regex("\\s+"), " ")

    private fun find(names: List<String>): String? {
        val candidates = names.map(::normalizeMedicineQuery).filter { it.isNotBlank() }
        if (candidates.isEmpty()) return null
        return matches.firstOrNull { entry ->
            candidates.any { candidate ->
                val alias = entry.aliases.any { normalizeMedicineQuery(it) == candidate ||
                    candidate.startsWith(normalizeMedicineQuery(it) + " ") }
                alias && entry.accepts(candidate)
            }
        }?.url
    }
}
