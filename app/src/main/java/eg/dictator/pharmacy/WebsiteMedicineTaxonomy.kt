package eg.dictator.pharmacy

/**
 * The 23 main groups and 103 subgroups captured from the pharmacy website.
 * Subgroups are navigation labels; the Egyptian reference catalogue does not
 * currently carry the website's per-product subgroup IDs.
 */
internal data class WebsiteMedicineCategory(
    val key: String,
    val label: String,
    val subcategories: List<String>
)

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
    ))
)
