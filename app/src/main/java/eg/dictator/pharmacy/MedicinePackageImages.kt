package eg.dictator.pharmacy

import android.content.Context
import eg.dictator.pharmacy.data.MedicineReference

/**
 * Pharmacy website package photos are bundled as offline Android assets at build time.
 * Website matches remain brand/strength/form/pack constrained; other conservative fallbacks
 * stay remote. Never broaden a match to an ingredient-only match: package identity matters.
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

    )

    fun isPharmacySiteImage(image: String?): Boolean =
        image?.startsWith("file:///android_asset/pharmacy_site_images/") == true

    fun forReference(@Suppress("UNUSED_PARAMETER") context: Context, reference: MedicineReference): String? =
        find(listOf(reference.commercialNameEn, reference.commercialNameAr))

    fun forName(@Suppress("UNUSED_PARAMETER") context: Context, name: String): String? =
        find(listOf(name) + name.split('/'))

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
