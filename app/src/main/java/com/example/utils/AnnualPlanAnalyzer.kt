package com.example.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.DepartmentAnnualDocument
import com.example.data.model.ExecutiveOfficeIds
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.zip.Inflater
import java.util.zip.ZipInputStream

enum class ScheduledWorkDueState {
    COMPLETED,
    OVERDUE,
    DUE_NOW,
    UPCOMING,
    UNSCHEDULED
}

data class ScheduledPlanWorkItem(
    val id: String,
    val taskTitle: String,
    val scheduledTimeLabel: String,
    val ethiopianMonthNumber: Int = 0, // 1..13 for specific Ethiopian month; 0 for recurring/quarter/annual
    val dueDayOfMonth: Int = 25,
    val scheduleScope: String = "month", // "month", "quarter_1".."quarter_4", "monthly", "weekly", "annual"
    val status: String = "pending" // "pending", "in_progress", "completed"
)

data class AnalyzedAnnualDocument(
    val fileName: String,
    val rawText: String,
    val workDescription: String,
    val extractedPlan: String,
    val extractedBudget: String,
    val totalBudgetBirr: Double,
    val scheduledItems: List<ScheduledPlanWorkItem>,
    val scheduledTasksJson: String,
    val parsedAutomatically: Boolean
)

/**
 * Pure-Kotlin Annual Plan & Budget analyzer + Schedule & Department scoping utility:
 * 1. Extracts text from TXT, CSV, TSV, JSON, DOCX (`word/document.xml`), and text-based PDFs.
 * 2. Synthesizes a structured Department Work Description (`workDescription`) and separated Plan vs. Budget text.
 * 3. Extracts scheduled tasks tied to Ethiopian calendar months, quarters, or recurring cadences.
 * 4. Evaluates due/overdue state against EthiopianCalendarUtils.today() and matches Sira Asfetsami department assignment.
 */
object AnnualPlanAnalyzer {

    private data class MonthPattern(
        val monthNumber: Int,
        val canonicalAmharic: String,
        val aliases: List<String>
    )

    private val ethiopianMonthPatterns = listOf(
        MonthPattern(1, "መስከረም", listOf("መስከረም", "meskerem")),
        MonthPattern(2, "ጥቅምት", listOf("ጥቅምት", "tikimt", "tekemt", "tiqimt")),
        MonthPattern(3, "ኅዳር", listOf("ኅዳር", "ህዳር", "hidar")),
        MonthPattern(4, "ታኅሣሥ", listOf("ታኅሣሥ", "ታህሳስ", "ታኅሳስ", "tahsas")),
        MonthPattern(5, "ጥር", listOf("ጥር", "tir", "ter")),
        MonthPattern(6, "የካቲት", listOf("የካቲት", "yekatit")),
        MonthPattern(7, "መጋቢት", listOf("መጋቢት", "megabit")),
        MonthPattern(8, "ሚያዝያ", listOf("ሚያዝያ", "ሚያዚያ", "miazia", "miyazya")),
        MonthPattern(9, "ግንቦት", listOf("ግንቦት", "ginbot")),
        MonthPattern(10, "ሰኔ", listOf("ሰኔ", "sene")),
        MonthPattern(11, "ሐምሌ", listOf("ሐምሌ", "ሀምሌ", "hamle")),
        MonthPattern(12, "ነሐሴ", listOf("ነሐሴ", "ነሀሴ", "nehase")),
        MonthPattern(13, "ጳጉሜን", listOf("ጳጉሜን", "ጳጉሜ", "pagume", "pagumen"))
    )

    private val numberRegex = Regex("""(?<!\d)(\d{1,3}(?:,\d{3})+|\d+(?:\.\d+)?)(?!\d)""")
    private val dateNumericRegex = Regex("""\b(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?\b""")

    private val deptKeywordTable: Map<String, List<String>> = mapOf(
        "dept_education" to listOf("ትምህርት", "ሐዋርያዊ", "ስብከተ", "education", "apostolic"),
        "dept_bach_coord" to listOf("ባች", "መርሐ ግብራት", "መርሃ ግብር", "batch"),
        "dept_member_care" to listOf("አባላት", "እንክብካቤ", "ምክክር", "member", "care"),
        "dept_mezmur_art" to listOf("መዝሙር", "ሥነ ጥበባት", "ስነ ጥበብ", "mezmur", "art"),
        "dept_dev_income" to listOf("ልማት", "ገቢ", "income", "development"),
        "dept_finance_prop" to listOf("ሒሳብ", "ሂሳብ", "ንብረት", "ፋይናንስ", "finance", "property"),
        "dept_charity_abinet" to listOf("ሞያ", "ሙያ", "በጎ አድራጎት", "አብነት", "charity", "abinet"),
        "dept_media_pr" to listOf("ቋንቋዎች", "ልዩ ፍላጎቶች", "ሚዲያ", "language", "media"),
        "dept_planning_hr" to listOf("ዕቅድ", "እቅድ", "ክትትል", "ሪፖርትና መረጃ", "planning"),
        "dept_audit" to listOf("ኦዲት", "ኢንስፔክሽን", "audit", "inspection"),
        ExecutiveOfficeIds.SECRETARIAT_ID to listOf("ጽሕፈት ቤት", "ጽ/ቤት", "tsihefet", "secretariat")
    )

    private const val MAX_UPLOAD_READ_BYTES = 6 * 1024 * 1024 // 6 MB safe ceiling
    private const val MAX_EXTRACTED_CHARS = 180_000

    fun analyzeDocumentUri(context: Context, uri: Uri): AnalyzedAnnualDocument {
        val fileName = resolveDocumentDisplayName(context, uri)
        return try {
            val lowerName = fileName.lowercase(Locale.ROOT)
            val mime = runCatching { context.contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty() }
                .getOrDefault("")

            val rawBytes = readUriBoundedBytes(context, uri, MAX_UPLOAD_READ_BYTES)
            if (rawBytes.isEmpty()) {
                return emptyAnalyzedDocument(fileName)
            }

            val extractedRawText = when {
                lowerName.endsWith(".docx") || mime.contains("wordprocessingml") -> extractDocxText(rawBytes)
                lowerName.endsWith(".pdf") || mime == "application/pdf" -> extractPdfText(rawBytes)
                mime.startsWith("text/") ||
                    mime.contains("csv") ||
                    mime.contains("json") ||
                    lowerName.endsWith(".txt") ||
                    lowerName.endsWith(".csv") ||
                    lowerName.endsWith(".tsv") ||
                    lowerName.endsWith(".json") ->
                    rawBytes.toString(StandardCharsets.UTF_8).take(MAX_EXTRACTED_CHARS)
                else -> {
                    val utfCandidate = rawBytes.toString(StandardCharsets.UTF_8).take(MAX_EXTRACTED_CHARS)
                    if (isMostlyReadableText(utfCandidate)) utfCandidate else ""
                }
            }.take(MAX_EXTRACTED_CHARS)

            analyzeRawText(fileName = fileName, rawText = extractedRawText)
        } catch (_: Throwable) {
            // Never crash on OOM, StackOverflowError, corrupted ZIP/PDF, or revoked SAF URI
            emptyAnalyzedDocument(fileName)
        }
    }

    private fun readUriBoundedBytes(context: Context, uri: Uri, maxBytes: Int): ByteArray {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bos = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (total < maxBytes) {
                    val toRead = minOf(buf.size, maxBytes - total)
                    val read = input.read(buf, 0, toRead)
                    if (read <= 0) break
                    bos.write(buf, 0, read)
                    total += read
                }
                bos.toByteArray()
            } ?: ByteArray(0)
        } catch (_: Throwable) {
            ByteArray(0)
        }
    }

    fun analyzeRawText(fileName: String, rawText: String): AnalyzedAnnualDocument {
        val cleanText = rawText.replace("\uFEFF", "").trim()
        if (cleanText.isBlank()) {
            return emptyAnalyzedDocument(fileName)
        }

        val lowerName = fileName.lowercase(Locale.ROOT)
        if (lowerName.endsWith(".json") || cleanText.startsWith("{") || cleanText.startsWith("[")) {
            analyzeJsonText(fileName, cleanText)?.let { return it }
        }

        val lines = cleanText.lines()
            .map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.isNotBlank() }

        val planLines = mutableListOf<String>()
        val budgetLines = mutableListOf<String>()
        val descriptionLines = mutableListOf<String>()
        val scheduledItems = mutableListOf<ScheduledPlanWorkItem>()
        var runningBudgetTotal = 0.0
        var inDescriptionSection = false
        var activeMonthNumber = 0
        var activeMonthLabel = ""
        var activeScope = "annual"

        lines.forEach { rawLine ->
            val lowerLine = rawLine.lowercase(Locale.ROOT)

            // Detect standalone section headers
            val isDescriptionHeader = (
                lowerLine.contains("ዓላማ") ||
                    lowerLine.contains("የሥራ መግለጫ") ||
                    lowerLine.contains("የስራ መግለጫ") ||
                    lowerLine.contains("የክፍሉ ተግባር") ||
                    lowerLine.contains("መግለጫ") ||
                    lowerLine.contains("work description") ||
                    lowerLine.contains("objective") ||
                    lowerLine.contains("purpose")
                ) && rawLine.length <= 75
            if (isDescriptionHeader) {
                inDescriptionSection = true
            }

            // Detect standalone month/quarter context headers on short lines
            val detectedSchedule = detectScheduleFromText(rawLine)
            if (detectedSchedule != null && rawLine.length <= 36 && !rawLine.contains(",")) {
                activeMonthNumber = detectedSchedule.monthNumber
                activeMonthLabel = detectedSchedule.label
                activeScope = detectedSchedule.scope
            }

            val cols = when {
                ',' in rawLine -> rawLine.split(',').map { it.trim().trim('"') }
                '\t' in rawLine -> rawLine.split('\t').map { it.trim().trim('"') }
                ':' in rawLine && !rawLine.startsWith("http") -> {
                    val idx = rawLine.indexOf(':')
                    listOf(rawLine.substring(0, idx).trim(), rawLine.substring(idx + 1).trim())
                }
                else -> listOf(rawLine)
            }

            // Extract monetary budget amounts on the line without confusing day/year numbers (e.g. 2019, 1/2/2019)
            val lineWithoutDates = dateNumericRegex.replace(rawLine, " ")
            val colAmounts = cols.drop(1).mapNotNull { col ->
                val cleaned = col.replace(",", "")
                    .replace("ETB", "", ignoreCase = true)
                    .replace("ብር", "")
                    .trim()
                cleaned.toDoubleOrNull()?.takeIf { it > 0.0 }
            }.ifEmpty {
                if (rawLine.contains("ብር") || lowerLine.contains("etb") || lowerLine.contains("budget") || lowerLine.contains("በጀት")) {
                    numberRegex.findAll(lineWithoutDates)
                        .mapNotNull { it.value.replace(",", "").toDoubleOrNull() }
                        .filter { it >= 10.0 && it != 2018.0 && it != 2019.0 && it != 2020.0 }
                        .toList()
                } else {
                    emptyList()
                }
            }

            val amount = colAmounts.lastOrNull()
            val label = cols.firstOrNull { col ->
                val cleaned = col.replace(",", "").trim()
                cleaned.isNotBlank() && cleaned.toDoubleOrNull() == null
            }.orEmpty().ifBlank { rawLine }

            val isTableHeader = label.equals("item", ignoreCase = true) ||
                label.equals("activity", ignoreCase = true) ||
                label.equals("amount", ignoreCase = true) ||
                label.equals("budget", ignoreCase = true) ||
                label == "ተ.ቁ" ||
                label == "ዝርዝር"

            if (isTableHeader) return@forEach

            if (amount != null && amount > 0.0 && !lowerLine.startsWith("ጠቅላላ") && !lowerLine.startsWith("total")) {
                runningBudgetTotal += amount
                budgetLines.add("• $label: ${MediaAndExportUtils.formatBirr(amount)}")
            } else if (amount != null && amount > 0.0 && (lowerLine.startsWith("ጠቅላላ") || lowerLine.startsWith("total"))) {
                if (runningBudgetTotal <= 0.0) runningBudgetTotal = amount
                budgetLines.add("• $label: ${MediaAndExportUtils.formatBirr(amount)}")
            }

            if (!isDescriptionHeader) {
                val cleanedTaskTitle = cleanTaskLine(
                    if (cols.size >= 2 && amount == null && detectedSchedule == null) {
                        cols.joinToString(" — ")
                    } else {
                        label
                    }
                )
                if (cleanedTaskTitle.length >= 4) {
                    if (inDescriptionSection && descriptionLines.size < 6) {
                        descriptionLines.add(cleanedTaskTitle)
                    } else if (descriptionLines.size < 5 && !isPureBudgetLabel(cleanedTaskTitle)) {
                        descriptionLines.add(cleanedTaskTitle)
                    }

                    val effectiveSchedule = detectedSchedule ?: if (activeMonthNumber > 0 || activeScope != "annual") {
                        DetectedSchedule(
                            monthNumber = activeMonthNumber,
                            dueDayOfMonth = 25,
                            scope = activeScope,
                            label = activeMonthLabel
                        )
                    } else {
                        null
                    }

                    if (effectiveSchedule != null && scheduledItems.size < 45) {
                        val bulletPrefix = "[${effectiveSchedule.label}] "
                        planLines.add("• $bulletPrefix$cleanedTaskTitle")
                        scheduledItems.add(
                            ScheduledPlanWorkItem(
                                id = "plan_${scheduledItems.size + 1}_${UUID.randomUUID().toString().take(6)}",
                                taskTitle = cleanedTaskTitle.take(240),
                                scheduledTimeLabel = effectiveSchedule.label,
                                ethiopianMonthNumber = effectiveSchedule.monthNumber,
                                dueDayOfMonth = effectiveSchedule.dueDayOfMonth,
                                scheduleScope = effectiveSchedule.scope,
                                status = "pending"
                            )
                        )
                    } else {
                        planLines.add("• $cleanedTaskTitle")
                    }
                }
            }
        }

        val distinctPlanLines = planLines.distinct().take(40)
        val distinctBudgetLines = budgetLines.distinct().take(35)
        val synthesizedWorkDesc = buildWorkDescription(descriptionLines, distinctPlanLines)

        return AnalyzedAnnualDocument(
            fileName = fileName,
            rawText = cleanText,
            workDescription = synthesizedWorkDesc,
            extractedPlan = distinctPlanLines.joinToString("\n").ifBlank { cleanText.take(2000) },
            extractedBudget = distinctBudgetLines.joinToString("\n"),
            totalBudgetBirr = runningBudgetTotal,
            scheduledItems = scheduledItems.distinctBy { "${it.scheduledTimeLabel}|${it.taskTitle}" },
            scheduledTasksJson = serializeScheduledItems(
                scheduledItems.distinctBy { "${it.scheduledTimeLabel}|${it.taskTitle}" }
            ),
            parsedAutomatically = distinctPlanLines.isNotEmpty() || distinctBudgetLines.isNotEmpty()
        )
    }

    private fun analyzeJsonText(fileName: String, rawText: String): AnalyzedAnnualDocument? {
        return runCatching {
            val trimmed = rawText.trim()
            val planLines = mutableListOf<String>()
            val budgetLines = mutableListOf<String>()
            val descCandidates = mutableListOf<String>()
            val scheduled = mutableListOf<ScheduledPlanWorkItem>()
            var total = 0.0

            fun extractArray(arr: JSONArray) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("taskTitle")
                        .ifBlank { obj.optString("plan") }
                        .ifBlank { obj.optString("activity") }
                        .ifBlank { obj.optString("aim") }
                        .ifBlank { obj.optString("purpose") }
                        .ifBlank { obj.optString("title") }
                        .ifBlank { obj.optString("item") }
                        .ifBlank { obj.optString("name") }
                        .trim()
                    val scheduleHint = obj.optString("scheduledTimeLabel")
                        .ifBlank { obj.optString("month") }
                        .ifBlank { obj.optString("schedule") }
                        .ifBlank { obj.optString("quarter") }
                        .ifBlank { obj.optString("date") }
                        .trim()
                    val amt = listOf("amount", "budget", "allocatedBudget", "cost", "total")
                        .firstNotNullOfOrNull { key ->
                            if (obj.has(key)) obj.optDouble(key, -1.0).takeIf { it > 0.0 } else null
                        } ?: 0.0

                    if (title.isNotBlank()) {
                        if (descCandidates.size < 6) descCandidates.add(title)
                        val det = detectScheduleFromText("$scheduleHint $title")
                        if (det != null) {
                            planLines.add("• [${det.label}] $title")
                            scheduled.add(
                                ScheduledPlanWorkItem(
                                    id = "plan_${scheduled.size + 1}_${UUID.randomUUID().toString().take(6)}",
                                    taskTitle = title.take(240),
                                    scheduledTimeLabel = det.label,
                                    ethiopianMonthNumber = det.monthNumber,
                                    dueDayOfMonth = det.dueDayOfMonth,
                                    scheduleScope = det.scope,
                                    status = obj.optString("status").ifBlank { "pending" }
                                )
                            )
                        } else {
                            planLines.add("• $title")
                        }
                    }
                    if (amt > 0.0) {
                        total += amt
                        budgetLines.add(if (title.isNotBlank()) "• $title: ${MediaAndExportUtils.formatBirr(amt)}" else "• ${MediaAndExportUtils.formatBirr(amt)}")
                    }
                }
            }

            if (trimmed.startsWith("[")) {
                extractArray(JSONArray(trimmed))
            } else {
                val root = JSONObject(trimmed)
                val explicitDesc = root.optString("workDescription")
                    .ifBlank { root.optString("description") }
                    .ifBlank { root.optString("intendedAim") }
                    .ifBlank { root.optString("aim") }
                    .ifBlank { root.optString("purpose") }
                    .trim()
                if (explicitDesc.isNotBlank()) descCandidates.add(explicitDesc)
                val directPlan = root.optString("plan").ifBlank { root.optString("activities") }.trim()
                if (directPlan.isNotBlank()) planLines.add(directPlan)
                val arr = root.optJSONArray("schedule")
                    ?: root.optJSONArray("tasks")
                    ?: root.optJSONArray("items")
                    ?: root.optJSONArray("lines")
                    ?: root.optJSONArray("budgetItems")
                if (arr != null) extractArray(arr)
                if (total <= 0.0) {
                    total = listOf("allocatedBudget", "totalBudget", "budget", "amount", "total")
                        .firstNotNullOfOrNull { k ->
                            if (root.has(k)) root.optDouble(k, -1.0).takeIf { it > 0.0 } else null
                        } ?: 0.0
                }
            }

            val finalDesc = buildWorkDescription(descCandidates, planLines)
            AnalyzedAnnualDocument(
                fileName = fileName,
                rawText = trimmed,
                workDescription = finalDesc,
                extractedPlan = planLines.distinct().joinToString("\n"),
                extractedBudget = budgetLines.distinct().joinToString("\n"),
                totalBudgetBirr = total,
                scheduledItems = scheduled,
                scheduledTasksJson = serializeScheduledItems(scheduled),
                parsedAutomatically = total > 0.0 || planLines.isNotEmpty() || scheduled.isNotEmpty()
            )
        }.getOrNull()
    }

    private data class DetectedSchedule(
        val monthNumber: Int,
        val dueDayOfMonth: Int,
        val scope: String,
        val label: String
    )

    private fun detectScheduleFromText(text: String): DetectedSchedule? {
        val lower = text.lowercase(Locale.ROOT)

        // 1. Specific Ethiopian month match (plus optional day/year)
        for (mp in ethiopianMonthPatterns) {
            if (mp.aliases.any { alias -> lower.contains(alias) }) {
                val dayMatch = Regex("""(?:${mp.aliases.joinToString("|")})\s+(\d{1,2})\b""", RegexOption.IGNORE_CASE)
                    .find(text)
                val day = dayMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 30) ?: 25
                val label = if (dayMatch != null) "${mp.canonicalAmharic} $day" else mp.canonicalAmharic
                return DetectedSchedule(
                    monthNumber = mp.monthNumber,
                    dueDayOfMonth = day,
                    scope = "month",
                    label = label
                )
            }
        }

        // 2. Numeric Ethiopian calendar date format (DD/MM/YYYY)
        val numericMatch = dateNumericRegex.find(text)
        if (numericMatch != null) {
            val first = numericMatch.groupValues[1].toIntOrNull() ?: 0
            val second = numericMatch.groupValues[2].toIntOrNull() ?: 0
            val (day, month) = when {
                second in 1..13 && first in 1..30 -> first to second
                first in 1..13 && second in 1..30 -> second to first
                else -> 0 to 0
            }
            if (month in 1..13) {
                val monthName = ethiopianMonthPatterns.firstOrNull { it.monthNumber == month }?.canonicalAmharic ?: "ወር $month"
                return DetectedSchedule(
                    monthNumber = month,
                    dueDayOfMonth = day.coerceIn(1, 30),
                    scope = "month",
                    label = "$monthName $day"
                )
            }
        }

        // 3. Quarters
        return when {
            lower.contains("1ኛ ሩብ") || lower.contains("፩ኛ ሩብ") || lower.contains("q1") || lower.contains("first quarter") ->
                DetectedSchedule(0, 28, "quarter_1", "1ኛ ሩብ ዓመት (መስከረም–ኅዳር)")
            lower.contains("2ኛ ሩብ") || lower.contains("፪ኛ ሩብ") || lower.contains("q2") || lower.contains("second quarter") ->
                DetectedSchedule(0, 28, "quarter_2", "2ኛ ሩብ ዓመት (ታኅሣሥ–የካቲት)")
            lower.contains("3ኛ ሩብ") || lower.contains("፫ኛ ሩብ") || lower.contains("q3") || lower.contains("third quarter") ->
                DetectedSchedule(0, 28, "quarter_3", "3ኛ ሩብ ዓመት (መጋቢት–ግንቦት)")
            lower.contains("4ኛ ሩብ") || lower.contains("፬ኛ ሩብ") || lower.contains("q4") || lower.contains("fourth quarter") ->
                DetectedSchedule(0, 28, "quarter_4", "4ኛ ሩብ ዓመት (ሰኔ–ነሐሴ)")
            lower.contains("በየሳምንቱ") || lower.contains("ሳምንታዊ") || lower.contains("weekly") ->
                DetectedSchedule(0, 30, "weekly", "በየሳምንቱ")
            lower.contains("በየወሩ") || lower.contains("ወርሐዊ") || lower.contains("ወርሃዊ") || lower.contains("monthly") ->
                DetectedSchedule(0, 25, "monthly", "በየወሩ")
            else -> null
        }
    }

    private fun buildWorkDescription(
        descriptionCandidates: List<String>,
        planLines: List<String>
    ): String {
        val cleaned = (descriptionCandidates.ifEmpty {
            planLines.map { it.removePrefix("• ").replace(Regex("""^\[[^\]]+]\s*"""), "").trim() }
        })
            .map { it.trim() }
            .filter { it.length >= 5 }
            .distinct()
            .take(6)

        if (cleaned.isEmpty()) return ""
        return cleaned.joinToString(" • ").take(1500)
    }

    private fun cleanTaskLine(raw: String): String {
        return raw.trim()
            .removePrefix("•")
            .removePrefix("-")
            .removePrefix("*")
            .replace(Regex("""^\d+[.)]\s*"""), "")
            .trim()
    }

    private fun isPureBudgetLabel(line: String): Boolean {
        val stripped = line.replace(",", "").replace("ብር", "").replace("ETB", "", ignoreCase = true).trim()
        return stripped.toDoubleOrNull() != null
    }

    private fun escapeJsonString(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    fun serializeScheduledItems(items: List<ScheduledPlanWorkItem>): String {
        return items.take(60).joinToString(prefix = "[", postfix = "]", separator = ",") { item ->
            val id = escapeJsonString(item.id.ifBlank { UUID.randomUUID().toString().take(8) })
            val title = escapeJsonString(item.taskTitle.take(240))
            val timeLabel = escapeJsonString(item.scheduledTimeLabel.take(80))
            val scope = escapeJsonString(item.scheduleScope.ifBlank { "month" })
            val status = escapeJsonString(item.status.ifBlank { "pending" })
            """{"id":"$id","taskTitle":"$title","scheduledTimeLabel":"$timeLabel","ethiopianMonthNumber":${item.ethiopianMonthNumber},"dueDayOfMonth":${item.dueDayOfMonth},"scheduleScope":"$scope","status":"$status"}"""
        }
    }

    fun parseScheduledItems(json: String?): List<ScheduledPlanWorkItem> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val s = json.trim()
            if (!s.startsWith("[")) return@runCatching emptyList()
            var idx = 1
            val len = s.length

            fun skipWs() {
                while (idx < len && s[idx].isWhitespace()) idx++
            }

            fun readString(): String {
                if (idx >= len || s[idx] != '"') return ""
                idx++
                val sb = StringBuilder()
                while (idx < len) {
                    val c = s[idx++]
                    if (c == '"') return sb.toString()
                    if (c == '\\' && idx < len) {
                        when (val esc = s[idx++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> if (idx + 4 <= len) {
                                val hex = s.substring(idx, idx + 4)
                                hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                idx += 4
                            }
                            else -> sb.append(esc)
                        }
                    } else {
                        sb.append(c)
                    }
                }
                return sb.toString()
            }

            fun skipValue() {
                skipWs()
                if (idx >= len) return
                when (s[idx]) {
                    '"' -> readString()
                    '{' -> {
                        var depth = 0
                        while (idx < len) {
                            when (s[idx]) {
                                '"' -> readString()
                                '{' -> { depth++; idx++ }
                                '}' -> { depth--; idx++; if (depth <= 0) return }
                                else -> idx++
                            }
                        }
                    }
                    '[' -> {
                        var depth = 0
                        while (idx < len) {
                            when (s[idx]) {
                                '"' -> readString()
                                '[' -> { depth++; idx++ }
                                ']' -> { depth--; idx++; if (depth <= 0) return }
                                else -> idx++
                            }
                        }
                    }
                    else -> {
                        while (idx < len && s[idx] != ',' && s[idx] != '}' && s[idx] != ']') idx++
                    }
                }
            }

            val result = mutableListOf<ScheduledPlanWorkItem>()
            while (idx < len) {
                skipWs()
                if (idx >= len || s[idx] == ']') break
                if (s[idx] == ',') { idx++; continue }
                if (s[idx] != '{') { skipValue(); continue }
                idx++ // consume '{'
                val fields = mutableMapOf<String, String>()
                while (idx < len) {
                    skipWs()
                    if (idx >= len) break
                    if (s[idx] == '}') { idx++; break }
                    if (s[idx] == ',') { idx++; continue }
                    if (s[idx] != '"') { skipValue(); continue }
                    val key = readString()
                    skipWs()
                    if (idx < len && s[idx] == ':') idx++
                    skipWs()
                    if (idx < len && s[idx] == '"') {
                        fields[key] = readString()
                    } else {
                        val start = idx
                        while (idx < len && s[idx] != ',' && s[idx] != '}' && s[idx] != ']') idx++
                        fields[key] = s.substring(start, idx).trim()
                    }
                }
                val title = fields["taskTitle"]?.trim().orEmpty()
                if (title.isNotBlank()) {
                    val i = result.size
                    result.add(
                        ScheduledPlanWorkItem(
                            id = fields["id"]?.ifBlank { null } ?: "item_$i",
                            taskTitle = title,
                            scheduledTimeLabel = fields["scheduledTimeLabel"]?.ifBlank { null } ?: "ዓመታዊ",
                            ethiopianMonthNumber = fields["ethiopianMonthNumber"]?.toIntOrNull() ?: 0,
                            dueDayOfMonth = (fields["dueDayOfMonth"]?.toIntOrNull() ?: 25).coerceIn(1, 30),
                            scheduleScope = fields["scheduleScope"]?.ifBlank { null } ?: "month",
                            status = fields["status"]?.ifBlank { null } ?: "pending"
                        )
                    )
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    /**
     * Synthesizes ScheduledPlanWorkItems even from older documents that have extractedPlan text
     * mentioning Ethiopian months/quarters without stored scheduledTasksJson yet.
     */
    fun resolveDocumentScheduledItems(doc: DepartmentAnnualDocument): List<ScheduledPlanWorkItem> {
        val stored = parseScheduledItems(doc.scheduledTasksJson)
        if (stored.isNotEmpty()) return stored
        if (doc.extractedPlan.isBlank()) return emptyList()
        return analyzeRawText(doc.fileName.ifBlank { "plan.txt" }, doc.extractedPlan).scheduledItems
    }

    fun evaluateScheduledItemDueState(
        item: ScheduledPlanWorkItem,
        today: EthiopianDate = EthiopianCalendarUtils.today()
    ): ScheduledWorkDueState {
        if (item.status.equals("completed", ignoreCase = true)) {
            return ScheduledWorkDueState.COMPLETED
        }
        return when (item.scheduleScope) {
            "weekly", "monthly" -> ScheduledWorkDueState.DUE_NOW
            "quarter_1" -> compareMonthRange(today.month, 1..3)
            "quarter_2" -> compareMonthRange(today.month, 4..6)
            "quarter_3" -> compareMonthRange(today.month, 7..9)
            "quarter_4" -> compareMonthRange(today.month, 10..12)
            else -> {
                val targetMonth = item.ethiopianMonthNumber
                when {
                    targetMonth !in 1..13 -> ScheduledWorkDueState.UNSCHEDULED
                    today.month == targetMonth -> ScheduledWorkDueState.DUE_NOW
                    today.month > targetMonth && (today.month - targetMonth) <= 9 -> ScheduledWorkDueState.OVERDUE
                    targetMonth == today.month + 1 || (today.month == 13 && targetMonth == 1) -> ScheduledWorkDueState.UPCOMING
                    else -> ScheduledWorkDueState.UPCOMING
                }
            }
        }
    }

    private fun compareMonthRange(currentMonth: Int, range: IntRange): ScheduledWorkDueState {
        return when {
            currentMonth in range -> ScheduledWorkDueState.DUE_NOW
            currentMonth > range.last && (currentMonth - range.last) <= 9 -> ScheduledWorkDueState.OVERDUE
            else -> ScheduledWorkDueState.UPCOMING
        }
    }

    /**
     * Accurately matches a Sira Asfetsami member's profile (`serviceDepartment` / `department`)
     * to one of the 10 Gibi Gubae departments or Secretariat.
     */
    fun matchesUserDepartment(profile: UserProfile, dept: GibiGubaeDepartment): Boolean {
        return matchesDepartmentFields(
            userServiceDept = profile.serviceDepartment,
            userAcademicOrDept = profile.department,
            deptId = dept.id,
            deptCode = dept.code,
            deptAmharicName = dept.amharicName,
            deptEnglishName = dept.englishName
        )
    }

    fun matchesDepartmentFields(
        userServiceDept: String,
        userAcademicOrDept: String,
        deptId: String,
        deptCode: String = "",
        deptAmharicName: String = "",
        deptEnglishName: String = ""
    ): Boolean {
        val candidates = listOf(userServiceDept, userAcademicOrDept)
            .map { normalizeText(it) }
            .filter { it.isNotBlank() }
        if (candidates.isEmpty()) return false

        val cleanId = normalizeText(deptId)
        val cleanCode = normalizeText(deptCode)
        val cleanAm = normalizeText(deptAmharicName)
        val cleanEn = normalizeText(deptEnglishName)

        for (candidate in candidates) {
            if (cleanId.isNotBlank() && candidate == cleanId) return true
            if (cleanCode.isNotBlank() && candidate == cleanCode) return true
            if (cleanAm.isNotBlank() && (candidate == cleanAm || (candidate.length >= 4 && cleanAm.contains(candidate)) || candidate.contains(cleanAm))) {
                return true
            }
            if (cleanEn.isNotBlank() && (candidate == cleanEn || (candidate.length >= 4 && cleanEn.contains(candidate)) || candidate.contains(cleanEn))) {
                return true
            }
            val keywords = deptKeywordTable[deptId].orEmpty()
            if (keywords.any { kw -> candidate.contains(normalizeText(kw)) }) {
                return true
            }
        }
        return false
    }

    private fun normalizeText(input: String): String =
        input.trim()
            .lowercase(Locale.ROOT)
            .replace("ሂ", "ሒ")
            .replace("ህ", "ኅ")
            .replace("ሀ", "ሐ")
            .replace("ሃ", "ሐ")
            .replace("እ", "ዕ")
            .replace("፣", " ")
            .replace("-", " ")
            .replace("_", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun extractDocxText(bytes: ByteArray): String {
        return try {
            val sb = StringBuilder()
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                        val bos = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        val maxXmlBytes = 2 * 1024 * 1024
                        while (total < maxXmlBytes) {
                            val read = zis.read(buf, 0, minOf(buf.size, maxXmlBytes - total))
                            if (read <= 0) break
                            bos.write(buf, 0, read)
                            total += read
                        }
                        val xml = bos.toString(StandardCharsets.UTF_8.name())
                        extractWordXmlParagraphs(xml, sb)
                        break
                    }
                    entry = zis.nextEntry
                }
            }
            sb.toString().trim()
        } catch (_: Throwable) {
            ""
        }
    }

    private fun extractWordXmlParagraphs(xml: String, out: StringBuilder) {
        val len = xml.length
        var i = 0
        val currentParagraph = StringBuilder()
        while (i < len && out.length < MAX_EXTRACTED_CHARS) {
            val lt = xml.indexOf('<', i)
            if (lt < 0) break
            val gt = xml.indexOf('>', lt + 1)
            if (gt < 0) break
            val tag = xml.substring(lt + 1, gt)
            when {
                tag == "/w:p" -> {
                    val line = currentParagraph.toString().trim()
                    if (line.isNotBlank()) {
                        out.append(line).append('\n')
                    }
                    currentParagraph.clear()
                }
                tag == "w:t" || tag.startsWith("w:t ") -> {
                    val close = xml.indexOf("</w:t>", gt + 1)
                    if (close > gt) {
                        val text = unescapeXml(xml.substring(gt + 1, close))
                        if (text.isNotEmpty()) {
                            if (currentParagraph.isNotEmpty() && !currentParagraph.endsWith(" ")) {
                                currentParagraph.append(' ')
                            }
                            currentParagraph.append(text)
                        }
                        i = close + 6
                        continue
                    }
                }
            }
            i = gt + 1
        }
        val leftover = currentParagraph.toString().trim()
        if (leftover.isNotBlank() && out.length < MAX_EXTRACTED_CHARS) {
            out.append(leftover)
        }
    }

    private fun extractPdfText(bytes: ByteArray): String {
        return try {
            val latinContent = String(bytes, StandardCharsets.ISO_8859_1)
            val collected = StringBuilder()

            // 1. Scan literal text operators from uncompressed PDF sections (linear O(N), zero regex backtracking)
            collectPdfStringsLinear(latinContent, collected)

            // 2. Iteratively locate stream..endstream blocks and inflate FlateDecode streams safely
            var cursor = 0
            var streamsProcessed = 0
            val maxStreams = 80
            while (cursor < latinContent.length && streamsProcessed < maxStreams && collected.length < MAX_EXTRACTED_CHARS) {
                val streamIdx = latinContent.indexOf("stream", cursor)
                if (streamIdx < 0) break
                var dataStart = streamIdx + 6
                if (dataStart < latinContent.length && latinContent[dataStart] == '\r') dataStart++
                if (dataStart < latinContent.length && latinContent[dataStart] == '\n') {
                    dataStart++
                } else {
                    cursor = streamIdx + 6
                    continue
                }
                val endIdx = latinContent.indexOf("endstream", dataStart)
                if (endIdx < 0) break
                cursor = endIdx + 9
                val streamLen = endIdx - dataStart
                if (streamLen !in 8..(512 * 1024)) continue

                streamsProcessed++
                val rawStreamBytes = latinContent.substring(dataStart, endIdx).toByteArray(StandardCharsets.ISO_8859_1)
                val inflated = tryInflateBytes(rawStreamBytes) ?: continue
                val text = String(inflated, StandardCharsets.ISO_8859_1)
                if (text.contains("Tj") || text.contains("TJ")) {
                    collectPdfStringsLinear(text, collected)
                } else {
                    val utf = String(inflated, StandardCharsets.UTF_8)
                    if (isMostlyReadableText(utf)) {
                        collected.append(utf.take(MAX_EXTRACTED_CHARS - collected.length)).append('\n')
                    }
                }
            }

            val result = collected.toString()
                .replace(Regex("""[ \t]+"""), " ")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
            if (isMostlyReadableText(result)) result else ""
        } catch (_: Throwable) {
            ""
        }
    }

    /**
     * Linear O(N) scanner for PDF literal text strings `(text) Tj` / `'` / `"`
     * avoiding Java Regex recursive backtracking StackOverflowError on large PDFs.
     */
    private fun collectPdfStringsLinear(streamText: String, out: StringBuilder) {
        val len = streamText.length
        var i = 0
        val token = StringBuilder()
        while (i < len && out.length < MAX_EXTRACTED_CHARS) {
            if (streamText[i] == '(') {
                i++
                token.clear()
                var depth = 1
                var escaped = false
                while (i < len && depth > 0 && token.length < 4096) {
                    val ch = streamText[i]
                    if (escaped) {
                        when (ch) {
                            'n', 'r' -> token.append('\n')
                            't' -> token.append(' ')
                            else -> token.append(ch)
                        }
                        escaped = false
                    } else if (ch == '\\') {
                        escaped = true
                    } else if (ch == '(') {
                        depth++
                        token.append(ch)
                    } else if (ch == ')') {
                        depth--
                        if (depth > 0) token.append(ch)
                    } else {
                        token.append(ch)
                    }
                    i++
                }
                // Check if followed by Tj, ', or "
                var j = i
                while (j < len && streamText[j].isWhitespace()) j++
                val isTextOp = (j + 1 < len && streamText[j] == 'T' && streamText[j + 1] == 'j') ||
                    (j < len && (streamText[j] == '\'' || streamText[j] == '"'))
                if (isTextOp) {
                    val cleaned = token.toString().trim()
                    if (cleaned.isNotBlank()) {
                        out.append(cleaned).append('\n')
                    }
                }
            } else {
                i++
            }
        }
    }

    private fun tryInflateBytes(compressed: ByteArray): ByteArray? {
        if (compressed.size < 4) return null
        return try {
            val inflater = Inflater()
            try {
                inflater.setInput(compressed)
                val bos = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                val maxInflatedBytes = 256 * 1024 // 256 KB cap per stream to prevent OOM
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    } else {
                        bos.write(buf, 0, count)
                    }
                    if (bos.size() >= maxInflatedBytes) break
                }
                bos.toByteArray()
            } finally {
                inflater.end()
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun isMostlyReadableText(text: String): Boolean {
        if (text.isBlank()) return false
        val sample = text.take(1000)
        val readable = sample.count { ch ->
            ch.isLetterOrDigit() || ch.isWhitespace() || ch in ".,:-/()•[]\"'%፩፪፫፬፭፮፯፰፱፲" || ch in '\u1200'..'\u137F'
        }
        return readable.toFloat() / sample.length.toFloat() >= 0.65f
    }

    private fun unescapeXml(raw: String): String =
        raw.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")

    private fun emptyAnalyzedDocument(fileName: String): AnalyzedAnnualDocument = AnalyzedAnnualDocument(
        fileName = fileName,
        rawText = "",
        workDescription = "",
        extractedPlan = "",
        extractedBudget = "",
        totalBudgetBirr = 0.0,
        scheduledItems = emptyList(),
        scheduledTasksJson = "[]",
        parsedAutomatically = false
    )

    private fun resolveDocumentDisplayName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "department_plan_budget_file"
    }
}
