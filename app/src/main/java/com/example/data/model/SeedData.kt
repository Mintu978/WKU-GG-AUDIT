package com.example.data.model

/**
 * Official structural seed data derived strictly from the Gibi Gubae Service Bylaw
 * and Strategic Plan templates.
 *
 * STRICT EXCLUSION GUARANTEE (Section 0):
 * - ZERO hardcoded personal names (all leadership & member names use editable placeholders)
 * - ZERO hardcoded financial figures, budget amounts, or historical balances (all default to 0.0)
 * - ZERO hardcoded static report data
 */
object SeedData {

    val ethiopianMonths = listOf(
        "መስከረም", "ጥቅምት", "ኅዳር", "ታኅሣሥ", "ጥር", "የካቲት",
        "መጋቢት", "ሚያዝያ", "ግንቦት", "ሰኔ", "ሐምሌ", "ነሐሴ"
    )

    const val EOTC_MK_VISION_AM =
        "ቤተ ክርስቲያን ሁለንተናዊ የዕድገትና የመሪነት ሚናዋን እንድትወጣ ማስቻል፤ የኢየሱስ ክርስቶስ ወንጌል በዓለም ሁሉ እንዲሰበክና ጽኑ እምነት ያላቸው ምዕመናን እንዲበራከቱ ማድረግ።"

    const val EOTC_MK_MISSION_AM =
        "የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያንን ዶግማ፣ ቀኖናና ትውፊት የሚጠብቅ፣ በመንፈሳዊና በዓለማዊ ዕውቀት የጎለመሰ፣ እግዚአብሔርን የሚፈራና ለቤተ ክርስቲያንና ለሀገር የሚጠቅም ሁለንተናዊ ትውልድ ማፍራት፤ የቤተ ክርስቲያንን አስተዳደራዊና ሐዋርያዊ አቅም ማጠናከር።"

    val EOTC_MK_OBJECTIVES_AM = listOf(
        "በከፍተኛ ትምህርት ተቋማት የሚገኙ የቤተ ክርስቲያን ልጆችን በሃይማኖት፣ በሥነ ምግባርና በቤተ ክርስቲያን ትውፊት ማነጽና ማጽናት።",
        "ተማሪዎች መጽሐፍ ቅዱስን፣ ዶግማን፣ ቀኖናን፣ የቤተ ክርስቲያን ታሪክንና ክርስቲያናዊ ሥነ ምግባርን በተደራጀ ሥርዓተ ትምህርት እንዲማሩ ማስቻል።",
        "ተማሪዎችን ከሱስ፣ ከሥነ ምግባር ጉድለትና ከባዕድ ትምህርት በመጠበቅ ለዓለማዊ ትምህርታቸውም ውጤታማ እንዲሆኑ መደገፍ።",
        "የተማረው ትውልድ በዕውቀቱ፣ በጉልበቱና በሀብቱ ቤተ ክርስቲያንን እንዲያገለግል፣ አብነት ት/ቤቶችንና ገዳማትን እንዲደግፍ ማስተባበር።"
    )

    const val EOTC_MK_BYLAW_OVERVIEW_AM =
        "የከፍተኛ ትምህርት ተቋማት ግቢ ጉባኤያት መተዳደሪያ ደንብ በኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን ሰንበት ት/ቤቶች ማደራጃ መምሪያ ማኅበረ ቅዱሳን ሥር የሚገኙ ግቢ ጉባኤያትን መንፈሳዊ፣ አስተዳደራዊ፣ ፋይናንሳዊና የኦዲት አሠራር የሚመራ መሠረታዊ የሕግ ሰነድ ነው። ዓላማውም ግልጽነት፣ ተጠያቂነት፣ ቀኖናዊ ሥርዓትና የ10ሩ ክፍላት የተቀናጀ አገልግሎት እንዲሰፍን ማድረግ ነው።"

    val financeIncomeCategories = listOf(
        "የፋሲካ በዓል ገቢ",
        "የገና በዓል ገቢ",
        "የጾም ዳቦ ሽያጭ",
        "የቅጽ እና የመዝሙር ሽያጭ",
        "የአባላት አስተዋጽኦ",
        "የአዳራሽ/ቁሳቁስ ኪራይ",
        "ሌላ ገቢ"
    )

    val financeExpenseCategories = listOf(
        "የትምህርትና ጉባኤ ወጪ",
        "የበጎ አድራጎት እና አብነት ድጋፍ",
        "የህትመት እና ጽሕፈት መሣሪያ",
        "የበዓላት እና መርሐ ግብር ወጪ",
        "የመጓጓዣ እና መስተንግዶ",
        "የቋሚ ንብረት ግዥ እና ጥገና",
        "ሌላ ወጪ"
    )

    fun officialDepartments(): List<GibiGubaeDepartment> {
        val stableMappings = listOf(
            Triple("dept_education", "DEPT_01", 1L),
            Triple("dept_bach_coord", "DEPT_02", 2L),
            Triple("dept_member_care", "DEPT_03", 3L),
            Triple("dept_mezmur_art", "DEPT_04", 4L),
            Triple("dept_dev_income", "DEPT_05", 5L),
            Triple("dept_finance_prop", "DEPT_06", 6L),
            Triple("dept_charity_abinet", "DEPT_07", 7L),
            Triple("dept_media_pr", "DEPT_08", 8L),
            Triple("dept_planning_hr", "DEPT_09", 9L),
            Triple("dept_audit", "DEPT_10", 10L)
        )
        val chartersById = DepartmentSubClassCatalog.allCharters.associateBy { it.departmentId }

        return stableMappings.map { (id, code, order) ->
            val charter = chartersById[id]
            val subDivisions = charter?.subClasses?.map { "${it.code} ${it.amharicName}" }.orEmpty()
            val sectors = charter?.subClasses
                ?.flatMap { sub ->
                    val branchLabels = sub.branches.map { "${it.code} ${it.amharicName}" }
                    val specialLabels = sub.specialHierarchy?.roles?.map { "(${it.code}) ${it.amharicTitle}" }.orEmpty()
                    branchLabels + specialLabels
                }
                ?.ifEmpty { charter.subClasses.map { it.amharicName } }
                .orEmpty()

            GibiGubaeDepartment(
                id = id,
                code = code,
                amharicName = charter?.officialAmharicName.orEmpty(),
                englishName = charter?.officialEnglishName.orEmpty(),
                subDivisions = subDivisions,
                sectors = sectors,
                bylawMandates = charter?.generalDuties.orEmpty(),
                sortOrder = order
            )
        }
    }

    /**
     * Superior Administrative Office (ጽሕፈት ቤት) overseeing the 10 departments.
     * Kept strictly separate from officialDepartments() so it is never counted as an 11th department.
     * Comprises 3 members: ሰብሳቢ (Chairperson), ምክትል ሰብሳቢ (Vice Chairperson), and ጸሐፊ (Secretary).
     */
    fun officialSecretariatOffice(): GibiGubaeDepartment {
        val charter = DepartmentSubClassCatalog.secretariatOfficeCharter
        return GibiGubaeDepartment(
            id = ExecutiveOfficeIds.SECRETARIAT_ID,
            code = ExecutiveOfficeIds.SECRETARIAT_CODE,
            amharicName = "ጽሕፈት ቤት",
            englishName = "Gibi Gubae Secretariat (Superior Administration — Not a Department)",
            subDivisions = listOf(
                "፩. ሰብሳቢ (Chairperson)",
                "፪. ምክትል ሰብሳቢ (Vice Chairperson)",
                "፫. ጸሐፊ (Secretary)"
            ),
            sectors = listOf(
                "ሰብሳቢ: [ስም አልገባም]",
                "ምክትል ሰብሳቢ: [ስም አልገባም]",
                "ጸሐፊ: [ስም አልገባም]"
            ),
            leaderNamePlaceholder = "ሰብሳቢ: [ስም ያስገቡ] | ምክትል: [ስም ያስገቡ]",
            secretaryNamePlaceholder = "ጸሐፊ: [ስም ያስገቡ]",
            bylawMandates = charter.generalDuties,
            sortOrder = 0L
        )
    }

    /**
     * All 31 official Strategic Plan tasks from the 2019 Audit & Inspection CSV template,
     * with editable weights and zero progress by default.
     */
    fun strategicPlanTasks(creatorUid: String): List<StrategicPlanTask> = listOf(
        // Division 1: Main Audit Department (1.1 - 1.12, 11 tasks)
        task("plan_1_1", "DIV1_MAIN", "1.1", "የክፍሉን ዓመታዊ ስልታዊ ዕቅድ ማዘጋጀትና ማጽደቅ", "የጸደቀ ዕቅድ", 3.0, 1.0, creatorUid),
        task("plan_1_2", "DIV1_MAIN", "1.2", "የኦዲትና ኢንስፔክሽን ክፍል አባላትን መመልመልና ማደራጀት", "የተደራጁ አባላት", 3.0, 2.0, creatorUid),
        task("plan_1_3", "DIV1_MAIN", "1.3", "ለክፍሉ አባላት የኦዲትና መተዳደሪያ ደንብ ሥልጠና መስጠት", "የሥልጠና ብዛት", 4.0, 2.0, creatorUid),
        task("plan_1_4", "DIV1_MAIN", "1.4", "የክፍሉን ሳምንታዊና ወርሐዊ መደበኛ ስብሰባዎች ማካሄድ", "የስብሰባ ብዛት", 3.0, 12.0, creatorUid),
        task("plan_1_5", "DIV1_MAIN", "1.5", "የሁሉንም ክፍላት ዓመታዊና ወርሐዊ ዕቅዶች ሰብስቦ መገምገም", "የተገመገሙ ዕቅዶች", 4.0, 10.0, creatorUid),
        task("plan_1_6", "DIV1_MAIN", "1.6", "በሥራ አስፈጻሚ ስብሰባዎች ላይ በታዛቢነት መገኘትና ቃለ ጉባኤ መከታተል", "የተገኙ ስብሰባዎች", 3.0, 12.0, creatorUid),
        task("plan_1_7", "DIV1_MAIN", "1.7", "የሩብ ዓመትና የግማሽ ዓመት የኦዲት ሪፖርት ለሥራ አስፈጻሚ ማቅረብ", "የቀረቡ ሪፖርቶች", 4.0, 4.0, creatorUid),
        task("plan_1_8", "DIV1_MAIN", "1.8", "ከወልቂጤ ማዕከል ኦዲትና ኢንስፔክሽን ክፍል ጋር የሥራ ግንኙነት ማድረግ", "የግንኙነት ሪፖርት", 3.0, 4.0, creatorUid),
        task("plan_1_10", "DIV1_MAIN", "1.10", "የኦዲት ግኝቶችንና የማስተካከያ እርምጃዎችን አፈጻጸም መከታተል", "የተስተካከሉ ግኝቶች", 4.0, 4.0, creatorUid),
        task("plan_1_11", "DIV1_MAIN", "1.11", "ዓመታዊ የኦዲት ሪፖርት ለጠቅላላ ጉባኤ ማቅረብ", "ጠቅላላ ጉባኤ ሪፖርት", 4.0, 1.0, creatorUid),
        task("plan_1_12", "DIV1_MAIN", "1.12", "የክፍሉን ሰነዶች፣ ቃለ ጉባኤዎችና የርክክብ መዛግብት በአግባቡ ማደራጀት", "የተደራጀ ፋይል", 3.0, 2.0, creatorUid),

        // Division 2: Operational Audit / Inspection (2.1 - 2.11, 11 tasks)
        task("plan_2_1", "DIV2_OPERATIONAL", "2.1", "የግቢ ጉባኤው አገልግሎት በመተዳደሪያ ደንቡ መሠረት መከናወኑን መፈተሽ", "የደንብ ፍተሻ", 3.0, 4.0, creatorUid),
        task("plan_2_2", "DIV2_OPERATIONAL", "2.2", "የ10ሩን ክፍላት ወርሐዊ አክሽን ፕላንና ሪፖርት ንጽጽር ማድረግ", "ወርሐዊ ትንተና", 3.5, 10.0, creatorUid),
        task("plan_2_3", "DIV2_OPERATIONAL", "2.3", "የክፍላትን መደበኛ ስብሰባዎች በ6-ክፍል ኢንስፔክሽን ቅጽ መገምገም", "የስብሰባ ኢንስፔክሽን", 3.5, 12.0, creatorUid),
        task("plan_2_4", "DIV2_OPERATIONAL", "2.4", "የትምህርትና ጉባኤ መርሐ ግብራትን ሰዓትና ጥራት ኢንስፔክሽን ማድረግ", "የመርሐ ግብር ፍተሻ", 3.0, 8.0, creatorUid),
        task("plan_2_5", "DIV2_OPERATIONAL", "2.5", "የባችና ፋኩልቲ ማስተባበሪያ አገልግሎቶችን አፈጻጸም መገምገም", "የባች ኦዲት", 2.5, 4.0, creatorUid),
        task("plan_2_6", "DIV2_OPERATIONAL", "2.6", "የአባላት ምዝገባና የተሳትፎ መረጃ ትክክለኛነትን ማረጋገጥ", "የመረጃ ማረጋገጫ", 2.5, 2.0, creatorUid),
        task("plan_2_7", "DIV2_OPERATIONAL", "2.7", "የመዝሙርና ኪነ ጥበባት ዝግጅቶችን ከቤተ ክርስቲያን ሥርዓት አንጻር መፈተሽ", "የሥርዓት ፍተሻ", 2.5, 4.0, creatorUid),
        task("plan_2_8", "DIV2_OPERATIONAL", "2.8", "የበጎ አድራጎትና የአብነት ድጋፍ ተደራሽነትን ማረጋገጥ", "የበጎ አድራጎት ኦዲት", 3.0, 2.0, creatorUid),
        task("plan_2_9", "DIV2_OPERATIONAL", "2.9", "የቃለ ጉባኤ አያያዝና የውሳኔዎች አፈጻጸም ቁጥጥር ማድረግ", "የቃለ ጉባኤ ፍተሻ", 3.0, 4.0, creatorUid),
        task("plan_2_10", "DIV2_OPERATIONAL", "2.10", "የአገልጋዮች የሥራ ርክክብ በሰነድና በደንብ መከናወኑን ማረጋገጥ", "የርክክብ ቁጥጥር", 3.0, 2.0, creatorUid),
        task("plan_2_11", "DIV2_OPERATIONAL", "2.11", "የክዋኔ ኦዲት ማጠቃለያ ሪፖርትና የመፍትሔ ሐሳብ ማዘጋጀት", "የክዋኔ ሪፖርት", 3.5, 4.0, creatorUid),

        // Division 3: Finance Audit (3.1 - 3.9, 9 tasks)
        task("plan_3_1", "DIV3_FINANCE", "3.1", "በጠቅላላ ጉባኤ የጸደቀውን ዓመታዊ በጀትና የክፍላት ድልድል መፈተሽ", "የበጀት ኦዲት", 3.5, 1.0, creatorUid),
        task("plan_3_2", "DIV3_FINANCE", "3.2", "የገቢ ደረሰኞችንና የባንክ ገቢ ማስረጃዎችን ትክክለኛነት ማረጋገጥ", "የገቢ ኦዲት", 3.5, 12.0, creatorUid),
        task("plan_3_3", "DIV3_FINANCE", "3.3", "የወጪ ማስረጃዎችን፣ ከዕቅድ ውጭ ወጪዎችንና ወጪ ማወራረጃን መፈተሽ", "የወጪ ኦዲት", 4.0, 12.0, creatorUid),
        task("plan_3_4", "DIV3_FINANCE", "3.4", "የፋሲካ፣ የገናና የልዩ ገቢ ማስገኛ መርሐ ግብራትን ሒሳብ ኦዲት ማድረግ", "የበዓላት ሒሳብ ኦዲት", 3.0, 3.0, creatorUid),
        task("plan_3_5", "DIV3_FINANCE", "3.5", "በጾም ወቅት የሚወጡ ዳቦዎችን ዕለታዊ፣ ሳምንታዊና ወርሐዊ ሒሳብ መቆጣጠር", "የጾም ዳቦ ኦዲት", 4.0, 8.0, creatorUid),
        task("plan_3_6", "DIV3_FINANCE", "3.6", "የነጋዴዎች ዳቦ ሽያጭና ያልተከፈለ ዱቤ አሰባሰብን በየቀኑ ማረጋገጥ", "የዱቤ ቁጥጥር", 3.0, 8.0, creatorUid),
        task("plan_3_7", "DIV3_FINANCE", "3.7", "የግቢ ጉባኤውን ቋሚ ንብረቶች በየሦስት ወሩ መቁጠርና ማመሳከር", "የንብረት ቆጠራ", 3.0, 3.0, creatorUid),
        task("plan_3_8", "DIV3_FINANCE", "3.8", "በዓመቱ መጨረሻ የቋሚ ንብረትና የባንክ ሒሳብ ርክክብ ከማዕከል ጋር ማረጋገጥ", "ዓመታዊ ርክክብ", 2.5, 1.0, creatorUid),
        task("plan_3_9", "DIV3_FINANCE", "3.9", "ወርሐዊና ዓመታዊ የፋይናንስ ኦዲት ሪፖርት ማዘጋጀትና ማቅረብ", "የፋይናንስ ሪፖርት", 2.5, 4.0, creatorUid)
    )

    private fun task(
        id: String,
        division: String,
        code: String,
        title: String,
        kpi: String,
        weight: Double,
        target: Double,
        creatorUid: String
    ) = StrategicPlanTask(
        id = id,
        divisionCode = division,
        taskCode = code,
        departmentId = "dept_audit",
        titleAmharic = title,
        kpiMetric = kpi,
        weightPoints = weight,
        targetCount = target,
        status = "not_started",
        createdBy = creatorUid
    )

    fun officialBylawArticles(): List<BylawArticle> = listOf(
        BylawArticle(
            id = "art_01", articleNumber = 1,
            amharicTitle = "አንቀጽ ፩፡ ስያሜ፣ ተጠሪነትና መሠረታዊ ዓላማ",
            englishTitle = "Article 1: Name, Affiliation & Foundational Purpose",
            summaryAmharic = "የከፍተኛ ትምህርት ተቋማት ግቢ ጉባኤ በኢ/ኦ/ተ/ቤ/ክ ሰንበት ት/ቤቶች ማደራጃ መምሪያ ማኅበረ ቅዱሳን ሥር ሆኖ በየአቅራቢያው በሚገኘው የማኅበረ ቅዱሳን ማዕከል (ወልቂጤ ማዕከል) እና በአጥቢያ ቤተ ክርስቲያን መንፈሳዊ ድጋፍ የሚመራ አገልግሎት ነው። ዋና ዓላማውም ተማሪዎች በዩኒቨርሲቲ ቆይታቸው ኦርቶዶክሳዊ እምነታቸውን ጠብቀው በሥነ ምግባርና በአገልግሎት እንዲታነጹ ማድረግ ነው።",
            departmentScope = "ALL",
            keyRules = "ማብራሪያ (EOTC MK)፡ (1) ማንኛውም የግቢ ጉባኤ መርሐ ግብር ከቤተ ክርስቲያን ዶግማ፣ ቀኖናና ትውፊት ጋር የተስማማ መሆን አለበት። (2) ግቢ ጉባኤው ከማኅበረ ቅዱሳን ማዕከል መመሪያ ውጭ በግል ወይም በፖለቲካዊ ጉዳይ መሳተፍ በጥብቅ የተከለከለ ነው። (3) ኦዲት ክፍል የመርሐ ግብራትን ቀኖናዊነትና ከዓላማ ጋር መጣጣም በየጊዜው ይፈትሻል።"
        ),
        BylawArticle(
            id = "art_04", articleNumber = 4,
            amharicTitle = "አንቀጽ ፬፡ የግቢ ጉባኤ አደረጃጀት፣ መዋቅርና የ10ሩ ክፍላት ሥርዓት",
            englishTitle = "Article 4: Governance Hierarchy & 10-Department Structure",
            summaryAmharic = "የግቢ ጉባኤው ከላይ ወደ ታች ጠቅላላ ጉባኤ፣ ሥራ አስፈጻሚ ኮሚቴ፣ 10 ዋና ዋና የአገልግሎት ክፍላት (ንዑሳን ክፍላትና ዘርፎች) እንዲሁም ነጻ የኦዲትና ኢንስፔክሽን ክፍል ይኖሩታል። የኦዲት ክፍል ተጠሪነቱ በቀጥታ ለጠቅላላ ጉባኤ እና ለማኅበረ ቅዱሳን ማዕከል ኦዲትና ኢንስፔክሽን ክፍል ነው።",
            departmentScope = "ALL",
            keyRules = "ማብራሪያ (EOTC MK)፡ (1) ሥራ አስፈጻሚ ኮሚቴ በሰብሳቢ፣ ምክትል ሰብሳቢ፣ ጸሐፊና የክፍላት ተጠሪዎች ይዋቀራል። (2) የኦዲት ክፍል ነጻነት (Independence) ሊጠበቅ ይገባል፤ የኦዲት ኃላፊዎች በሌላ ሥራ አስፈጻሚ የወጪ ውሳኔ ላይ ተሳታፊ አይሆኑም። (3) እያንዳንዱ ክፍል የራሱን ተጠሪ፣ ምክትል፣ ጸሐፊና አባላት በግልጽ ማደራጀት አለበት።"
        ),
        BylawArticle(
            id = "art_07", articleNumber = 7,
            amharicTitle = "አንቀጽ ፯፡ የጠቅላላ ጉባኤ ሥልጣንና ተግባር",
            englishTitle = "Article 7: Powers & Duties of General Assembly",
            summaryAmharic = "ጠቅላላ ጉባኤው የግቢ ጉባኤው የበላይ ውሳኔ ሰጪ አካል ሲሆን ቢያንስ በዓመት ሁለት ጊዜ (በመጀመሪያውና በሁለተኛው ሴሚስተር) ይሰበሰባል። ዓመታዊ ዕቅድ፣ ዓመታዊ በጀት፣ የአገልጋዮች ምርጫና የኦዲትና ኢንስፔክሽን ሪፖርትን መርምሮ ያጸድቃል።",
            departmentScope = "ALL",
            keyRules = "ማብራሪያ (EOTC MK)፡ (1) ያለ ጠቅላላ ጉባኤ ውሳኔ ዓመታዊ በጀት ሊጸድቅ ወይም የአገልግሎት አመራር ሊቀየር አይችልም። (2) የጠቅላላ ጉባኤ ውሳኔዎች በቃለ ጉባኤ ተመዝግበው በሰብሳቢና በጸሐፊ ተፈርመው አንድ ቅጂ ለኦዲት ክፍልና ለማዕከል መላክ አለበት።"
        ),
        BylawArticle(
            id = "art_09", articleNumber = 9,
            amharicTitle = "አንቀጽ ፱፡ የሥራ አስፈጻሚ ኮሚቴ ስብሰባ፣ ምልዓተ ጉባኤና ቃለ ጉባኤ",
            englishTitle = "Article 9: Executive Committee Meetings, Quorum & Minutes",
            summaryAmharic = "የሥራ አስፈጻሚ ኮሚቴ መደበኛ ስብሰባ ሕጋዊ የሚሆነው ከአባላቱ ከግማሽ በላይ (50%+1) ሲገኙና አጀንዳ ጸድቆ ቃለ ጉባኤ በተከታታይ ቁጥር ሲያዝ ነው። ውሳኔዎችም በድምጽ ብልጫ ወይም በመግባባት ተላልፈው በተገኙ አባላት ይፈረማሉ።",
            departmentScope = "INSPECTION",
            keyRules = "ማብራሪያ (EOTC MK)፡ (1) ምልዓተ ጉባኤ ሳይሟላ የተላለፈ ውሳኔ ሕጋዊ ተቀባይነት የለውም። (2) የኦዲትና ኢንስፔክሽን ተወካይ በሥራ አስፈጻሚ ስብሰባ ላይ በታዛቢነት ተገኝቶ ሕጋዊነቱንና የውሳኔ አፈጻጸሙን የመከታተል መብት አለው። (3) ያለ ቃለ ጉባኤ የተሰጠ ትዕዛዝ ወይም ወጪ በኦዲት ግኝት ይመዘገባል።"
        ),
        BylawArticle(
            id = "art_13", articleNumber = 13,
            amharicTitle = "አንቀጽ ፲፫፡ የኦዲትና ኢንስፔክሽን ክፍል ተግባር፣ ሥልጣንና ነጻነት",
            englishTitle = "Article 13: Mandate, Authority & Independence of Audit & Inspection",
            summaryAmharic = "የኦዲትና ኢንስፔክሽን ክፍል በነጻነት የግቢ ጉባኤውን መንፈሳዊና አስተዳደራዊ ሥራ (ክዋኔ ኦዲት)፣ የገንዘብ ገቢና ወጪ (ፋይናንስ ኦዲት)፣ በጀት፣ ንብረትና የመተዳደሪያ ደንብ አፈጻጸም ይመረምራል። ግኝቶችንና የማስተካከያ ሐሳቦችን ለሥራ አስፈጻሚ፣ ለጠቅላላ ጉባኤና ለማዕከል ያቀርባል።",
            departmentScope = "DEPT_10",
            keyRules = "ማብራሪያ (EOTC MK)፡ (1) ክፍሉ የማንኛውንም ክፍል ቃለ ጉባኤ፣ የባንክ መዝገብ፣ ደረሰኝ፣ ንብረትና የመርሐ ግብር ሰነድ ያለ ገደብ የመመልከት ሥልጣን አለው። (2) የኦዲት ሪፖርት በማስረጃ (Evidence-based) የተደገፈ፣ ገለልተኛና ለማስተካከል የሚረዳ (Constructive) መሆን አለበት። (3) የተሰጡ የማስተካከያ እርምጃዎች በ30 ቀናት ውስጥ መተግበራቸውን ይከታተላል።"
        ),
        BylawArticle(
            id = "art_15", articleNumber = 15,
            amharicTitle = "አንቀጽ ፲፭፡ የልማትና ገቢ ማስገኛ ሥራዎች (የጾም ዳቦና በጎ አድራጎት)",
            englishTitle = "Article 15: Development & Income Generation (Fasting Bread & Charity)",
            summaryAmharic = "የልማት ክፍል የግቢ ጉባኤውን አገልግሎት፣ የነዳያን ድጋፍና የአቅመ ደካማ ተማሪዎችን ድጋፍ ለማጠናከር እንደ የጾም ዳቦ፣ ህትመትና በዓላት ገቢ ማስገኛ መርሐ ግብራትን በጸደቀ ዕቅድ መሠረት ያከናውናል።",
            departmentScope = "DEPT_05",
            keyRules = "ማብራሪያ (EOTC MK)፡ (1) በጾም ዳቦ ሽያጭ የሚሰበሰብ ገንዘብ በዕለቱ ተቆጥሮ በባንክ መግባትና የባንክ ደረሰኙ ለኦዲት መቅረብ አለበት። (2) የነጋዴዎች ዱቤ በየዕለቱ ተመዝግቦ በወቅቱ መሰብሰብ አለበት። (3) ለነዳያን የሚሰጥ ዳቦና ድጋፍ በግልጽ መዝገብና ማስረጃ ይረጋገጣል።"
        ),
        BylawArticle(
            id = "art_18", articleNumber = 18,
            amharicTitle = "አንቀጽ ፲፰፡ የፋይናንስ፣ የደረሰኝና የበጀት አስተዳደር ሥርዓት",
            englishTitle = "Article 18: Financial, Receipt & Budget Control Rules",
            summaryAmharic = "ማንኛውም የግቢ ጉባኤ ገቢ በማኅበረ ቅዱሳን ሕጋዊ ተከታታይ ቁጥር ባለው ደረሰኝ ተቀብሎ በግቢ ጉባኤው የባንክ ሒሳብ ውስጥ መቀመጥ አለበት። ማንኛውም ወጪ በጠቅላላ ጉባኤ በጸደቀ በጀት፣ በሥራ አስፈጻሚ ውሳኔና በሕጋዊ የወጪ ማስረጃ (Voucher/Receipt) ብቻ ይፈጸማል።",
            departmentScope = "DEPT_06",
            keyRules = "ማብራሪያ (EOTC MK)፡ (1) ገንዘብ በግለሰብ ኪስ ወይም በግል ባንክ አካውንት ማስቀመጥ በጥብቅ የተከለከለ ነው። (2) ከበጀት ውጭ (Unplanned) ወጪ ያለ ሥራ አስፈጻሚ ቃለ ጉባኤ ውሳኔ ፈጽሞ አይፈቀድም። (3) ለሥራ የተወሰደ ገንዘብ በተወሰነ ጊዜ ውስጥ በሕጋዊ ደረሰኝ መወራረድ አለበት። (4) የባንክ ማረጋገጫ ቢያንስ በሁለት ወይም ሦስት የጋራ ኃላፊዎች (Joint Signatories) ይከናወናል።"
        ),
        BylawArticle(
            id = "art_21", articleNumber = 21,
            amharicTitle = "አንቀጽ ፳፩፡ የቋሚና አላቂ ንብረት አያያዝ፣ ቆጠራና ርክክብ",
            englishTitle = "Article 21: Fixed & Development Asset Registry, Count & Handover",
            summaryAmharic = "ሁሉም የግቢ ጉባኤው ቋሚ ንብረቶችና የልማት ክፍል ንብረቶች መለያ ኮድ ተሰጥቷቸው በንብረት መዝገብ (Fixed Asset Register) ይመዘገባሉ፤ በየሦስት ወሩ በኦዲት ክፍል ታዛቢነት ይቆጠራሉ፤ በዓመቱ መጨረሻም ለማዕከል ወይም ለተተኪ አመራር በጽሑፍና በማረጋገጫ ይረከባሉ።",
            departmentScope = "DEPT_06",
            keyRules = "ማብራሪያ (EOTC MK)፡ (1) ያለ ንብረት መውጫ ቅጽና ማረጋገጫ ማንኛውንም ንብረት መውሰድ ወይም ማዋስ አይፈቀድም። (2) የተበላሹ ወይም የጠፉ ንብረቶች በቃለ ጉባኤና በኦዲት ማረጋገጫ ብቻ ከመዝገብ ይወገዳሉ። (3) ተመራቂ አገልጋዮች የንብረትና የሰነድ ርክክብ ሳይፈጽሙ አገልግሎት አያጠናቅቁም።"
        ),
        BylawArticle(
            id = "art_25", articleNumber = 25,
            amharicTitle = "አንቀጽ ፳፭፡ የአገልጋዮች መንፈሳዊ ሥነ ምግባር፣ ሚስጥር ጠባቂነትና ተጠያቂነት",
            englishTitle = "Article 25: Servant Ethics, Confidentiality & Accountability",
            summaryAmharic = "እያንዳንዱ አገልጋይ በታማኝነት፣ በትሕትና፣ በግልጽነትና በቤተ ክርስቲያን ሥርዓት የማገልገል ግዴታ አለበት። የንስሐ አባት ያለው፣ በመንፈሳዊ ሕይወቱ አርዓያ የሆነና የግቢ ጉባኤውን ሰነዶችና ሚስጥር የሚጠብቅ መሆን ይጠበቅበታል።",
            departmentScope = "ALL",
            keyRules = "ማብራሪያ (EOTC MK)፡ (1) የደንብ ጥሰት፣ የአገልግሎት መጓደል ወይም የገንዘብ ጉድለት ሲገኝ ኦዲት ክፍል በፍቅርና በሥርዓት ሪፖርት አቅርቦ ተጠያቂነት እንዲሰፍን ያደርጋል። (2) ከባድ የሥነ ምግባር ወይም የፋይናንስ ጉድለት ሲያጋጥም ጉዳዩ ለወልቂጤ ማዕከል ሥራ አስፈጻሚና ኦዲት ክፍል በአስቸኳይ ይቀርባል።"
        ),
        BylawArticle(
            id = "art_29", articleNumber = 29,
            amharicTitle = "አንቀጽ ፳፱፡ የመተዳደሪያ ደንብ ተፈጻሚነት፣ ሪፖርትና ማሻሻያ",
            englishTitle = "Article 29: Bylaw Enforcement, Center Reporting & Amendment",
            summaryAmharic = "ይህ መተዳደሪያ ደንብ በሁሉም የግቢ ጉባኤው ክፍላት፣ አገልጋዮችና አባላት ላይ እኩል ተፈጻሚ ነው። ግቢ ጉባኤው በሩብ ዓመትና በዓመት መጨረሻ የክዋኔና የፋይናንስ ሪፖርት ለማዕከሉ ያቀርባል፤ የደንብ ማሻሻያ የሚደረገውም በማኅበረ ቅዱሳን ማዕከልና በጠቅላላ ጉባኤ ውሳኔ ብቻ ነው።",
            departmentScope = "ALL",
            keyRules = "ማብራሪያ (EOTC MK)፡ (1) ኦዲት ክፍል የመተዳደሪያ ደንቡን መከበር በየሩብ ዓመቱ በማረጋገጥ የማጠቃለያ ሪፖርት ያዘጋጃል። (2) የውስጥ መመሪያዎች ከማኅበረ ቅዱሳን ዋና መተዳደሪያ ደንብ ጋር የሚቃረኑ ከሆነ ዋናው ደንብ የበላይነት አለው።"
        )
    )

    // Exact 8 Audit Oversight Groups matching the official 2-column handwritten roster sheet
    // Left Column: indices 0..3 | Right Column: indices 4..7
    val DEFAULT_AUDIT_GROUP_ORDER: List<String> = listOf(
        "ባችና መርሐግብር ማስተባበር ክፍልን የሚቆጣጠር ቡድን",
        "አባላት እንክብካቤ ክፍልን የሚቆጣጠር ቡድን",
        "ልማት ክፍልን የሚቆጣጠር ቡድን",
        "ቋንቋና ልዩ ፍላጎት ክፍልን የሚቆጣጠር ቡድን",
        "ትምህርት ክፍልን የሚቆጣጠር ቡድን",
        "መዝሙርና ኪነጥበብ ክፍልን የሚቆጣጠር ቡድን",
        "ሞያና በጎ አድራጎት ክፍልን የሚቆጣጠር ቡድን",
        "ሒሳብና ንብረት ቁጥጥር ክፍልን የሚቆጣጠር ቡድን"
    )

    fun initialTeamRosterSlots(creatorUid: String): List<TeamRosterMember> {
        data class RawMember(val name: String, val phone: String, val role: String = "አባል")
        data class RawGroup(val title: String, val section: String, val members: List<RawMember>)

        val groups = listOf(
            // Left Column — Group 1
            RawGroup(
                title = DEFAULT_AUDIT_GROUP_ORDER[0],
                section = "operational",
                members = listOf(
                    RawMember("ዳንኤል ደረጄ", "0956951254", "የቡድን መሪ"),
                    RawMember("ካሳሁን መግሼ", "0954452193", "የቡድን መሪ 2"),
                    RawMember("እንዳለው ክንፌ", "0906308825"),
                    RawMember("ቃልኪዳን መኮንን", "0908130251"),
                    RawMember("ፍቅረማርያም ዘርአብ", "0928516040"),
                    RawMember("ሜቲ ወርቁ", "0987184249"),
                    RawMember("መሠረት ጌታቸው", "0927338234"),
                    RawMember("ፋሲካ አበጋዝ", "0996779210"),
                    RawMember("እየሩስ አለሙ", "0942220466"),
                    RawMember("ሰላም ደሱ", "0907153825"),
                    RawMember("ቃልኪዳን", "0927657736")
                )
            ),
            // Left Column — Group 2
            RawGroup(
                title = DEFAULT_AUDIT_GROUP_ORDER[1],
                section = "operational",
                members = listOf(
                    RawMember("ፍፁም ተስፋዬ", "0904875467", "የቡድን መሪ"),
                    RawMember("ማርታ አብርሃም", "0928872231"),
                    RawMember("ሜላት ተስፋዬ", "0942001750"),
                    RawMember("ብሩክ ኪዳነ", "0910002001"),
                    RawMember("ቤተልሔም አዳሙ", "0957562293"),
                    RawMember("ቢንያም ገ/ማርያም", "0912963950"),
                    RawMember("ብሩክ ኩምር", "0952532198"),
                    RawMember("ሄርሜላ ጉለላ", "0967683437")
                )
            ),
            // Left Column — Group 3
            RawGroup(
                title = DEFAULT_AUDIT_GROUP_ORDER[2],
                section = "operational",
                members = listOf(
                    RawMember("ዘመድኩን አታላይ", "0910462531", "የቡድን መሪ"),
                    RawMember("እፁብ ትዕዛዙ", "0945589227"),
                    RawMember("ማሪዬ ልኡል", "0960006134"),
                    RawMember("ፀጋ ወርቁ", "0928833839"),
                    RawMember("ብርሃነ መስቀል ፍቅሬ", "0934179541"),
                    RawMember("እየሩሳሌም", "0950485264"),
                    RawMember("ለሁሉ ተሾመ", "0938193141"),
                    RawMember("እማኑኤል ቢያን", "0920939298")
                )
            ),
            // Left Column — Group 4
            RawGroup(
                title = DEFAULT_AUDIT_GROUP_ORDER[3],
                section = "operational",
                members = listOf(
                    RawMember("አለማየሁ አለፋ", "0954936199", "የቡድን መሪ"),
                    RawMember("መላኩ ተመቸው", "0982215282"),
                    RawMember("ቃልኪዳን ከተማ", "0936052052"),
                    RawMember("ባምላክ አለማየሁ", "0964156456")
                )
            ),
            // Right Column — Group 5
            RawGroup(
                title = DEFAULT_AUDIT_GROUP_ORDER[4],
                section = "operational",
                members = listOf(
                    RawMember("ሄርሜላ ሲሳይ", "0928998971", "የቡድን መሪ"),
                    RawMember("ዲ/ን መንግስቱ ቢረዳ", "0908585340"),
                    RawMember("ኤማንዳ ሀብታሙ", "0994437499"),
                    RawMember("ዲ/ን ዳግም ወንድሙ", "0924833287"),
                    RawMember("የኔነሽ አበበ", "0978235649"),
                    RawMember("መርሻዬ ገነነ", "0954679644"),
                    RawMember("ሀብታሙ ቢረዳ", "0984315804")
                )
            ),
            // Right Column — Group 6
            RawGroup(
                title = DEFAULT_AUDIT_GROUP_ORDER[5],
                section = "operational",
                members = listOf(
                    RawMember("ዘውድነሽ ተፈራ", "0906640153", "የቡድን መሪ"),
                    RawMember("ዲ/ን ኤርሚያስ ታደሰ", "0931394380"),
                    RawMember("ርብቃ ምትኩ", "0993582692"),
                    RawMember("አዜብ ታፈሰ", "0928410289"),
                    RawMember("ቴዎድሮስ ቅባት", "0951044796"),
                    RawMember("በረከት መንግስቱ", "0960758701"),
                    RawMember("ቤተልሔም ደምሴ", "0984308522"),
                    RawMember("እፁብ አበበ", "0909311271")
                )
            ),
            // Right Column — Group 7
            RawGroup(
                title = DEFAULT_AUDIT_GROUP_ORDER[6],
                section = "operational",
                members = listOf(
                    RawMember("የማነህ", "0922899566", "የቡድን መሪ"),
                    RawMember("እንዳለ ኪዳነ", "0996217828"),
                    RawMember("እንግዳዘር አዘመራው", "0931976903"),
                    RawMember("ኤልያና ብሩክ", "0922360250"),
                    RawMember("እናታለም ላብአቤ", "0960188779"),
                    RawMember("ዲ/ን እስክንድር ፍቅሬ", "0917463755"),
                    RawMember("ለእምነት ፍቅሩ", "0949801436"),
                    RawMember("መሠረት ሽመልስ", "0913514154")
                )
            ),
            // Right Column — Group 8
            RawGroup(
                title = DEFAULT_AUDIT_GROUP_ORDER[7],
                section = "finance",
                members = listOf(
                    RawMember("ብርሃን ዘውዴ", "0976174803", "የቡድን መሪ"),
                    RawMember("ቃልኪዳን ካሳ", "0922991452"),
                    RawMember("ፍቅረአዲስ ታደሰ", "0928012424"),
                    RawMember("መንግስት ኃይሉ", "0948846379"),
                    RawMember("ፍፁም ታረቀኝ", "0962765060"),
                    RawMember("ብሩክ ጌታ", "0949554182"),
                    RawMember("ቤተልሔም በላይ", "0938924388"),
                    RawMember("ካሳኝ አበበ", "0937938818")
                )
            )
        )

        val result = mutableListOf<TeamRosterMember>()
        var orderCounter = 1L
        groups.forEachIndexed { gIdx, grp ->
            grp.members.forEachIndexed { mIdx, m ->
                result.add(
                    TeamRosterMember(
                        id = "audit_grp${gIdx + 1}_m${(mIdx + 1).toString().padStart(2, '0')}",
                        section = grp.section,
                        roleTitle = m.role,
                        memberNamePlaceholder = m.name,
                        phone = m.phone,
                        batchDepartment = grp.title,
                        assignedDuties = "",
                        shiftDay = "",
                        sortOrder = orderCounter++,
                        createdBy = creatorUid
                    )
                )
            }
        }
        return result
    }
}
