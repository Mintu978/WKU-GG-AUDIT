package com.example.data.model

/**
 * Exact verbatim representation of the official 2019 ዓ.ም Audit & Inspection Department
 * Annual Plan PDF (`የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ የኦዲትና ኢንስፔክሽን አገልግሎት ክፍል የ2019 ዓ.ም እቅድ`).
 *
 * Every code, heading, detailed activity, expected outcome, unit, weight, target,
 * monthly schedule (መስ–ነሐ), executing division, budget, manpower, input, and note
 * matches the source PDF strictly without paraphrasing or inventing values.
 */
data class AuditPlanMonthlySchedule(
    val meskerem: Int = 0, // መስ (Q1)
    val tikimt: Int = 0,   // ጥቅ (Q1)
    val hidar: Int = 0,    // ኅዳ (Q1)
    val tahsas: Int = 0,   // ታኅ (Q2)
    val tir: Int = 0,      // ጥር (Q2)
    val yekatit: Int = 0,  // የካ (Q2)
    val megabit: Int = 0,  // መጋ (Q3)
    val miazia: Int = 0,   // ሚያ (Q3)
    val ginbot: Int = 0,   // ግን (Q3)
    val sene: Int = 0,     // ሰኔ (Q4)
    val hamle: Int = 0,    // ሐም (Q4)
    val nehase: Int = 0    // ነሐ (Q4)
) {
    val q1Total: Int get() = meskerem + tikimt + hidar
    val q2Total: Int get() = tahsas + tir + yekatit
    val q3Total: Int get() = megabit + miazia + ginbot
    val q4Total: Int get() = sene + hamle + nehase

    fun asList(): List<Pair<String, Int>> = listOf(
        "መስ" to meskerem,
        "ጥቅ" to tikimt,
        "ኅዳ" to hidar,
        "ታኅ" to tahsas,
        "ጥር" to tir,
        "የካ" to yekatit,
        "መጋ" to megabit,
        "ሚያ" to miazia,
        "ግን" to ginbot,
        "ሰኔ" to sene,
        "ሐም" to hamle,
        "ነሐ" to nehase
    )

    fun quarterTarget(quarterCode: String, isPercentUnit: Boolean): Double {
        val months = when (quarterCode) {
            "Q1" -> listOf(meskerem, tikimt, hidar)
            "Q2" -> listOf(tahsas, tir, yekatit)
            "Q3" -> listOf(megabit, miazia, ginbot)
            "Q4" -> listOf(sene, hamle, nehase)
            else -> listOf(meskerem, tikimt, hidar)
        }
        return if (isPercentUnit) {
            val active = months.filter { it > 0 }
            if (active.isEmpty()) 0.0 else active.sum().toDouble()
        } else {
            months.sum().toDouble()
        }
    }

    fun hasPlannedWorkInQuarter(quarterCode: String): Boolean = when (quarterCode) {
        "Q1" -> q1Total > 0
        "Q2" -> q2Total > 0
        "Q3" -> q3Total > 0
        "Q4" -> q4Total > 0
        else -> false
    }
}

data class OfficialAuditPlanRow(
    val code: String,
    val divisionCode: String,
    val majorActivity: String,
    val detailedActivity: String,
    val expectedOutcome: String,
    val unit: String,
    val activityPoint: Int,
    val annualTargetLabel: String,
    val annualTargetNumeric: Double,
    val weightPercentLabel: String,
    val schedule: AuditPlanMonthlySchedule,
    val executingUnit: String,
    val budgetBirr: Double,
    val manpowerCount: Int,
    val inputsOrResource: String,
    val remarks: String
) {
    val isPercentUnit: Boolean get() = unit.trim() == "በመቶኛ"
}

data class OfficialAuditPlanSection(
    val divisionCode: String,
    val titleAmharic: String,
    val subtotalPoints: Int,
    val subtotalManpower: Int,
    val subtotalTaskLabel: String,
    val rows: List<OfficialAuditPlanRow>
)

object OfficialAuditAnnualPlan2019 {
    const val INVOCATION = "በስመ አብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን"
    const val ORG_LINE = "በኢ/ኦ/ተ/ቤ/ክ በሰ/ት/ቤቶች ማ/መምሪያ ማኅበረ ቅዱሳን ወልቂጤ ማዕከል"
    const val TITLE = "የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ የኦዲትና ኢንስፔክሽን አገልግሎት ክፍል የ2019 ዓ.ም እቅድ"
    const val FISCAL_YEAR = "2019 ዓ.ም"
    const val GRAND_TOTAL_POINTS = 251
    const val GRAND_TOTAL_MANPOWER = 73
    const val GRAND_TOTAL_BUDGET_BIRR = 0.0
    const val GRAND_TOTAL_TASKS_LABEL = "32 ተግባራት"
    const val GRAND_TOTAL_UNITS_LABEL = "2 ክፍላት"
    const val RESPONSIBLE_OFFICER_FOOTER = "የክፍሉ ተጠሪ ፡ ዲ/ን ምንተስኖት ብርሃኑ"

    private val EVERY_MONTH_10 = AuditPlanMonthlySchedule(
        meskerem = 10, tikimt = 10, hidar = 10,
        tahsas = 10, tir = 10, yekatit = 10,
        megabit = 10, miazia = 10, ginbot = 10,
        sene = 10, hamle = 0, nehase = 0
    )

    private val EIGHT_ACTIVE_MONTHS_1 = AuditPlanMonthlySchedule(
        meskerem = 0, tikimt = 1, hidar = 1,
        tahsas = 1, tir = 1, yekatit = 0,
        megabit = 1, miazia = 1, ginbot = 1,
        sene = 1, hamle = 0, nehase = 0
    )

    val sections: List<OfficialAuditPlanSection> = listOf(
        OfficialAuditPlanSection(
            divisionCode = "DIV1_MAIN",
            titleAmharic = "ክፍል ፩ : የኦዲትና ኢንስፔክሽን ዋና ክፍል ተግባራት",
            subtotalPoints = 97,
            subtotalManpower = 35,
            subtotalTaskLabel = "13 ተግባራት",
            rows = listOf(
                OfficialAuditPlanRow(
                    code = "1.1",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "የፋይናንስና ንብረት ቁጥጥር",
                    detailedActivity = "የግቢ ጉባኤ አጠቃላይ ገንዘብ ከማዕከል እና ከግቢ ጉባኤ ሥራ አስፈፃሚ በተመረጡ ተወካዮች በተከፈተ ጣምራ የሂሳብ መዝገብ መቀመጡን ማረጋገጥ",
                    expectedOutcome = "ለቁጥጥር ምቹ መሆንና የወጪ ብክነት መቀነስ",
                    unit = "በጊዜ",
                    activityPoint = 8,
                    annualTargetLabel = "2",
                    annualTargetNumeric = 2.0,
                    weightPercentLabel = "8.2%",
                    schedule = AuditPlanMonthlySchedule(meskerem = 1, megabit = 1),
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 3,
                    inputsOrResource = "ከሂሳብ ክፍሉ መረጃ መቀበል",
                    remarks = "ከሂሳብ ክፍሉ መረጃ መቀበል"
                ),
                OfficialAuditPlanRow(
                    code = "1.2",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "አመራርና አስተዳደር",
                    detailedActivity = "የክፍሉን አገልግሎት በበላይነት መምራትና ማስተባበር",
                    expectedOutcome = "የክፍሉን ንዑሳን ማጠናከር",
                    unit = "በመቶኛ",
                    activityPoint = 10,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "10.3%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 3,
                    inputsOrResource = "የአመራር መረጃ",
                    remarks = "አመራርና ክትትል"
                ),
                OfficialAuditPlanRow(
                    code = "1.3",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "የሪፖርት አቀራረብ",
                    detailedActivity = "አጠቃላይ የግቢ ጉባኤው ገቢና ወጪ ሰርቶ ሪፖርት ለጠቅላላ ጉባኤ ማቅረብ",
                    expectedOutcome = "ለአባላት ወጪና ገቢ ግልጽ ማድረግ",
                    unit = "በጊዜ",
                    activityPoint = 6,
                    annualTargetLabel = "2",
                    annualTargetNumeric = 2.0,
                    weightPercentLabel = "6.2%",
                    schedule = AuditPlanMonthlySchedule(tir = 1, sene = 1),
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 3,
                    inputsOrResource = "በፋይናንስ ንዑስ ክፍሉ አማካኝነት መረጃ መሰብሰብ",
                    remarks = "የመንፈቅ ዓመት ሪፖርት"
                ),
                OfficialAuditPlanRow(
                    code = "1.5",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "የበጀት ቁጥጥር",
                    detailedActivity = "የግ/ጉባኤውን የበጀት አጠቃቀም መቆጣጠር (የክፍላት ወርሐዊ የበጀት አጠቃቀም መቆጣጠር እንዲሁም ከዕቅድ ውጭ የሆኑ ወጭዎችን መለየትና መቆጣጠር)",
                    expectedOutcome = "የበጀት ብክነትን መቀነስ",
                    unit = "በጊዜ",
                    activityPoint = 8,
                    annualTargetLabel = "8",
                    annualTargetNumeric = 8.0,
                    weightPercentLabel = "8.2%",
                    schedule = EIGHT_ACTIVE_MONTHS_1,
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 3,
                    inputsOrResource = "የበጀት ዕቅድና የወጭ ደረሰኝ",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "1.6",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "የገቢ ቁጥጥር",
                    detailedActivity = "በተለያየ መንገድ የሚሰበሰብ ገንዘብ ወደ አሰራር እንዲገባ ማድረግ፤ የገንዘብ ማሰባሰቢያ ሁኔታና ቦታ መወሰን (ከፋሲካ፣ ከገና፣ ከቅፅ፣ ከዳቦ፣ ሞንታርቦና ወንበር ኪራይ)",
                    expectedOutcome = "ከአሰራር ውጪ ያለ የገንዘብ እንቅስቃሴ መቀነስ",
                    unit = "በጊዜ",
                    activityPoint = 8,
                    annualTargetLabel = "8",
                    annualTargetNumeric = 8.0,
                    weightPercentLabel = "8.2%",
                    schedule = EIGHT_ACTIVE_MONTHS_1,
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 3,
                    inputsOrResource = "የስራ አስፈፃሚ ውሳኔና የክፍላት እቅድ",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "1.7",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "የዕቅድ ዝግጅት",
                    detailedActivity = "የ2020 ዓ.ም የሥራና የበጀት ዕቅድ ማዘጋጀት",
                    expectedOutcome = "ቀድሞ ዕቅድ ማዘጋጀትና ማጽደቅ",
                    unit = "በዙር",
                    activityPoint = 6,
                    annualTargetLabel = "1",
                    annualTargetNumeric = 1.0,
                    weightPercentLabel = "6.2%",
                    schedule = AuditPlanMonthlySchedule(sene = 1),
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 4,
                    inputsOrResource = "የዕቅድ መረጃ",
                    remarks = "አዘጋጅቶ መጨረስ"
                ),
                OfficialAuditPlanRow(
                    code = "1.8",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "የክፍላት ድጋፍና ክትትል",
                    detailedActivity = "ስብሰባዎችን መቆጣጠር፣ ቅኝት ማድረግ፣ ውጤቱን መገምገም፣ በጽሁፍ ማድረስ፣ የክፍላት እና ንዑሳን ክፍላት በትክክል መዋቀራቸውን እና አገልግሎት እየሰጡ መሆናቸውን መከታተል፣ የተለያዩ ክፍላት እቅዳቸውን ተግባራዊ እንዲያደርጉ ማስቻል፤ ክፍተት የሚያሳዩ ክፍላት፤ አባላት ማስተካከያ ርምጃ መውሰድ",
                    expectedOutcome = "የክፍላት እቅድ አፈፃፀም ውጤታማ ማድረግ",
                    unit = "በመቶኛ",
                    activityPoint = 8,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "8.2%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 3,
                    inputsOrResource = "የሰው ኃይል",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "1.10",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "የፋይናንስ ቁጥጥር",
                    detailedActivity = "ወጪዎች በዕቅዳቸው ወይም በቃለ ጉባኤ መሰረት መሆናቸውን መከታተል",
                    expectedOutcome = "ብክነትና ያላግባብ የሚወጣ ወጪ መቀነስ",
                    unit = "በጊዜ",
                    activityPoint = 8,
                    annualTargetLabel = "8",
                    annualTargetNumeric = 8.0,
                    weightPercentLabel = "8.2%",
                    schedule = EIGHT_ACTIVE_MONTHS_1,
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "የክፍላት አጀንዳ",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "1.11",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "ግንኙነትና ትስስር",
                    detailedActivity = "ከማዕከሉ አቻ ክፍል ጋራ መወያየትና ልምድ መለዋወጥ",
                    expectedOutcome = "ስራዎች በአግባቡ እየተሰሩ መሆናቸውን ማረጋገጥ",
                    unit = "በጊዜ",
                    activityPoint = 8,
                    annualTargetLabel = "2",
                    annualTargetNumeric = 2.0,
                    weightPercentLabel = "8.2%",
                    schedule = AuditPlanMonthlySchedule(hidar = 1, ginbot = 1),
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 3,
                    inputsOrResource = "የውይይት ሰነድ",
                    remarks = "ልምድ ልውውጥ"
                ),
                OfficialAuditPlanRow(
                    code = "1.12",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "ስለ ተቋማዊ አገልግሎት",
                    detailedActivity = "ስለ ተቋማዊ አገልግሎት ለሥራ አስፈጻሚዎች ስልጠናዎችን ማሰጠት",
                    expectedOutcome = "ግልጽነት ያለው አሠራር መኖር",
                    unit = "በጊዜ",
                    activityPoint = 6,
                    annualTargetLabel = "1",
                    annualTargetNumeric = 1.0,
                    weightPercentLabel = "6.2%",
                    schedule = AuditPlanMonthlySchedule(tikimt = 1),
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "የማእክል ሰዎች",
                    remarks = "ተቋማዊ አገልግሎት"
                ),
                OfficialAuditPlanRow(
                    code = "1.13",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "መመሪያና ደንብ",
                    detailedActivity = "የግቢ ጉባኤው አገልግሎት በማኅበሩ የአገልግሎት መዋቅር መመሪያና ደንብ መሰረት እየተከናወነ መሆኑን እና የግቢ ጉባኤውን ሁለንተናዊ ተቋማዊ ደኅንነት የሚፈታተኑ ክስተቶች ሲያጋጥሙ በአስቸኳይ ለማእከሉ ሪፖርት ማድረግ፤ የመፍትሄ አቅጣጫዎችን መጠቆም",
                    expectedOutcome = "የግቢ ጉባኤውን ደኅንነት መጠበቅ",
                    unit = "በመቶኛ",
                    activityPoint = 8,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "8.2%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 1,
                    inputsOrResource = "ደንብ መከተል",
                    remarks = "ስርአት መከበር"
                ),
                OfficialAuditPlanRow(
                    code = "1.14",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "የሥራ አስፈጻሚ ሳምንታዊ ስብሰባ",
                    detailedActivity = "የሥራ አስፈጻሚ ሳምንታዊ ስብሰባ ላይ መገኘት፤ማገዝ፤አቅጣጫ መስጠት እንዲሁም ግቢ ጉባኤን የሚመለከቱ ልዩ ልዩ ደንብና መመሪያዎችን ለሥራ አስፈጻሚ አባላት ተደራሽ ማድረግ፤ግንዛቤ ማሰጠት",
                    expectedOutcome = "የሥራ አስፈጻሚ የማስፈጻም አቅምን መሳደግ",
                    unit = "በመቶኛ",
                    activityPoint = 8,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "8.2%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "በስብሰባ መገኘት",
                    remarks = "ማገዝ"
                ),
                OfficialAuditPlanRow(
                    code = "1.15",
                    divisionCode = "DIV1_MAIN",
                    majorActivity = "ቅንጅታዊ አሰራር",
                    detailedActivity = "ክፍላት በመቀናጀትና በመደጋገፍ አገልግሎታቸውን እንዲፈፅሙ ማድረግ",
                    expectedOutcome = "የአገልጋዮችን ፍቅርና አንድነት ማሳደግ",
                    unit = "በመቶኛ",
                    activityPoint = 5,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "5.2%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ዋና ክፍል",
                    budgetBirr = 0.0,
                    manpowerCount = 3,
                    inputsOrResource = "የሰው ኃይል",
                    remarks = "ዓመቱን ሙሉ"
                )
            )
        ),
        OfficialAuditPlanSection(
            divisionCode = "DIV2_OPERATIONAL",
            titleAmharic = "ክፍል ፪ : የክዋኔ ኦዲት ንኡስ ክፍል ተግባራት",
            subtotalPoints = 82,
            subtotalManpower = 20,
            subtotalTaskLabel = "10 ተግባራት",
            rows = listOf(
                OfficialAuditPlanRow(
                    code = "2.1",
                    divisionCode = "DIV2_OPERATIONAL",
                    majorActivity = "የዕቅድ አፈፃፀም ክትትል",
                    detailedActivity = "ክፍላቶች በእቅዳቸው መሠረት ስራቸውን እየሰሩ መሆኑን መከታተል",
                    expectedOutcome = "እቅዳቸው በአግባቡ መፈፀም",
                    unit = "በመቶኛ",
                    activityPoint = 9,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "11.0%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ክዋኔ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "እቅዱን ማወቅና መረጃ በመሰብሰብ",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "2.2",
                    divisionCode = "DIV2_OPERATIONAL",
                    majorActivity = "የደንብና መመሪያ ተገዥነት",
                    detailedActivity = "የግቢ ጉባኤው አገልግሎት በማህበሩ መመሪያና ደንብ መሆኑን መከታተል",
                    expectedOutcome = "ብልሹ አሰራር ማስቀረትና ስርዓት ማስጠበቅ",
                    unit = "በመቶኛ",
                    activityPoint = 7,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "8.5%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ክዋኔ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "የማህበሩ መመሪያና ደንብ በመደገፍ",
                    remarks = "መመሪያና ደንብ ማስፈጸም"
                ),
                OfficialAuditPlanRow(
                    code = "2.3",
                    divisionCode = "DIV2_OPERATIONAL",
                    majorActivity = "የድርጊት መርሃ ግብር ድጋፍ",
                    detailedActivity = "ክፍላቶች አክሽን ፕላን እንዲያዘጋጁ ማድረግና ማስተባበር",
                    expectedOutcome = "የስራ አፈጻጸማቸውን ማወቅና መገምገም",
                    unit = "በዙር",
                    activityPoint = 10,
                    annualTargetLabel = "10",
                    annualTargetNumeric = 10.0,
                    weightPercentLabel = "12.2%",
                    schedule = AuditPlanMonthlySchedule(
                        meskerem = 1, tikimt = 1, hidar = 1,
                        tahsas = 1, tir = 1, yekatit = 1,
                        megabit = 1, miazia = 1, ginbot = 1,
                        sene = 1, hamle = 0, nehase = 0
                    ),
                    executingUnit = "ክዋኔ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "አክሽን ፕላን ቅፅ",
                    remarks = "ወርሃዊ ክትትል"
                ),
                OfficialAuditPlanRow(
                    code = "2.4",
                    divisionCode = "DIV2_OPERATIONAL",
                    majorActivity = "የጥያቄዎች ማስተላለፍና መፍትሄ",
                    detailedActivity = "በክፍላት የሚነሱ ጥያቄዎች ለስራ አስፈፃሚ እንዲደርሱ ማድረግና መፍትሄ ማመቻቸት",
                    expectedOutcome = "ጥያቄያቸውን ለሚመለከተው ክፍል አቅርቦ መፍትሄ መስጠት",
                    unit = "በመቶኛ",
                    activityPoint = 10,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "12.2%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ክዋኔ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "በክፍላት ስብሰባ መገኘት",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "2.5",
                    divisionCode = "DIV2_OPERATIONAL",
                    majorActivity = "የስራዎች አፈፃፀም ቁጥጥር",
                    detailedActivity = "የግቢ ጉባኤ ስራዎች በታቀደላቸው መሠረት መከናወናቸውን መቆጣጠር",
                    expectedOutcome = "ክፍላቶች እቅዳቸውን እንዲያሳኩ ማድረግ",
                    unit = "በመቶኛ",
                    activityPoint = 9,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "11.0%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ክዋኔ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "ከእቅድ ክትትል ክፍል ጋር አብሮ በመሆን",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "2.6",
                    divisionCode = "DIV2_OPERATIONAL",
                    majorActivity = "የስብሰባ ክትትል",
                    detailedActivity = "የአገልግሎት ክፍሎች ስብሰባ ማድረጋቸውን መከታተልና መገምገም",
                    expectedOutcome = "ተገቢውን የስራ ድርሻ መስጠትና መከታተል",
                    unit = "በመቶኛ",
                    activityPoint = 7,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "8.5%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ክዋኔ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "በየክፍላቱ አባላት በመመደብ",
                    remarks = "ስብሰባዎች"
                ),
                OfficialAuditPlanRow(
                    code = "2.7",
                    divisionCode = "DIV2_OPERATIONAL",
                    majorActivity = "የቅጾች ቁጥጥር",
                    detailedActivity = "በግቢ ጉባኤ ስም የሚዞሩ የትኛውም አይነት ቅፅ መቆጣጠር",
                    expectedOutcome = "አስፈላጊውን መረጃ በአግባቡ ማግኘት",
                    unit = "በዙር",
                    activityPoint = 5,
                    annualTargetLabel = "2",
                    annualTargetNumeric = 2.0,
                    weightPercentLabel = "6.1%",
                    schedule = AuditPlanMonthlySchedule(tahsas = 1, miazia = 1),
                    executingUnit = "ክዋኔ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "ቅጽ ከመበተናቸው በፊት መረጃ ማጠናከር",
                    remarks = "ቁጥጥር"
                ),
                OfficialAuditPlanRow(
                    code = "2.8",
                    divisionCode = "DIV2_OPERATIONAL",
                    majorActivity = "የዕቅድ ውጤታማነት",
                    detailedActivity = "የክፍላት እቅድ አፈፃፀም ውጤታማ ማድረግና አለመግባባቶችን መፍታት",
                    expectedOutcome = "የግቢ ጉባኤውን ተልዕኮና ዓላማ ማሳካት",
                    unit = "በመቶኛ",
                    activityPoint = 7,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "8.5%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ክዋኔ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "የእቅድ መረጃ",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "2.9",
                    divisionCode = "DIV2_OPERATIONAL",
                    majorActivity = "የመርሐ ግብር ቁጥጥር",
                    detailedActivity = "በግቢ ጉባኤ የሚደረጉ መርሐ ግብራቶች መቆጣጠር (የንስሐ አባት፣ስልጠና፣ የመሀረነ አብ ጸሎትና ስብሰባዎች)",
                    expectedOutcome = "የሰዓት ብክነትን መቆጣጠርና መቀነስ",
                    unit = "በመቶኛ",
                    activityPoint = 9,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "11.0%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ክዋኔ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "የሚደረጉ መርሐ ግብሮች ቀድሞ በማወቅ",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "2.10",
                    divisionCode = "DIV2_OPERATIONAL",
                    majorActivity = "የመደበኛ ስብሰባ ቁጥጥር",
                    detailedActivity = "የግቢ ጉባኤ የአገልግሎት ክፍሎች መደበኛ ስብሰባ (በወር) መደረጋቸውን መቆጣጠር",
                    expectedOutcome = "ክፍላት በእቅዳቸው መሰረት እንዲሄዱ ማድረግ",
                    unit = "በጊዜ",
                    activityPoint = 9,
                    annualTargetLabel = "8",
                    annualTargetNumeric = 8.0,
                    weightPercentLabel = "11.0%",
                    schedule = EIGHT_ACTIVE_MONTHS_1,
                    executingUnit = "ክዋኔ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "አባላት በመመደብ መረጃ መሰብሰብ",
                    remarks = "በየወር"
                )
            )
        ),
        OfficialAuditPlanSection(
            divisionCode = "DIV3_FINANCE",
            titleAmharic = "ክፍል ፫ : የፋይናንስ ንኡስ ክፍል ተግባራት",
            subtotalPoints = 72,
            subtotalManpower = 18,
            subtotalTaskLabel = "9 ተግባራት",
            rows = listOf(
                OfficialAuditPlanRow(
                    code = "3.1",
                    divisionCode = "DIV3_FINANCE",
                    majorActivity = "የወጪና ገቢ ቁጥጥር",
                    detailedActivity = "የግቢ ጉባኤው አጠቃላይ የወጪና ገቢ ሂሳብ እንቅስቃሴ ይቆጠራል",
                    expectedOutcome = "ያለ አግባብ የሚወጡ ወጪዎችን መቀነስ",
                    unit = "በጊዜ",
                    activityPoint = 10,
                    annualTargetLabel = "10",
                    annualTargetNumeric = 10.0,
                    weightPercentLabel = "13.9%",
                    schedule = EIGHT_ACTIVE_MONTHS_1,
                    executingUnit = "ፋይናንስ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "ከክፍላት ጋር መረጃ መሰብሰብ",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "3.2",
                    divisionCode = "DIV3_FINANCE",
                    majorActivity = "የወጪ ማወራረድ ቁጥጥር",
                    detailedActivity = "የተጠየቁ ወጪዎች መወራረዳቸውን ማረጋገጥ",
                    expectedOutcome = "ስራ ላይ ያልዋሉ ወጪዎች ተመላሽና ገቢ እንዲደረጉ ማድረግ",
                    unit = "በጊዜ",
                    activityPoint = 10,
                    annualTargetLabel = "10",
                    annualTargetNumeric = 10.0,
                    weightPercentLabel = "13.9%",
                    schedule = EIGHT_ACTIVE_MONTHS_1,
                    executingUnit = "ፋይናንስ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "ከንብረት ክፍል መረጃ መቀበል",
                    remarks = "ማወራረጃ ረፖርት"
                ),
                OfficialAuditPlanRow(
                    code = "3.3",
                    divisionCode = "DIV3_FINANCE",
                    majorActivity = "የፋይናንስ ሪፖርት",
                    detailedActivity = "ለጠቅላላ ጉባኤ የሚቀርብ የመንፈቅ አመት ሪፖርት ማቅረብ",
                    expectedOutcome = "ለአባላት ትክክለኛ መረጃ መስጠት",
                    unit = "በጊዜ",
                    activityPoint = 8,
                    annualTargetLabel = "2",
                    annualTargetNumeric = 2.0,
                    weightPercentLabel = "11.1%",
                    schedule = AuditPlanMonthlySchedule(tir = 1, sene = 1),
                    executingUnit = "ፋይናንስ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "ከክፍላት የወጪና ገቢ መረጃ መቀበል",
                    remarks = "መንፈቅ ሪፖርት"
                ),
                OfficialAuditPlanRow(
                    code = "3.4",
                    divisionCode = "DIV3_FINANCE",
                    majorActivity = "የንብረት ቆጠራ",
                    detailedActivity = "የግቢ ጉባኤ ንብረቶች በየሲሶ አመት ይቆተራሉ",
                    expectedOutcome = "ንብረቶች ያሉበትን ትክክለኛ ሁኔታ ማወቅ",
                    unit = "በጊዜ",
                    activityPoint = 8,
                    annualTargetLabel = "3",
                    annualTargetNumeric = 3.0,
                    weightPercentLabel = "11.1%",
                    schedule = AuditPlanMonthlySchedule(hidar = 1, yekatit = 1, ginbot = 1),
                    executingUnit = "ፋይናንስ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "ከክፍላት ጋር መረጃ በመውሰድ",
                    remarks = "በየሲሶ ዓመቱ"
                ),
                OfficialAuditPlanRow(
                    code = "3.5",
                    divisionCode = "DIV3_FINANCE",
                    majorActivity = "የንብረት አስተዳደር ቁጥጥር",
                    detailedActivity = "የግቢ ጉባኤ ንብረቶች አስፈላጊ መረጃ ተይዞና ተፈርሞ መሰጠቱን ማረጋገጥ",
                    expectedOutcome = "ንብረቶችን በአግባቡ ለመቆጣጠር",
                    unit = "በጊዜ",
                    activityPoint = 5,
                    annualTargetLabel = "2",
                    annualTargetNumeric = 2.0,
                    weightPercentLabel = "6.9%",
                    schedule = AuditPlanMonthlySchedule(tikimt = 1, megabit = 1),
                    executingUnit = "ፋይናንስ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "ቆጠራ ማድረግ",
                    remarks = "የንብረት ቁጥጥር"
                ),
                OfficialAuditPlanRow(
                    code = "3.6",
                    divisionCode = "DIV3_FINANCE",
                    majorActivity = "የፋይናንስ አሰራር ማዘመን",
                    detailedActivity = "የግቢ ጉባኤው የገንዘብም ሆነ የንብረት እንቅስቃሴ ዘመናዊ በሆነ መልኩ እንዲከናወን ማድረግ",
                    expectedOutcome = "ንብረቶችና ሂሳብን በቀላሉ ለመቆጣጠር",
                    unit = "በጊዜ",
                    activityPoint = 7,
                    annualTargetLabel = "1",
                    annualTargetNumeric = 1.0,
                    weightPercentLabel = "9.7%",
                    schedule = AuditPlanMonthlySchedule(hidar = 1),
                    executingUnit = "ፋይናንስ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "እውቀቱን ካላቸው አባላት ጋር በመተባበር",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "3.7",
                    divisionCode = "DIV3_FINANCE",
                    majorActivity = "የገቢና ወጪ ሰነድ ዝግጅት",
                    detailedActivity = "አጠቃላይ የግቢ ጉባኤው ገቢና ወጪ ሰርቶ ማዘጋጀት",
                    expectedOutcome = "የሂሳብ ብክነትና ጉድለት እንዳይኖር ማድረግ",
                    unit = "በመቶኛ",
                    activityPoint = 8,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "11.1%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ፋይናንስ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "የገቢና የወጪ እንቅስቃሴ መቆጣጠር",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "3.8",
                    divisionCode = "DIV3_FINANCE",
                    majorActivity = "የገቢ ማስገባት ቁጥጥር",
                    detailedActivity = "በተለያየ መንገድ የሚሰበሰብ ገንዘብ ወደ አሰራር እንዲገባ ማድረግ (ከፋሲካ፣ ከገና፣ ከቅፅ)",
                    expectedOutcome = "የገንዘብ ዝውውሮችን በቀላሉ መቆጣጠር",
                    unit = "በመቶኛ",
                    activityPoint = 9,
                    annualTargetLabel = "100%",
                    annualTargetNumeric = 100.0,
                    weightPercentLabel = "12.5%",
                    schedule = EVERY_MONTH_10,
                    executingUnit = "ፋይናንስ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "በግቢ ጉባኤው ስም የሚዞሩ ቅጾች",
                    remarks = "ዓመቱን ሙሉ"
                ),
                OfficialAuditPlanRow(
                    code = "3.9",
                    divisionCode = "DIV3_FINANCE",
                    majorActivity = "የወጪ ተገዥነት ክትትል",
                    detailedActivity = "ወጪዎች በእቅዳቸው ወይም በቃለ ጉባኤ መሰረት መሆናቸውን መከታተል",
                    expectedOutcome = "ብክነትና ያላግባብ የሚወጡ ወጪዎችን መቆጣጠር",
                    unit = "በጊዜ",
                    activityPoint = 7,
                    annualTargetLabel = "4",
                    annualTargetNumeric = 4.0,
                    weightPercentLabel = "9.7%",
                    schedule = AuditPlanMonthlySchedule(hidar = 1, tir = 1, megabit = 1, ginbot = 1),
                    executingUnit = "ፋይናንስ ኦዲት",
                    budgetBirr = 0.0,
                    manpowerCount = 2,
                    inputsOrResource = "የክፍላት አጀንዳ",
                    remarks = "ዓመቱን ሙሉ"
                )
            )
        )
    )

    val allRows: List<OfficialAuditPlanRow> by lazy {
        sections.flatMap { it.rows }
    }

    val monthlyColumnTotals: AuditPlanMonthlySchedule = AuditPlanMonthlySchedule(
        meskerem = 16, tikimt = 23, hidar = 25,
        tahsas = 22, tir = 24, yekatit = 16,
        megabit = 24, miazia = 22, ginbot = 24,
        sene = 24, hamle = 0, nehase = 0
    )

    fun toStrategicPlanTasks(creatorUid: String): List<StrategicPlanTask> =
        allRows.map { row ->
            StrategicPlanTask(
                id = "plan_${row.code.replace('.', '_')}",
                divisionCode = row.divisionCode,
                taskCode = row.code,
                departmentId = "dept_audit",
                titleAmharic = "${row.majorActivity} — ${row.detailedActivity}",
                kpiMetric = row.unit,
                weightPoints = row.activityPoint.toDouble(),
                targetCount = row.annualTargetNumeric,
                status = "not_started",
                notes = "",
                createdBy = creatorUid
            )
        }
}
