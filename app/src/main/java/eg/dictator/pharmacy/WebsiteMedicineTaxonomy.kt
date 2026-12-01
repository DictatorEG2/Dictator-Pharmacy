package eg.dictator.pharmacy

/**
 * The main groups and subgroups captured from the pharmacy website (plus vitamins and a
 * catch-all "other" group). Matching is done once at import time by [MedicineClassifier]
 * using whole-word therapeutic-class terms from the Egyptian reference catalogue, whose
 * description field is English.
 */
internal data class WebsiteMedicineCategory(
    val key: String,
    val label: String,
    val subcategories: List<String>
)


/** Specific English therapeutic-class fragments from the Egyptian reference catalogue. */
private val websiteSubcategoryTerms = mapOf(
    "علاج حساسية العين" to listOf("allergic conjunctivitis", "antiallergic eye", "eye allergy"),
    "قطرات تشخيص العين" to listOf("diagnostic eye drops", "ophthalmic diagnostic"),
    "قطرات الجلوكوما وتوسيع حدقة العين" to listOf("antiglaucoma", "mydriatic"),
    "علاج عدوى العين" to listOf("antibiotic.eye infection", "antibiotic eye drops", "antifungal eye drops"),
    "علاج جفاف العين" to listOf("eye lubricant", "artificial tears", "dry eye"),
    "صحة الأذن" to listOf("earwax remover", "ear wax remover", "antifungal ear drops", "ear drops"),
    "قطرات العين المسكنة والمخدرة" to listOf("eye surgery.tissue lubricant", "eye analgesic", "eye anesthetic"),
    "قطرات مضادة للالتهاب" to listOf("analgesic anti-inflammatory.eye surgery", "antibiotic anti-inflamatory eye drops"),
    "مسكن وباسط للعضلات" to listOf("muscle relaxant", "cns.analgesic.skeletal muscle relaxant"),
    "مسكن للصداع النصفي" to listOf("migraine"),
    "المسكنات وخوافض الحرارة" to listOf("analgesic.antipyretic", "antipyretic.analgesic", "analgesic.non opioid", "analgesic"),
    "مضادات الالتهاب والتورم" to listOf("anti-inflammatory", "anti-swelling", "anti-oedematous", "anti-edematous"),
    "لواصق خافضة للحرارة" to listOf("fever patch", "fever patches"),
    "مسكنات موضعية للآلام" to listOf("topical analgesic", "massage.topical analgesic", "massage.analgesic", "soothing analgesic"),
    "أدوية تسبب النعاس" to listOf("antihistamine.sedative", "sedative.first generation"),
    "أدوية لا تسبب النعاس" to listOf("antihistamine.non-sedative", "non-sedative", "non sedative"),
    "مضادات الاحتقان والجيوب الأنفية" to listOf("nasal decongestant", "nasal congestion.adrenergic alpha-agonist"),
    "أدوية البرد والانفلونزا" to listOf("cold products", "cold drugs", "cold & flu drugs", "common cold"),
    "غسول الأنف" to listOf("nasal wash"),
    "أدوية الكحة" to listOf("cough drugs", "cough products", "anti-cough", "cough syrup", "cough suppressant", "cough preparations"),
    "علاج التهاب الحلق" to listOf("sore throat"),
    "مضاد للفطريات" to listOf("anti-fungal", "antifungal"),
    "مضاد للبكتريا" to listOf("antibacterial", "anti-bacterial", "antibiotic"),
    "مضاد للفيروسات" to listOf("anti-viral", "antiviral"),
    "مضاد للطفيليات" to listOf("anti-protozoal", "antiprotozoal"),
    "أدوية تحسين وظائف الكبد والمرارة" to listOf("liver support", "liver supportive", "hepatoprotective", "gall bladder support"),
    "مضادات القيء" to listOf("nausea and vomiting", "anti-nausea", "antiemetic", "anti emetic"),
    "مضادات التقلصات" to listOf("anti-spasmodic", "antispasmodic", "spasmolytic"),
    "مضادات الحموضة وقرحة المعدة" to listOf("antacid", "peptic ulcer", "proton pump inhibitor", "h2 antagonist"),
    "بروبيوتك & إنزيم اللاكتيز" to listOf("probiotics", "lactase enzyme"),
    "مضادات الإسهال" to listOf("anti-diarrhea", "antidiarrheal", "antidiarrhoeal"),
    "الملينات" to listOf("laxative", "purgative", "enema"),
    "مهضم ومضاد للانتفاخ" to listOf("antiflatulent", "anti-flatulent", "digestive enzymes", "digestant"),
    "التهاب القولون التقرحي" to listOf("ulcerative colitis"),
    "محاليل معالجة الجفاف" to listOf("oral rehydration solution", "parenteral rehydration solution"),
    "النوبات القلبية" to listOf("heart failure.cardiotonic", "cardiotonic agents", "heart failure cardio tonic"),
    "عدم انتظام ضربات القلب" to listOf("antiarrhythmia", "antiarrhythmics", "arrhythmia"),
    "ضغط الدم" to listOf("antihypertensive", "hypertension"),
    "مدرات البول" to listOf("diuretic"),
    "الذبحة الصدرية" to listOf("antiangina", "anti-angina"),
    "مضادات تجلط الدم" to listOf("anticoagulant", "antiplatelet", "thrombolytic", "clotting factors"),
    "ارتفاع مستوى الدهون بالدم" to listOf("antihyperlipidemia", "hyperlipidemia", "lipid lowering"),
    "اضطرابات الدورة الدموية" to listOf("circulatory", "cerebral circulatory", "vasodilator"),
    "أمراض الدم الأخرى" to listOf("hematinic", "anti-anemic", "antianemic", "blood disorder"),
    "الانسولين" to listOf("insulin for diabetes", "insulin analogue", "insulin analog"),
    "أدوية السكري" to listOf("anti-diabetic", "antidiabetic", "oral _anti diabetic"),
    "أدوية الربو" to listOf("anti-asthma", "asthma", "bronchodilator"),
    "مخدر موضعي" to listOf("local anaesthetic", "local anesthetic"),
    "علاج حب الشباب" to listOf("acne treatment", "acne"),
    "علاج الندوب" to listOf("scar therapy", "anti scar", "scar gel", "scar cream"),
    "علاج الحروق والجروح" to listOf("burns and wounds", "burns and scars", "wound healing"),
    "عدوى الجلد" to listOf("skin infection", "topical infections"),
    "أدوية تساقط الشعر" to listOf("anti hair loss", "hair loss", "hair fall", "hair regrowth"),
    "ملطف موضعي ومضاد للالتهاب" to listOf("soothing topical", "anti-inflammatory and anti-edema", "anti-oedematous"),
    "مقشر للجلد وعلاج الصدفية" to listOf("keratolytic", "psoriasis"),
    "علاج كثرة الشعر" to listOf("hirsutism"),
    "البهاق" to listOf("vitiligo"),
    "العناية بالمرأة" to listOf("women health care", "women care", "women health"),
    "موانع الحمل" to listOf("contraceptive"),
    "العدوى المهبلية" to listOf("vaginal infections", "vaginal infection", "vaginal disinfectant"),
    "مدرات اللبن" to listOf("lactation"),
    "مثبطات البرولاكتين" to listOf("prolactin inhibitor", "prolactin"),
    "قرح الفم" to listOf("mouth ulcer", "oral ulcer"),
    "مسكن لآلام الفم واللثة" to listOf("mouth pain", "oral analgesic", "gum pain"),
    "عدوى الفم" to listOf("anti fungal anti bacterial gel for mouth", "mouth infection", "oral infection"),
    "غسول وغرغرة للفم" to listOf("mouth wash", "mouthwash", "gargles", "gargle"),
    "حصوات الكلى" to listOf("renal stones", "kidney stones"),
    "التبول اللاإرادي" to listOf("urinary incontinence", "urine incontinence", "urge incontinence"),
    "أمراض البروستاتا" to listOf("prostate care", "prostate support", "prostate aid", "prostate disorder"),
    "نشاط المثانة الزائد" to listOf("overactive bladder", "urinary bladder antispasmodic", "m3 antimuscarinic"),
    "مشاكل الكلى والمسالك البولية" to listOf("urinary tract infection", "renal support", "urinary tract health"),
    "هرمون النمو" to listOf("human growth hormone", "growth hormone"),
    "هرمونات مركبة" to listOf("combined hormones", "combined hormone", "female hormones"),
    "اضطرابات الغدة الدرقية" to listOf("thyroid hormone", "thyroid disorders"),
    "هرمونات غير مركبة" to listOf("single hormone", "female hormones", "cortisone hormone"),
    "هرمون الكورتيزون" to listOf("corticosteroid", "cortisone", "glucocorticoid"),
    "محفزات المناعة" to listOf("immunostimulant", "immune stimulant"),
    "مثبطات المناعة" to listOf("immunosuppressant"),
    "منبهات الجهاز العصبي" to listOf("cns.stimulant", "brain stimulant"),
    "الصرع" to listOf("antiepileptic", "anti-epileptic", "epilepsy"),
    "ألزهايمر والخرف" to listOf("alzheimer"),
    "فرط الحركة" to listOf("hyperactivity", "adhd", "attention deficit"),
    "الشلل الرعاش" to listOf("parkinson"),
    "التصلب المتعدد" to listOf("multiple sclerosis"),
    "الوهن العضلي" to listOf("myasthenia gravis"),
    "مضادات الاكتئاب والفصام" to listOf("antidepressant", "anti-depressant", "antipsychotic", "psychosis"),
    "مضادات القلق واضطراب النوم" to listOf("anxiolytic", "anxiety", "sleep disorder", "hypnotic"),
    "التهاب المفاصل" to listOf("osteoarthritis", "antiarthritis", "orthoarthritis"),
    "هشاشة العظام" to listOf("osteoporosis"),
    "الأدوية الموضعية للبواسير والدوالي" to listOf("anti hemorrhoids", "piles", "hemorrhoid", "varicose veins"),
    "أدوية علاج البواسير والدوالي" to listOf("anti hemorrhoids", "piles", "hemorrhoid", "varicose veins"),
    "الضعف الجنسي وأدوية الانتصاب" to listOf("erectile dysfunction", "phosphodiesterase 5", "impotence"),
    "علاج القذف المبكر" to listOf("premature ejaculation"),
    "المنشطات الجنسية" to listOf("sexual tonic", "sexual enhancer", "aphrodisiac"),
    "الإقلاع عن التدخين" to listOf("smoking cessation", "nicotinic agonist", "nicotine replacement"),
    "الأمصال" to listOf("vaccine", "immunoglobulin", "serum"),
    "مضاد للأورام" to listOf("antineoplastic", "anti-neoplastic", "chemotherapy", "cytotoxic"),
    "العلاج الهرموني" to listOf("hormonal therapy", "antiestrogen", "anti estrogen", "aromatase inhibitor", "antiandrogen", "anti androgen", "gnrh"),
    "سرطان البروستاتا" to listOf("prostate tumors", "prostate cancer"),
    "أدوية الخصوبة" to listOf("fertility", "infertility", "ovulation inducer", "gonadotrophin"),
    "أدوية الاضطرابات المناعية" to listOf("monoclonal antibody", "monoclonal antibodies"),
    "التهاب المفصل الروماتويدي" to listOf("rheumatoid arthritis", "anti-rheumatic", "dmard"),
    "الأدوية المتخصصة" to listOf("specialty medications", "specialty drug"),
    "فيتامينات" to listOf("vitamin", "multivitamin", "فيتامين"),
    "معادن وأملاح" to listOf("mineral", "calcium", "iron supplement", "zinc", "magnesium", "potassium", "كالسيوم", "حديد", "زنك", "مغنيسيوم"),
    "مكملات غذائية" to listOf("supplement", "nutritional", "dietary", "food supplement", "مكمل غذائي", "مكملات غذائية")
)

internal fun websiteMedicineSubcategorySearchTerms(label: String): List<String> =
    websiteSubcategoryTerms[label].orEmpty()

internal val websiteMedicineCategories = listOf(
    WebsiteMedicineCategory("eye", "صحة العين والأذن", listOf(
        "علاج حساسية العين", "قطرات تشخيص العين", "قطرات الجلوكوما وتوسيع حدقة العين",
        "علاج عدوى العين", "علاج جفاف العين", "صحة الأذن", "قطرات العين المسكنة والمخدرة",
        "قطرات مضادة للالتهاب"
    )),
    WebsiteMedicineCategory("pain", "المسكنات وخوافض للحرارة ومضاد للالتهاب", listOf(
        "مسكن وباسط للعضلات", "مسكن للصداع النصفي", "المسكنات وخوافض الحرارة",
        "مضادات الالتهاب والتورم", "لواصق خافضة للحرارة", "مسكنات موضعية للآلام"
    )),
    WebsiteMedicineCategory("allergy", "علاج الحساسية", listOf(
        "أدوية تسبب النعاس", "أدوية لا تسبب النعاس"
    )),
    WebsiteMedicineCategory("cold", "أدوية البرد والكحة", listOf(
        "مضادات الاحتقان والجيوب الأنفية", "أدوية البرد والانفلونزا", "غسول الأنف",
        "أدوية الكحة", "علاج التهاب الحلق"
    )),
    WebsiteMedicineCategory("antimicrobial", "مضاد للميكروبات", listOf(
        "مضاد للفطريات", "مضاد للبكتريا", "مضاد للفيروسات", "مضاد للطفيليات"
    )),
    WebsiteMedicineCategory("digestive", "أدوية الجهاز الهضمي", listOf(
        "أدوية تحسين وظائف الكبد والمرارة", "مضادات القيء", "مضادات التقلصات",
        "مضادات الحموضة وقرحة المعدة", "بروبيوتك & إنزيم اللاكتيز", "مضادات الإسهال",
        "الملينات", "مهضم ومضاد للانتفاخ", "التهاب القولون التقرحي", "محاليل معالجة الجفاف"
    )),
    WebsiteMedicineCategory("cardiovascular", "أمراض الدم والقلب", listOf(
        "النوبات القلبية", "عدم انتظام ضربات القلب", "ضغط الدم", "مدرات البول",
        "الذبحة الصدرية", "مضادات تجلط الدم", "ارتفاع مستوى الدهون بالدم",
        "اضطرابات الدورة الدموية", "أمراض الدم الأخرى"
    )),
    WebsiteMedicineCategory("diabetes", "أدوية السكري", listOf(
        "الانسولين", "أدوية السكري"
    )),
    WebsiteMedicineCategory("respiratory", "أدوية الربو", listOf(
        "أدوية الربو"
    )),
    WebsiteMedicineCategory("dermatology", "العناية بصحة الجلد", listOf(
        "مخدر موضعي", "علاج حب الشباب", "علاج الندوب", "علاج الحروق والجروح",
        "عدوى الجلد", "أدوية تساقط الشعر", "ملطف موضعي ومضاد للالتهاب",
        "مقشر للجلد وعلاج الصدفية", "علاج كثرة الشعر", "البهاق"
    )),
    WebsiteMedicineCategory("women", "العناية بصحة المرأة", listOf(
        "العناية بالمرأة", "موانع الحمل", "العدوى المهبلية", "مدرات اللبن",
        "مثبطات البرولاكتين"
    )),
    WebsiteMedicineCategory("oral", "العناية بصحة الفم", listOf(
        "قرح الفم", "مسكن لآلام الفم واللثة", "عدوى الفم", "غسول وغرغرة للفم"
    )),
    WebsiteMedicineCategory("urinary", "العناية بصحة المسالك البولية", listOf(
        "حصوات الكلى", "التبول اللاإرادي", "أمراض البروستاتا", "نشاط المثانة الزائد",
        "مشاكل الكلى والمسالك البولية"
    )),
    WebsiteMedicineCategory("hormones", "أدوية الهرمونات", listOf(
        "هرمون النمو", "هرمونات مركبة", "اضطرابات الغدة الدرقية",
        "هرمونات غير مركبة", "هرمون الكورتيزون"
    )),
    WebsiteMedicineCategory("immunity", "أمراض المناعة", listOf(
        "محفزات المناعة", "مثبطات المناعة"
    )),
    WebsiteMedicineCategory("neurological", "أمراض الجهاز العصبي", listOf(
        "منبهات الجهاز العصبي", "الصرع", "ألزهايمر والخرف", "فرط الحركة",
        "الشلل الرعاش", "التصلب المتعدد", "الوهن العضلي",
        "مضادات الاكتئاب والفصام", "مضادات القلق واضطراب النوم"
    )),
    WebsiteMedicineCategory("bone", "صحة العظام", listOf(
        "التهاب المفاصل", "هشاشة العظام"
    )),
    WebsiteMedicineCategory("hemorrhoids", "أدوية البواسير والدوالي", listOf(
        "الأدوية الموضعية للبواسير والدوالي", "أدوية علاج البواسير والدوالي"
    )),
    WebsiteMedicineCategory("sexual", "الصحة الجنسية", listOf(
        "الضعف الجنسي وأدوية الانتصاب", "علاج القذف المبكر", "المنشطات الجنسية"
    )),
    WebsiteMedicineCategory("smoking", "الإقلاع عن التدخين", listOf(
        "الإقلاع عن التدخين"
    )),
    WebsiteMedicineCategory("sera", "الأمصال", listOf(
        "الأمصال"
    )),
    WebsiteMedicineCategory("oncology", "أدوية الأورام", listOf(
        "مضاد للأورام", "العلاج الهرموني", "سرطان البروستاتا"
    )),
    WebsiteMedicineCategory("specialized", "الأدوية المتخصصة", listOf(
        "أدوية الخصوبة", "أدوية الاضطرابات المناعية", "التهاب المفصل الروماتويدي",
        "الأدوية المتخصصة"
    )),
    // Not on the pharmacy website, but the Egyptian catalogue has thousands of vitamins and
    // supplements that would otherwise be unreachable from the category browser.
    WebsiteMedicineCategory("vitamins", "الفيتامينات والمكملات", listOf(
        "فيتامينات", "معادن وأملاح", "مكملات غذائية"
    )),
    // Catch-all so that no catalogue drug is hidden: shows drugs whose class matched no section.
    WebsiteMedicineCategory(OTHER_CATEGORY_KEY, "أدوية أخرى", emptyList())
)

internal const val OTHER_CATEGORY_KEY = "other"

/** Stable key of a subcategory: "<categoryKey>:<position in the category's list>". */
internal fun websiteSubcategoryKey(categoryKey: String, index: Int): String = "$categoryKey:$index"
