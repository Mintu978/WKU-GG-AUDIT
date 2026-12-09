package com.example.data.model

/**
 * Immutable models representing the complete official Gibi Gubae Service Guideline
 * ("የሀገር ውስጥ ቅድመ ምረቃ ግቢ ጉባኤያት የአገልግሎት መመሪያ፣ የተከለሰ መዋቅር እና ዝርዝር የአሠራር አቅጣጫዎች",
 * መዋቅር ፩, ክፍል ፬–፲፫, ገጽ 25–110) for all 10 departments and every sub-class, branch,
 * office leadership role, and specialized committee/family hierarchy.
 */
data class OfficeRoleDuties(
    val roleCode: String,
    val amharicRole: String,
    val englishRole: String,
    val duties: List<String>
)

data class SectorBranchDetail(
    val code: String,
    val amharicName: String,
    val englishName: String,
    val duties: List<String>
)

data class SpecialHierarchyRole(
    val code: String,
    val amharicTitle: String,
    val englishTitle: String,
    val duties: List<String>
)

data class SpecialHierarchyGroup(
    val amharicTitle: String,
    val englishTitle: String,
    val overviewRules: List<String>,
    val roles: List<SpecialHierarchyRole>,
    val ethicalStandardsOrNotesTitle: String? = null,
    val ethicalStandardsOrNotes: List<String> = emptyList()
)

data class SubClassDetail(
    val code: String,
    val amharicName: String,
    val englishName: String,
    val generalDuties: List<String>,
    val branches: List<SectorBranchDetail> = emptyList(),
    val specialHierarchy: SpecialHierarchyGroup? = null,
    val officeRoles: List<OfficeRoleDuties> = StandardOfficeRoles.subClassOfficeRoles
)

data class DepartmentCharterDetail(
    val departmentId: String,
    val pdfSectionNumber: String,
    val pdfPageRange: String,
    val officialAmharicName: String,
    val officialEnglishName: String,
    val accountabilityAmharic: String,
    val accountabilityEnglish: String,
    val generalDuties: List<String>,
    val officeRoles: List<OfficeRoleDuties> = StandardOfficeRoles.departmentOfficeRoles,
    val subClasses: List<SubClassDetail>
) {
    val totalBranchesCount: Int
        get() = subClasses.sumOf { it.branches.size }

    val totalSpecialRolesCount: Int
        get() = subClasses.sumOf { it.specialHierarchy?.roles?.size ?: 0 }
}

/**
 * Standard leadership office duties defined uniformly across every Department Office
 * (የክፍል ጽ/ቤት) and every Sub-Class Office (የንዑስ ክፍል ጽ/ቤት) in the official guideline PDF.
 */
object StandardOfficeRoles {
    val departmentOfficeRoles: List<OfficeRoleDuties> = listOf(
        OfficeRoleDuties(
            roleCode = "፩",
            amharicRole = "የክፍሉ ሰብሳቢ",
            englishRole = "Department Chairperson",
            duties = listOf(
                "የክፍሉን አጠቃላይ የአገልግሎት እንቅስቃሴ በበላይነት ይመራል፤ ያስተባብራል።",
                "የክፍሉን መደበኛና አስቸኳይ ስብሰባዎች ይጠራል፤ በሰብሳቢነት ይመራል።",
                "በግቢ ጉባኤው ሥራ አስፈጻሚ ኮሚቴ ውስጥ ክፍሉን ወክሎ ይሳተፋል፤ ውሳኔዎችንም ያስፈጽማል።",
                "ከንዑሳን ክፍላት ኃላፊዎች ጋር በመሆን የክፍሉን ዓመታዊ ዕቅድና በጀት አዘጋጅቶ ለሥራ አስፈጻሚ ያቀርባል።",
                "በክፍሉ ሥር የሚገኙ ንዑሳን ክፍላት በዕቅዳቸው መሠረት መሥራታቸውን ይከታተላል፤ ይደግፋል።",
                "ከሌሎች የግቢ ጉባኤ ክፍላትና ከሚመለከተው የማዕከል ክፍል ጋር የሥራ ግንኙነት ያደርጋል።",
                "የክፍሉን ወርሐዊ፣ የመንፈቅ ዓመትና ዓመታዊ የአፈጻጸም ሪፖርት አረጋግጦ ለሥራ አስፈጻሚና ለዕቅድ ክፍል ያቀርባል።",
                "በክፍሉ ስም የሚወጡ ደብዳቤዎችንና ሰነዶችን ከጸሐፊው ጋር በመሆን ያረጋግጣል፤ ይፈርማል።",
                "በግቢ ጉባኤው ሥራ አስፈጻሚና በጠቅላላ ጉባኤ የሚሰጡ ተጨማሪ ኃላፊነቶችን ይፈጽማል።"
            )
        ),
        OfficeRoleDuties(
            roleCode = "፪",
            amharicRole = "የክፍሉ ምክትል ሰብሳቢ",
            englishRole = "Department Vice Chairperson",
            duties = listOf(
                "የክፍሉ ሰብሳቢ በማይኖርበት ጊዜ ሰብሳቢውን ተክቶ የክፍሉን ሥራዎች ይመራል።",
                "የንዑሳን ክፍላትን ዕለታዊና ሳምንታዊ አፈጻጸም በቅርበት ይከታተላል፤ ድጋፍ ይሰጣል።",
                "የክፍሉን አባላት ተሳትፎና የሥራ ክፍፍል በማስተባበር ለሰብሳቢው ሪፖርት ያቀርባል።",
                "በሰብሳቢውና በክፍሉ ጽ/ቤት የሚሰጡትን ሌሎች ተዛማጅ ተግባራት ያከናውናል።"
            )
        ),
        OfficeRoleDuties(
            roleCode = "፫",
            amharicRole = "የክፍሉ ፀሐፊ",
            englishRole = "Department Secretary",
            duties = listOf(
                "የክፍሉን መደበኛና አስቸኳይ ስብሰባዎች ቃለ ጉባኤ በአግባቡ ይይዛል፤ በማረጋገጫ ያጸድቃል።",
                "የክፍሉን ገቢና ወጪ ደብዳቤዎች፣ ዕቅዶች፣ ሪፖርቶችና መዛግብት በሥርዓት ይመዘግባል፤ ይጠብቃል።",
                "ከሰብሳቢው ጋር በመመካከር የስብሰባ አጀንዳዎችን ያዘጋጃል፤ ለአባላት ጥሪ ያስተላልፋል።",
                "ከንዑሳን ክፍላት የሚመጡ ሪፖርቶችን ሰብስቦ የክፍሉን የተጠቃለለ ሪፖርት ያዘጋጃል።",
                "የክፍሉን አባላት ስም ዝርዝር፣ የስብሰባ ተሳትፎ (አቴንዳንስ) እና የአገልግሎት ምደባ መዝገብ ይይዛል።",
                "የክፍሉን ንብረቶችና የጽሕፈት መሣሪያዎች ዝርዝር ይይዛል፤ በዓመቱ መጨረሻ በርክክብ ያስተላልፋል።",
                "የክፍሉ ውሳኔዎች ለሚመለከታቸው ንዑሳን ክፍላት መድረሳቸውንና መፈጸማቸውን ይከታተላል።",
                "በክፍሉ ሰብሳቢና ጽ/ቤት የሚሰጡ ሌሎች የጽሕፈትና የመረጃ አያያዝ ተግባራትን ያከናውናል።"
            )
        )
    )

    val subClassOfficeRoles: List<OfficeRoleDuties> = listOf(
        OfficeRoleDuties(
            roleCode = "፩",
            amharicRole = "የንዑስ ክፍሉ ሰብሳቢ",
            englishRole = "Sub-Class Chairperson",
            duties = listOf(
                "የንዑስ ክፍሉን አጠቃላይ ሥራዎችና በሥሩ የሚገኙ ዘርፎችን በበላይነት ይመራል፤ ያስተባብራል።",
                "የንዑስ ክፍሉን መደበኛና አስቸኳይ ስብሰባዎች ይጠራል፤ ይመራል።",
                "የንዑስ ክፍሉን ዓመታዊና ወርሐዊ ዕቅድ አዘጋጅቶ ለዋናው ክፍል ጽ/ቤት ያቀርባል።",
                "በዋናው ክፍል ጽ/ቤት ስብሰባዎች ላይ ንዑስ ክፍሉን ወክሎ ይሳተፋል።",
                "የዘርፍ ተጠሪዎችንና የንዑስ ክፍሉን አባላት አፈጻጸም ይከታተላል፤ ወቅታዊ ሪፖርት ለክፍሉ ያቀርባል።",
                "ከዋናው ክፍል ጽ/ቤት የሚሰጡትን ሌሎች ተግባራት ያከናውናል።"
            )
        ),
        OfficeRoleDuties(
            roleCode = "፪",
            amharicRole = "የንዑስ ክፍሉ ምክትል ሰብሳቢ",
            englishRole = "Sub-Class Vice Chairperson",
            duties = listOf(
                "የንዑስ ክፍሉ ሰብሳቢ በማይኖርበት ጊዜ ሰብሳቢውን ተክቶ ይሠራል።",
                "በንዑስ ክፍሉ ሥር የሚገኙ ዘርፎችንና አባላትን ዕለታዊ ተግባር ይከታተላል፤ ያስተባብራል።",
                "ለንዑስ ክፍሉ ተግባራት የሚያስፈልጉ ግብዓቶችና ቅድመ ዝግጅቶች መሟላታቸውን ያረጋግጣል።",
                "በሰብሳቢውና በንዑስ ክፍሉ የሚሰጡ ተጨማሪ ኃላፊነቶችን ይፈጽማል።"
            )
        ),
        OfficeRoleDuties(
            roleCode = "፫",
            amharicRole = "የንዑስ ክፍሉ ፀሐፊ",
            englishRole = "Sub-Class Secretary",
            duties = listOf(
                "የንዑስ ክፍሉን ስብሰባዎች ቃለ ጉባኤና የአባላት ተሳትፎ (አቴንዳንስ) በአግባቡ ይይዛል።",
                "ከዘርፎች የሚቀርቡ መረጃዎችንና ሪፖርቶችን አጠናቅሮ ለንዑስ ክፍሉ ጽ/ቤት ያቀርባል።",
                "የንዑስ ክፍሉን ሰነዶች፣ ዕቅዶች፣ ደብዳቤዎችና መዛግብት በሥርዓት ይጠብቃል።",
                "ከሰብሳቢው ጋር በመመካከር የስብሰባ አጀንዳና ጥሪ ለአባላት ያስተላልፋል።",
                "በንዑስ ክፍሉ ጽ/ቤት የሚሰጡ ሌሎች የመረጃና ጽሕፈት ሥራዎችን ያከናውናል።"
            )
        )
    )
}

/**
 * Unified lookup catalog across all 10 official PDF departments (Sections ፬ through ፲፫).
 */
object DepartmentSubClassCatalog {

    val secretariatOfficeCharter: DepartmentCharterDetail by lazy {
        DepartmentCharterDetail(
            departmentId = ExecutiveOfficeIds.SECRETARIAT_ID,
            pdfSectionNumber = "ጽ/ቤት",
            pdfPageRange = "የበላይ አስተዳደር",
            officialAmharicName = "ጽሕፈት ቤት (የክፍላት የበላይ አስተዳዳሪ)",
            officialEnglishName = "Gibi Gubae Secretariat — Superior Administrative Office (Not a Department)",
            accountabilityAmharic = "ተጠሪነቱ ለጠቅላላ ጉባኤ እና ለማኅበረ ቅዱሳን ወልቂጤ ማዕከል ሆኖ የ10ሩን ክፍላት አጠቃላይ አገልግሎት በበላይነት ያስተዳድራል።",
            accountabilityEnglish = "Accountable to the General Assembly and MK Wolkite Center; exercises superior executive administration over the 10 departments.",
            generalDuties = listOf(
                "ጽሕፈት ቤቱ እራሱን የቻለ ክፍል ሳይሆን የ10ሩን የግቢ ጉባኤ ክፍላት አገልግሎት በበላይነት የሚመራና የሚያስተባብር የአስተዳደር አካል ነው።",
                "በውስጡ 3 ቋሚ አባላት (ሰብሳቢ፣ ምክትል ሰብሳቢ እና ጸሐፊ) ያሉት ሲሆን የግቢ ጉባኤውን ዓመታዊ ዕቅድ፣ ወርሐዊ የድርጊት መርሐ ግብርና የጽሕፈት ቤቱን በጀት ያስተዳድራል።",
                "የ10ሩን ክፍላት ዓመታዊና ወርሐዊ ዕቅዶች በማቀናጀት ለጠቅላላ ጉባኤና ለማዕከል ያቀርባል፤ የውሳኔዎችንም አፈጻጸም ይከታተላል።",
                "የግቢ ጉባኤውን ሕጋዊ ደብዳቤዎች፣ ቃለ ጉባኤዎች፣ ማኅተምና ውጫዊ ግንኙነቶች በሥርዓት ይመራል።"
            ),
            officeRoles = listOf(
                OfficeRoleDuties(
                    roleCode = "፩",
                    amharicRole = "ሰብሳቢ (Chairperson)",
                    englishRole = "Gibi Gubae Chairperson",
                    duties = listOf(
                        "የግቢ ጉባኤውን ጠቅላላ ጉባኤ፣ ሥራ አስፈጻሚ ኮሚቴ እና የ10ሩን ክፍላት አገልግሎት በበላይነት ይመራል።",
                        "የግቢ ጉባኤውን ወክሎ ከማኅበረ ቅዱሳን ወልቂጤ ማዕከል፣ ከአጥቢያ ቤተ ክርስቲያንና ከዩኒቨርሲቲው ጋር ግንኙነት ያደርጋል።",
                        "የጽሕፈት ቤቱንና የ10ሩን ክፍላት ዓመታዊ ዕቅድ፣ ወርሐዊ የድርጊት መርሐ ግብርና በጀት አፈጻጸም ይከታተላል።",
                        "የግቢ ጉባኤውን ሕጋዊ ሰነዶችና የባንክ ወጪ ማዘዣዎችን ከሚመለከታቸው ፈራሚዎች ጋር በጋራ ይፈርማል።"
                    )
                ),
                OfficeRoleDuties(
                    roleCode = "፪",
                    amharicRole = "ምክትል ሰብሳቢ (Vice Chairperson)",
                    englishRole = "Gibi Gubae Vice Chairperson",
                    duties = listOf(
                        "ሰብሳቢው በማይኖርበት ጊዜ ሰብሳቢውን ተክቶ የጽሕፈት ቤቱንና የግቢ ጉባኤውን ሥራዎች ይመራል።",
                        "የ10ሩን ክፍላት ዕለታዊና ወርሐዊ አፈጻጸም፣ የወርሐዊ ዕቅድ አቀራረብና ቅንጅት በቅርበት ይከታተላል።",
                        "በክፍላት መካከል የሚፈጠሩ የአገልግሎት መደራረቦችንና ክፍተቶችን በመፍታት ለሰብሳቢው ሪፖርት ያቀርባል።",
                        "በጽሕፈት ቤቱና በሥራ አስፈጻሚ ኮሚቴ የሚሰጡ ተጨማሪ ኃላፊነቶችን ይፈጽማል።"
                    )
                ),
                OfficeRoleDuties(
                    roleCode = "፫",
                    amharicRole = "ጸሐፊ (Secretary)",
                    englishRole = "Gibi Gubae Secretary",
                    duties = listOf(
                        "የጠቅላላ ጉባኤ፣ የሥራ አስፈጻሚ ኮሚቴ እና የጽሕፈት ቤቱን ቃለ ጉባኤዎች በተከታታይ ቁጥር ይይዛል፤ ይጠብቃል።",
                        "የግቢ ጉባኤውን ገቢና ወጪ ደብዳቤዎች፣ ማኅተም፣ የ10ሩን ክፍላት ዓመታዊ ዕቅድ ሰነዶችና ሪፖርቶች ያደራጃል።",
                        "የጽሕፈት ቤቱን ዓመታዊ ዕቅድ፣ ወርሐዊ የድርጊት መርሐ ግብርና የበጀት አጠቃቀም መረጃዎችን አጠናቅሮ ያቀርባል።",
                        "ከሰብሳቢው ጋር በመመካከር የስብሰባ አጀንዳዎችን ያዘጋጃል፤ የውሳኔዎችንም ተፈጻሚነት ይከታተላል።"
                    )
                )
            ),
            subClasses = emptyList()
        )
    }

    val allCharters: List<DepartmentCharterDetail> by lazy {
        DepartmentChartersPart1.charters +
            DepartmentChartersPart2.charters +
            DepartmentChartersPart3.charters
    }

    private val byIdMap: Map<String, DepartmentCharterDetail> by lazy {
        allCharters.associateBy { it.departmentId }
    }

    fun findCharterForDepartment(dept: GibiGubaeDepartment): DepartmentCharterDetail? {
        if (ExecutiveOfficeIds.isExecutiveOffice(dept)) return secretariatOfficeCharter
        byIdMap[dept.id]?.let { return it }
        return when (dept.code.uppercase()) {
            "DEPT_01" -> byIdMap["dept_education"]
            "DEPT_02" -> byIdMap["dept_bach_coord"]
            "DEPT_03" -> byIdMap["dept_member_care"]
            "DEPT_04" -> byIdMap["dept_mezmur_art"]
            "DEPT_05" -> byIdMap["dept_dev_income"]
            "DEPT_06" -> byIdMap["dept_finance_prop"]
            "DEPT_07" -> byIdMap["dept_charity_abinet"]
            "DEPT_08" -> byIdMap["dept_media_pr"]
            "DEPT_09" -> byIdMap["dept_planning_hr"]
            "DEPT_10" -> byIdMap["dept_audit"]
            else -> allCharters.getOrNull((dept.sortOrder.toInt() - 1).coerceIn(0, allCharters.lastIndex))
        }
    }
}
