package eg.dictator.pharmacy

import eg.dictator.pharmacy.data.MedicineReference

/**
 * Curated, name-and-strength constrained package photos.
 *
 * Images are hosted as static Wikimedia Commons files (no search API or private image API).
 * Do not broaden a match to an ingredient-only match: package identity matters.
 * The attribution/license register is kept in docs/MEDICINE_IMAGE_ATTRIBUTION.md.
 */
internal object MedicinePackageImages {
    private data class Match(
        val aliases: Set<String>,
        val file: String,
        val accepts: (String) -> Boolean = { true }
    ) {
        val url: String get() = "https://commons.wikimedia.org/wiki/Special:FilePath/${file.replace(" ", "%20")}?width=512"
    }

    private val matches = listOf(
        Match(setOf("atarax", "اتاراكس"), "Atarax.JPG") { name ->
            name.contains("25mg") || name.contains("25 mg") || name.contains("٢٥")
        },
        Match(setOf("bactroban", "باكتروبان"), "Bactroban.JPG") { name ->
            (name.contains("20mg") || name.contains("2%") || name.contains("20 mg") || name.contains("٢٪")) &&
                (name.contains("ointment") || name.contains("مرهم") || name.contains("pomada"))
        },
        Match(setOf("betadine", "بيتادين"), "Betadine.jpg") { name ->
            (name.contains("30ml") || name.contains("30 ml") || name.contains("٣٠")) &&
                (name.contains("solution") || name.contains("محلول"))
        },
        Match(setOf("canesten", "كانستين"), "Canesten.jpg") { name ->
            (name.contains("50g") || name.contains("50 g") || name.contains("٥٠")) &&
                (name.contains("1%") || name.contains("1 %") || name.contains("١٪")) &&
                (name.contains("cream") || name.contains("كريم"))
        },
        Match(setOf("augmentin", "اوجمنتين", "أوجمنتين"), "Augmentin 1 g tbl.jpg") { name ->
            (name.contains("875") && name.contains("125")) || name.contains("1g") ||
                name.contains("1 g") || name.contains("1000mg") || name.contains("1000 mg")
        },
        Match(setOf("betaserc", "بيتاسيرك"), "Betaserc 24 mg tbl.jpg") { name ->
            name.contains("24mg") || name.contains("24 mg") || name.contains("٢٤")
        },
        Match(setOf("buspar", "بوسبار"), "Buspar.jpg") { name ->
            name.contains("10mg") || name.contains("10 mg") || name.contains("١٠")
        },
        Match(setOf("avodart", "أفودارت", "افودارت"), "Avodart.jpg") { name ->
            name.contains("0.5mg") || name.contains("0.5 mg") ||
                name.contains("٠٫٥")
        },
        Match(setOf("ciproxine", "سيبروكسين"), "Ciproxine 500.JPG") { name ->
            name.contains("500mg") || name.contains("500 mg") || name.contains("٥٠٠")
        },
        Match(setOf("amlator", "أمليتور", "امليتور"), "Amlator 10-5 mg tbl.jpg") { name ->
            (name.contains("10") && name.contains("5")) || name.contains("١٠") && name.contains("٥")
        },
        Match(setOf("duphalac", "دوفالاك"), "Duphalac 200 ml.jpg") { name ->
            name.contains("200ml") || name.contains("200 ml") || name.contains("٢٠٠")
        },
        Match(setOf("fucicort", "فيوسيكورت"), "Fucicort 20 g crm.jpg") { name ->
            (name.contains("20g") || name.contains("20 g") || name.contains("٢٠")) && (name.contains("cream") || name.contains("كريم") || name.contains("crm"))
        },
        Match(setOf("fromilid", "فروميلد"), "Fromilid 500 mg tbl.jpg") { name ->
            name.contains("500mg") || name.contains("500 mg") || name.contains("٥٠٠")
        },
        Match(setOf("ebixa", "إيبيكسا", "ايبيكسا"), "Ebixa 20 mg tbl.jpg") { name ->
            name.contains("20mg") || name.contains("20 mg") || name.contains("٢٠")
        }
    )

    fun forReference(reference: MedicineReference): String? =
        find(listOf(reference.commercialNameEn, reference.commercialNameAr))

    fun forName(name: String): String? = find(listOf(name) + name.split('/'))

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
