package eg.dictator.pharmacy

/**
 * Assigns every catalogue drug to the pharmacy sections (main + sub) once, at import time.
 *
 * Why this exists: the old section filter ran a different SQL LIKE '%text%' on every tap, and
 * substring matching put drugs in wrong sections ("ear" matched "heart", "renal" matched
 * "adrenal"). Here every term is matched as a whole word (the last word of a longer term may
 * carry a suffix, so "analgesic" also matches "analgesics"), the therapeutic class
 * ("description" column) is trusted first, and the free-text "uses" column is only consulted
 * when the class matched nothing.
 *
 * Result keys are stored as "|key|key|" so a section can be matched exactly with LIKE.
 */
internal object MedicineClassifier {
    /** Bump whenever rules or the taxonomy order change, so stored results are recomputed. */
    const val VERSION = 2

    data class Result(val categoryKeys: String, val subcategoryKeys: String)

    // Terms that put a drug in a MAIN section even when no subsection matches.
    // Arabic terms are matched as substrings (Arabic attaches the article "ال" to words).
    private val categoryTerms: Map<String, List<String>> = mapOf(
        "eye" to listOf("eye", "ophthalmic", "ophthalmology", "ear", "otic", "العين", "الاذن"),
        "pain" to listOf("analgesic", "pain", "nsaid", "anti inflammatory", "antipyretic", "الالم", "الصداع", "الحرارة"),
        "allergy" to listOf("allergy", "allergic", "antihistamine", "الحساسية"),
        "cold" to listOf("cold", "cough", "flu", "decongestant", "expectorant", "mucolytic", "antitussive", "البرد", "الكحة", "السعال"),
        "antimicrobial" to listOf("antimicrobial", "antibiotic", "antibacterial", "antifungal", "antiviral", "antiparasitic", "antiprotozoal", "anthelmintic", "antimalarial", "antituberculous", "البكتيريا", "البكتريا"),
        "digestive" to listOf("digestive", "gastro", "gastrointestinal", "antacid", "laxative", "antiemetic", "antidiarrheal", "antispasmodic", "hepatoprotective", "peptic", "الهضم", "المعدة"),
        "cardiovascular" to listOf("cardio", "cardiac", "cardiovascular", "heart", "hypertension", "antihypertensive", "blood pressure", "anticoagulant", "antiplatelet", "lipid", "statin", "lipids", "vasodilator", "angina", "antianginal", "arrhythmia", "antiarrhythmic", "hematinic", "anemia", "القلب", "الضغط"),
        "diabetes" to listOf("diabetes", "diabetic", "antidiabetic", "insulin", "hypoglycemic", "السكري", "الانسولين"),
        "respiratory" to listOf("respiratory", "asthma", "bronchodilator", "copd", "inhaler", "الربو", "التنفس"),
        "dermatology" to listOf("skin", "dermatology", "dermatological", "acne", "psoriasis", "wound", "burn", "الجلد", "الحروق"),
        "women" to listOf("women", "gynecological", "gynaecological", "contraceptive", "vaginal", "menstrual", "pregnancy", "lactation", "uterine", "obstetric", "المراة", "الحمل"),
        "oral" to listOf("dental", "mouth", "gingivitis", "gum", "teeth", "oral care", "oral cavity", "oral hygiene", "oral ulcer", "الفم", "اللثة"),
        "urinary" to listOf("urinary", "renal", "kidney", "bladder", "prostate", "urological", "incontinence", "الكلي", "المسالك"),
        "hormones" to listOf("hormone", "hormones", "endocrine", "thyroid", "corticosteroid", "الهرمون", "الغدة"),
        "immunity" to listOf("immune", "immunity", "immunology", "immunomodulator", "المناعة"),
        "neurological" to listOf("neurological", "neurology", "neuro", "nervous system", "central nervous system", "cns", "brain", "cerebral", "nootropic", "cognitive", "memory", "dementia", "stroke", "cerebrovascular", "epilepsy", "parkinson", "alzheimer", "antidepressant", "antipsychotic", "anxiolytic", "الاعصاب", "الصرع", "المخ", "الدماغ"),
        "bone" to listOf("bone", "joint", "osteoporosis", "osteoarthritis", "arthritis", "rheumatic", "musculoskeletal", "العظام", "المفاصل"),
        "hemorrhoids" to listOf("hemorrhoid", "haemorrhoid", "hemorrhoids", "piles", "varicose", "البواسير", "الدوالي"),
        "sexual" to listOf("sexual", "erectile", "impotence", "ejaculation", "aphrodisiac", "الانتصاب", "القذف"),
        "smoking" to listOf("smoking", "cessation", "nicotine", "التدخين"),
        "sera" to listOf("serum", "sera", "vaccine", "immunoglobulin", "antivenom", "antitoxin", "الامصال"),
        "oncology" to listOf("oncology", "antineoplastic", "cytotoxic", "chemotherapy", "cancer", "tumor", "tumour", "الاورام", "السرطان"),
        "specialized" to listOf("fertility", "infertility", "rheumatoid", "specialty", "monoclonal", "gonadotrophin", "الخصوبة", "الروماتويدي"),
        "vitamins" to listOf("vitamin", "multivitamin", "supplement", "nutritional", "dietary", "فيتامين", "المكملات")
    )

    private class Sub(val key: String, val needles: List<String>)
    private class Cat(val key: String, val extras: List<String>, val subs: List<Sub>)

    private class Hits(val categories: Set<String>, val subcategories: Set<String>) {
        val isEmpty: Boolean get() = categories.isEmpty()
    }

    /** Lower-case, fold Arabic letter variants, drop diacritics, turn every non-letter into a space. */
    private fun normalize(value: String): String {
        val out = StringBuilder(value.length + 2)
        out.append(' ')
        for (raw in value.lowercase()) {
            val ch = when (raw) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى' -> 'ي'
                else -> raw
            }
            if (ch in '\u064B'..'\u065F' || ch == '\u0670' || ch == '\u0640') continue
            if (ch.isLetterOrDigit()) out.append(ch)
            else if (out[out.length - 1] != ' ') out.append(' ')
        }
        if (out[out.length - 1] != ' ') out.append(' ')
        return out.toString()
    }

    /**
     * Builds the texts searched for in a normalised string.
     *  - Arabic: plain substring.
     *  - Latin, last word of 6+ letters: starts at a word boundary and may carry a suffix
     *    ("analgesic" -> "analgesics").
     *  - Latin, shorter last word: whole words only, plus a plural "s" ("ear" -> "ears"), so that
     *    "ear" never matches "heart" and "renal" never matches "adrenal".
     */
    private fun needles(term: String): List<String> {
        val n = normalize(term).trim()
        if (n.isEmpty()) return emptyList()
        if (n.any { it in '\u0600'..'\u06FF' }) return listOf(n)
        val last = n.substringAfterLast(' ')
        return if (last.length >= 6) listOf(" $n") else listOf(" $n ", " ${n}s ")
    }

    private val categories: List<Cat> by lazy {
        websiteMedicineCategories.map { category ->
            Cat(
                key = category.key,
                extras = categoryTerms[category.key].orEmpty().flatMap { needles(it) },
                subs = category.subcategories.mapIndexed { index, label ->
                    Sub(
                        key = websiteSubcategoryKey(category.key, index),
                        needles = websiteMedicineSubcategorySearchTerms(label).flatMap { needles(it) }
                    )
                }
            )
        }
    }

    private fun scan(haystack: String): Hits {
        val cats = LinkedHashSet<String>()
        val subs = LinkedHashSet<String>()
        for (cat in categories) {
            if (cat.key == OTHER_CATEGORY_KEY) continue
            var hit = cat.extras.any { haystack.contains(it) }
            for (sub in cat.subs) {
                if (sub.needles.any { haystack.contains(it) }) {
                    subs += sub.key
                    hit = true
                }
            }
            if (hit) cats += cat.key
        }
        return Hits(cats, subs)
    }

    private val textCache = HashMap<String, Hits>()

    /** Repeated descriptions and use strings are cached across the catalogue import. */
    private fun scanCached(value: String): Hits = synchronized(textCache) {
        textCache.getOrPut(value) { scan(normalize(value)) }
    }

    /**
     * Use both the official therapeutic class and the stated indications.
     * A broad class such as "antibiotic" must not hide a more specific use such as
     * an eye or urinary infection; a medicine can therefore belong to more than one
     * relevant pharmacy section.
     */
    fun classify(drugClass: String, uses: String): Result {
        val classHits = scanCached(drugClass)
        val useHits = if (uses.isBlank()) Hits(emptySet(), emptySet()) else scanCached(uses)
        val categories = LinkedHashSet<String>().apply {
            addAll(classHits.categories)
            addAll(useHits.categories)
        }
        val subcategories = LinkedHashSet<String>().apply {
            addAll(classHits.subcategories)
            addAll(useHits.subcategories)
        }
        if (categories.isEmpty()) return Result("|$OTHER_CATEGORY_KEY|", "|")
        return Result(
            "|" + categories.joinToString("|") + "|",
            if (subcategories.isEmpty()) "|" else "|" + subcategories.joinToString("|") + "|"
        )
    }
}
