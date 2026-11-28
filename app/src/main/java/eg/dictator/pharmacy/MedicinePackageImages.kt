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
        val accepts: (String) -> Boolean = { true },
        val externalUrl: String? = null
    ) {
        val url: String get() = externalUrl ?: "https://commons.wikimedia.org/wiki/Special:FilePath/${file.replace(" ", "%20")}?width=512"
    }

    private val matches = listOf(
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
