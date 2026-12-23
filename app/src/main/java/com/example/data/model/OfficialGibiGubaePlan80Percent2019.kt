package com.example.data.model

/**
 * Exact verbatim representation of Section 10 ("10. ኦዲትና ኢንስፔክሽን አገልግሎት ክፍል ዕቅድ")
 * from the official 2019 ዓ.ም Main Gibi Gubae 80% Strategic Plan PDF:
 * `የ2019_ዓ_ም_ዋና_ግቢ_ጉባኤ_ስልታዊ_እቅድ_Final (1).pdf` (pages 33–34 & 52–53).
 *
 * Used strictly for Section ሀ) ዋና ተግባራት - 80% ክብደት in 3.4 Quarterly Report (Q1–Q4),
 * placed strictly according to each row's planned quarterly columns (1ኛ–4ኛ ሩብ ዓመት).
 */
data class Official80PercentPlanRow(
    val code: String,
    val majorNo: String,
    val majorActivity: String,
    val detailedActivity: String,
    val expectedOutcome: String,
    val unit: String,
    val annualTargetLabel: String,
    val q1Target: Double,
    val q2Target: Double,
    val q3Target: Double,
    val q4Target: Double,
    val executingUnit: String,
    val budgetHours: Int,
    val budgetBirr: Double,
    val manpowerCount: Int,
    val remarks: String = ""
) {
    val isPercentUnit: Boolean get() = unit.trim() == "መቶኛ" || unit.trim() == "በመቶኛ"

    fun quarterTarget(quarterCode: String): Double = when (quarterCode) {
        "Q1" -> q1Target
        "Q2" -> q2Target
        "Q3" -> q3Target
        "Q4" -> q4Target
        else -> 0.0
    }

    fun hasPlannedWorkInQuarter(quarterCode: String): Boolean = quarterTarget(quarterCode) > 0.0

    fun ytdTarget(quarterCode: String): Double {
        val qs = when (quarterCode) {
            "Q1" -> listOf(q1Target)
            "Q2" -> listOf(q1Target, q2Target)
            "Q3" -> listOf(q1Target, q2Target, q3Target)
            "Q4" -> listOf(q1Target, q2Target, q3Target, q4Target)
            else -> listOf(q1Target)
        }
        return if (isPercentUnit) {
            // In the official 80% PDF each active quarter is 100% (never cumulative 200/300/400%).
            if (qs.any { it > 0.0 }) 100.0 else 0.0
        } else {
            qs.sum()
        }
    }
}

object OfficialGibiGubaePlan80Percent2019 {
    const val SOURCE_FILE_TITLE = "የ2019 ዓ.ም ዋና ግቢ ጉባኤ ስልታዊ እቅድ (80% — ክፍል 10)"
    const val SECTION_TITLE = "10. ኦዲትና ኢንስፔክሽን አገልግሎት ክፍል ዕቅድ"
    const val FISCAL_YEAR = "2019 ዓ.ም"

    private const val MAJOR_1 =
        "የግቢ ጉባኤው ወጭዎች እና ገቢዎች በግቢ ጉባኤያት የገንዘብና ንብረት አጠቃቀም ሰነድ መሰረት መወራረዳቸውን መከታተል"
    private const val MAJOR_2 =
        "የግቢ ጉባኤውን የአገልግሎት ክፍሎችን ማገዝ፤መገምገም፤መከታተል"
    private const val MAJOR_3 =
        "የስራ አስፈጻሚ፤ የክፍላት እና ልዩ ልዩ ኮሚቴዎችና ግብረ ኃይል ስብሰባ በሁሉም በኩል ውጤታማ እንዲሆን አስፈላጊውን አቅጣጫና ድጋፍ ማድረግ"
    private const val MAJOR_4 =
        "የግቢ ጉባኤው አገልግሎት በማኅበሩ መመሪያና ደንብ የአገልግሎት መዋቅር መመሪያ መሰረት እየተከናወነ መሆኑን መቆጣጠር"
    private const val EXEC_UNIT = "ኦዲትና ኢ/ክፍል"

    /**
     * Exact 13 rows from Section 10 (pages 33–34 left columns + pages 52–53 right columns).
     * Note: Row 1.1 is planned ONLY in Q1 (`1ኛ ሩብ ዓመት = 1`). All other 12 rows span Q1–Q4.
     */
    val rows: List<Official80PercentPlanRow> = listOf(
        Official80PercentPlanRow(
            code = "1.1",
            majorNo = "1",
            majorActivity = MAJOR_1,
            detailedActivity = "ስለ ተቋማዊ አገልግሎት ለሥራ አስፈጻሚዎች ስልጠናዎችን መስጠት",
            expectedOutcome = "ግልጽነት ያለው የሒሳብ አሠራር",
            unit = "ጊዜ",
            annualTargetLabel = "1",
            q1Target = 1.0,
            q2Target = 0.0,
            q3Target = 0.0,
            q4Target = 0.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 4,
            budgetBirr = 0.0,
            manpowerCount = 2
        ),
        Official80PercentPlanRow(
            code = "1.2",
            majorNo = "1",
            majorActivity = MAJOR_1,
            detailedActivity = "በየ ሩብ ዓመቱ የግቢ ጉባኤውን ገቢ እና ወጪ ኦዲት ማድረግና ለማዕከሉ ማሳወቅ",
            expectedOutcome = "ግልጽነት ያለው የሒሳብ አሠራር",
            unit = "ጊዜ",
            annualTargetLabel = "4",
            q1Target = 1.0,
            q2Target = 1.0,
            q3Target = 1.0,
            q4Target = 1.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 15,
            budgetBirr = 0.0,
            manpowerCount = 3
        ),
        Official80PercentPlanRow(
            code = "1.3",
            majorNo = "1",
            majorActivity = MAJOR_1,
            detailedActivity = "እያንዳንዱ ወጪ እና ገቢ በማኅበሩ የሒሳብ አሠራር ደንብ እና መመሪያ ብቻ መከናወኑን መከታተል",
            expectedOutcome = "ተቋማዊ አሠራርን ጠብቆ ማስኬድ",
            unit = "መቶኛ",
            annualTargetLabel = "100",
            q1Target = 100.0,
            q2Target = 100.0,
            q3Target = 100.0,
            q4Target = 100.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 8,
            budgetBirr = 0.0,
            manpowerCount = 2
        ),
        Official80PercentPlanRow(
            code = "2.1",
            majorNo = "2",
            majorActivity = MAJOR_2,
            detailedActivity = "የክፍላትን የዕቅድ አፈጻጸም በየሩብ ዓመቱ መቃኘት እና አስፈላጊውን ድጋፍ ማድረግ",
            expectedOutcome = "ወደ ተሻለ የዕቅድ አፈጻጸም ማሳደግ",
            unit = "ጊዜ",
            annualTargetLabel = "4",
            q1Target = 1.0,
            q2Target = 1.0,
            q3Target = 1.0,
            q4Target = 1.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 9,
            budgetBirr = 0.0,
            manpowerCount = 4
        ),
        Official80PercentPlanRow(
            code = "2.2",
            majorNo = "2",
            majorActivity = MAJOR_2,
            detailedActivity = "የክፍላት እና ንዑሳን ክፍላት በትክክል መዋቀራቸውን እና አገልግሎት እየሰጡ መሆናቸውን መከታተል",
            expectedOutcome = "ጠንካራ የንዑሳን ክፍላት አገልግሎት መፍጠር",
            unit = "መቶኛ",
            annualTargetLabel = "100",
            q1Target = 100.0,
            q2Target = 100.0,
            q3Target = 100.0,
            q4Target = 100.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 28,
            budgetBirr = 0.0,
            manpowerCount = 4
        ),
        Official80PercentPlanRow(
            code = "2.3",
            majorNo = "2",
            majorActivity = MAJOR_2,
            detailedActivity = "የተለያዩ ክፍተት የሚያሳዩ ክፍላት፤ አባላት ማስተካከያ ርምጃ መውሰድ",
            expectedOutcome = "ማስተካከያ የወሰዱ ክፍላት / አባላት",
            unit = "መቶኛ",
            annualTargetLabel = "100",
            q1Target = 100.0,
            q2Target = 100.0,
            q3Target = 100.0,
            q4Target = 100.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 5,
            budgetBirr = 0.0,
            manpowerCount = 3
        ),
        Official80PercentPlanRow(
            code = "3.1",
            majorNo = "3",
            majorActivity = MAJOR_3,
            detailedActivity = "የሥራ አስፈጻሚ ሳምንታዊ ስብሰባ ላይ መገኘት፤ማገዝ፤አቅጣጫ መስጠት",
            expectedOutcome = "የሥራ አስፈጻሚ የማስፈጻም አቅምን ማሳደግ",
            unit = "መቶኛ",
            annualTargetLabel = "100",
            q1Target = 100.0,
            q2Target = 100.0,
            q3Target = 100.0,
            q4Target = 100.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 28,
            budgetBirr = 0.0,
            manpowerCount = 3
        ),
        Official80PercentPlanRow(
            code = "3.2",
            majorNo = "3",
            majorActivity = MAJOR_3,
            detailedActivity = "የክፍላትን ሁለንተናዊ የስብሰባ ሂደት መከታተል፤መገምገም፤መደገፍ፤ማስተካከል",
            expectedOutcome = "የክፍላት የአገልግሎት አፈጻጸምን ማሳደግ",
            unit = "መቶኛ",
            annualTargetLabel = "100",
            q1Target = 100.0,
            q2Target = 100.0,
            q3Target = 100.0,
            q4Target = 100.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 28,
            budgetBirr = 0.0,
            manpowerCount = 3
        ),
        Official80PercentPlanRow(
            code = "3.3",
            majorNo = "3",
            majorActivity = MAJOR_3,
            detailedActivity = "የሥራ አስፈጻሚ አባላት በአካደሚክ ትምህርታቸውም ውጤታማ እንዲሆኑ ስልቶችን በመንደፍ ተግባራዊ ማድረግ",
            expectedOutcome = "በአካዳሚክ ውጤታቸው የላቁ አገልጋዮች",
            unit = "መቶኛ",
            annualTargetLabel = "100",
            q1Target = 100.0,
            q2Target = 100.0,
            q3Target = 100.0,
            q4Target = 100.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 6,
            budgetBirr = 0.0,
            manpowerCount = 2
        ),
        Official80PercentPlanRow(
            code = "3.4",
            majorNo = "3",
            majorActivity = MAJOR_3,
            detailedActivity = "ግቢ ጉባኤን የሚመለከቱ ልዩ ልዩ ደንብና መመሪያዎችን ለሥራ አስፈጻሚ አባላት ተደራሽ ማድረግ፤ግንዛቤ ማስጠት",
            expectedOutcome = "በድንብ እና መመሪያ መሠረት የሆነ አገልግሎት",
            unit = "መቶኛ",
            annualTargetLabel = "100",
            q1Target = 100.0,
            q2Target = 100.0,
            q3Target = 100.0,
            q4Target = 100.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 2,
            budgetBirr = 0.0,
            manpowerCount = 2
        ),
        Official80PercentPlanRow(
            code = "4.1",
            majorNo = "4",
            majorActivity = MAJOR_4,
            detailedActivity = "በግቢ ጉባኤው አገልግሎት ሊያጋጥሙ የሚችሉ ችግሮችን በቀላሉ ማለፍ የሚያስችል ቅድሚያ ትንበያ በመስራት የመፍትሔ አቅጣጫዎችን መጠቆም",
            expectedOutcome = "ችግሮችን በቀላሉ ማለፍ የሚያስችሉ የመፍትሔ አቅጣጫዎች",
            unit = "መቶኛ",
            annualTargetLabel = "100",
            q1Target = 100.0,
            q2Target = 100.0,
            q3Target = 100.0,
            q4Target = 100.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 2,
            budgetBirr = 0.0,
            manpowerCount = 4
        ),
        Official80PercentPlanRow(
            code = "4.2",
            majorNo = "4",
            majorActivity = MAJOR_4,
            detailedActivity = "በግቢ ውስጥ ኦርቶዶክሳውያን ላይ የሚደረጉ ማንኛውንም ቅሰጣዎች እየተከታተሉ ለሚመለከተው አካል ሪፖርት ማድረግ፤ የመፍትሄ አቅጣጫዎችን መጠቆም",
            expectedOutcome = "ኦርቶዶክሳውያንን ከተለያዩ ቅሰጣዎች መጠበቅ",
            unit = "መቶኛ",
            annualTargetLabel = "100",
            q1Target = 100.0,
            q2Target = 100.0,
            q3Target = 100.0,
            q4Target = 100.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 28,
            budgetBirr = 0.0,
            manpowerCount = 4
        ),
        Official80PercentPlanRow(
            code = "4.3",
            majorNo = "4",
            majorActivity = MAJOR_4,
            detailedActivity = "የግቢ ጉባኤውን ሁለንተናዊ ተቋማዊ ደኅንነት ክስተቶች ሲያጋጥሙ በአስቸኳይ ለማእከሉ ሪፖርት ማድረግ፤ የመፍትሄ አቅጣጫዎችን መጠቆም",
            expectedOutcome = "የግቢ ጉባኤውን ደኅንነት መጠበቅ",
            unit = "መቶኛ",
            annualTargetLabel = "100",
            q1Target = 100.0,
            q2Target = 100.0,
            q3Target = 100.0,
            q4Target = 100.0,
            executingUnit = EXEC_UNIT,
            budgetHours = 2,
            budgetBirr = 0.0,
            manpowerCount = 2
        )
    )
}
