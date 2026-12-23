package com.example.ui.components

import com.example.data.model.StrategicPlanTask
import com.example.data.quarterly.QuarterlyReportFormData
import java.util.Locale

data class LiveActualsChange(
    val rowId: String,
    val code: String,
    val title: String,
    val oldActual: String,
    val newActual: String,
    val oldYtd: String,
    val newYtd: String,
    val sourceNote: String,
    val isMainSection: Boolean = false
)

private fun formatExactCount(value: Double, isPercent: Boolean): String {
    val clean = if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
    return if (isPercent) "$clean%" else clean
}

private fun StrategicPlanTask.quarterValue(quarterCode: String): Double = when (quarterCode) {
    "Q1" -> q1Done
    "Q2" -> q2Done
    "Q3" -> q3Done
    "Q4" -> q4Done
    else -> 0.0
}

private fun StrategicPlanTask.cumulativeValueUpTo(quarterCode: String): Double = when (quarterCode) {
    "Q1" -> q1Done
    "Q2" -> q1Done + q2Done
    "Q3" -> q1Done + q2Done + q3Done
    "Q4" -> q1Done + q2Done + q3Done + q4Done
    else -> q1Done
}

/**
 * Strictly maps unambiguous live app records into matching 3.4 official form rows.
 * Never guesses, paraphrases, or mixes units — unmatched rows are left completely untouched.
 */
fun buildLiveActualsChanges(
    quarter: AuditQuarter,
    form: QuarterlyReportFormData,
    analysis: QuarterlyAuditAnalysis,
    strategicTasks: List<StrategicPlanTask>
): List<LiveActualsChange> {
    if (form.otherRows.isEmpty()) return emptyList()
    val tasksByCode = strategicTasks
        .filter { it.taskCode.isNotBlank() }
        .associateBy { it.taskCode.trim() }

    val distinctMonthsWithPlans = analysis.monthlyPlansInQuarter
        .map { it.monthAmharic.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .size

    return form.otherRows.mapNotNull { row ->
        val code = row.code.trim()
        val isPercentUnit = row.unit.trim() == "በመቶኛ" || row.unit.trim() == "መቶኛ"

        // 1. Direct exact task-code match from Strategic Plan records
        val matchedTask = tasksByCode[code]
        val taskQuarterDone = matchedTask?.quarterValue(quarter.code) ?: 0.0
        if (matchedTask != null && taskQuarterDone > 0.0) {
            val newActual = formatExactCount(taskQuarterDone, isPercentUnit)
            val ytdSum = matchedTask.cumulativeValueUpTo(quarter.code)
            val newYtd = if (quarter.code != "Q1" && ytdSum > 0.0) {
                formatExactCount(ytdSum, isPercentUnit)
            } else {
                row.ytdActual
            }
            return@mapNotNull if (newActual != row.thisQuarterActual || newYtd != row.ytdActual) {
                LiveActualsChange(
                    rowId = row.id,
                    code = code.ifBlank { "—" },
                    title = row.majorActivity.ifBlank { matchedTask.titleAmharic },
                    oldActual = row.thisQuarterActual,
                    newActual = newActual,
                    oldYtd = row.ytdActual,
                    newYtd = newYtd,
                    sourceNote = "የዓመቱ ዕቅድ መዝገብ (${matchedTask.taskCode})"
                )
            } else null
        }

        // 2. Unambiguous live operational record counts (strict unit match only; never invent %)
        if (isPercentUnit) return@mapNotNull null

        val mapped: Pair<Int, String>? = when (code) {
            "1.12" -> analysis.trainingsInQuarter.size.takeIf { it > 0 }?.let {
                it to "የስልጠና ሪፖርቶች (${analysis.trainingsInQuarter.size})"
            }
            "2.3" -> distinctMonthsWithPlans.takeIf { it > 0 }?.let {
                it to "ወርሐዊ የድርጊት ዕቅዶች ($distinctMonthsWithPlans ወራት)"
            }
            "2.10" -> analysis.inspectionsInQuarter.size.takeIf { it > 0 }?.let {
                it to "የስብሰባ ኢንስፔክሽን ቅጾች (${analysis.inspectionsInQuarter.size})"
            }
            "3.1", "3.2" -> analysis.summariesInQuarter.size.takeIf { it > 0 }?.let {
                it to "ወርሐዊ ማጠቃለያ ሪፖርቶች (${analysis.summariesInQuarter.size})"
            }
            else -> null
        }

        mapped?.let { (count, source) ->
            val newActual = count.toString()
            if (newActual != row.thisQuarterActual) {
                LiveActualsChange(
                    rowId = row.id,
                    code = code.ifBlank { "—" },
                    title = row.majorActivity.ifBlank { "—" },
                    oldActual = row.thisQuarterActual,
                    newActual = newActual,
                    oldYtd = row.ytdActual,
                    newYtd = row.ytdActual,
                    sourceNote = source
                )
            } else null
        }
    }
}
