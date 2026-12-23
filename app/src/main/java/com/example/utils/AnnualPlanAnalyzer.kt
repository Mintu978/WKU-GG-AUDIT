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
    val parsedAutomatically: Boolean,
    val parseWarningAmharic: String = ""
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

            val isPdfMagic = isPdfBytes(rawBytes)
            val isZipMagic = rawBytes.size >= 4 &&
                rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte() &&
                rawBytes[2] == 0x03.toByte() && rawBytes[3] == 0x04.toByte()

            val extractedRawText = when {
                isPdfMagic || lowerName.endsWith(".pdf") || mime == "application/pdf" ->
                    extractPdfText(rawBytes)
                isZipMagic || lowerName.endsWith(".docx") || mime.contains("wordprocessingml") ->
                    extractDocxText(rawBytes)
                mime.startsWith("text/") ||
                    mime.contains("csv") ||
                    mime.contains("json") ||
                    lowerName.endsWith(".txt") ||
                    lowerName.endsWith(".csv") ||
                    lowerName.endsWith(".tsv") ||
                    lowerName.endsWith(".json") ->
                    sanitizeDisplayText(rawBytes.toString(StandardCharsets.UTF_8).take(MAX_EXTRACTED_CHARS))
                else -> {
                    val utfCandidate = rawBytes.toString(StandardCharsets.UTF_8).take(MAX_EXTRACTED_CHARS)
                    if (isMostlyReadableText(utfCandidate)) sanitizeDisplayText(utfCandidate) else ""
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
            .filter { it.isNotBlank() && !isPdfOrBinaryNoiseLine(it) }
        if (lines.isEmpty()) {
            return emptyAnalyzedDocument(fileName)
        }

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
            extractedPlan = distinctPlanLines.joinToString("\n"),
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
            .map { sanitizeDisplayText(it).trim() }
            .filter { it.length >= 5 && !isPdfOrBinaryNoiseLine(it) }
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
                if (title.isNotBlank() && !isPdfOrBinaryNoiseLine(title)) {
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

    private val pdfGraphicsOpLineRegex = Regex(
        """^(?:[•\-*]\s*)?(?:\[[^\]]+]\s*)?(?:[-+]?\d+(?:\.\d+)?\s+)+(?:m|l|c|v|y|h|re|rg|RG|g|G|k|K|cm|d0|d1|q|Q|f|f\*|F|S|s|B|B\*|b|b\*|W|W\*|n|gs|cs|CS|sc|SC|scn|SCN|Tf|Td|TD|Tm|TL|Tc|Tw|Tz|Tr|Ts|T\*|Do|sh|ri|i|j|J|M|w|d|BT|ET)$"""
    )

    private val pdfEmbeddedGraphicsOpRegex = Regex(
        """(?:^|[\s•|])[-+]?\d+(?:\.\d+)?\s+[-+]?\d+(?:\.\d+)?(?:\s+[-+]?\d+(?:\.\d+)?){0,4}\s+(?:m|l|c|v|y|h|re|rg|RG|g|G|k|K|cm|d0|d1|Tm|Td|TD|Tf)(?=$|[\s•|])"""
    )

    private val pdfObjectHeaderRegex = Regex("""^(?:[•\-*]\s*)?(?:\[[^\]]+]\s*)?\d+\s+\d+\s+(?:obj|R)\b.*$""")

    private fun isPdfBytes(bytes: ByteArray): Boolean {
        val limit = minOf(bytes.size, 1024)
        for (i in 0..(limit - 5)) {
            if (bytes[i] == '%'.code.toByte() &&
                bytes[i + 1] == 'P'.code.toByte() &&
                bytes[i + 2] == 'D'.code.toByte() &&
                bytes[i + 3] == 'F'.code.toByte() &&
                bytes[i + 4] == '-'.code.toByte()
            ) {
                return true
            }
        }
        return false
    }

    /**
     * Detects raw PDF object syntax, vector graphics coordinate commands (`239990 661.119995 l`,
     * `0 0 0 rg`, `600 0 94 -714 505 0 d1`), bullet-joined coordinate runs, and binary/FlateDecode
     * mojibake so corrupted streams are never stored or rendered to users.
     */
    fun isPdfOrBinaryNoiseLine(rawLine: String): Boolean {
        val line = rawLine.trim()
        if (line.isBlank()) return true

        // Handle legacy stored strings where multiple PDF vector lines were joined by " • "
        if (line.contains('•')) {
            val segments = line.split('•').map { it.trim() }.filter { it.isNotBlank() }
            if (segments.size >= 2 && segments.all { isPdfOrBinaryNoiseSegment(it) }) {
                return true
            }
        }
        return isPdfOrBinaryNoiseSegment(line)
    }

    private fun isPdfOrBinaryNoiseSegment(rawSegment: String): Boolean {
        val line = rawSegment.trim()
        if (line.isBlank()) return true
        val stripped = line
            .removePrefix("•")
            .removePrefix("-")
            .removePrefix("*")
            .trim()
            .replace(Regex("""^\[[^\]]+]\s*"""), "")
            .trim()
        if (stripped.isBlank()) return true

        val lower = stripped.lowercase(Locale.ROOT)
        // 1. Raw PDF structural tokens / dictionaries / stream headers
        if (lower == "endobj" || lower == "stream" || lower == "endstream" ||
            lower == "xref" || lower == "trailer" || lower == "startxref" ||
            lower.startsWith("%pdf-") ||
            stripped.contains("/FlateDecode") ||
            stripped.contains("/Filter") ||
            stripped.contains("/Length") ||
            stripped.contains("/Subtype") ||
            stripped.contains("/FontDescriptor") ||
            stripped.contains("/ToUnicode") ||
            stripped.contains("/MediaBox") ||
            stripped.contains("/Resources") ||
            stripped.contains("<<") ||
            stripped.contains(">>") ||
            pdfObjectHeaderRegex.matches(stripped)
        ) {
            return true
        }

        // 2. PDF vector drawing / glyph outline commands (single or embedded sequence)
        if (pdfGraphicsOpLineRegex.matches(stripped)) {
            return true
        }
        val embeddedOpMatches = pdfEmbeddedGraphicsOpRegex.findAll(stripped).count()
        if (embeddedOpMatches >= 2) {
            return true
        }

        // 3. Binary replacement characters, control characters, or Latin-1 mojibake from compressed streams
        var controlOrReplacement = 0
        var mojibakeCount = 0
        var ethiopicCount = 0
        var asciiLetterCount = 0
        var digitCount = 0
        var maxConsecutiveAsciiLetters = 0
        var currentAsciiRun = 0
        for (ch in stripped) {
            when {
                ch == '\uFFFD' || (ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r') || (ch.code in 0x7F..0x9F) -> {
                    controlOrReplacement++
                    currentAsciiRun = 0
                }
                ch in '\u00A1'..'\u00FF' -> {
                    mojibakeCount++
                    currentAsciiRun = 0
                }
                ch in '\u1200'..'\u137F' -> {
                    ethiopicCount++
                    currentAsciiRun = 0
                }
                ch in 'A'..'Z' || ch in 'a'..'z' -> {
                    asciiLetterCount++
                    currentAsciiRun++
                    if (currentAsciiRun > maxConsecutiveAsciiLetters) {
                        maxConsecutiveAsciiLetters = currentAsciiRun
                    }
                }
                ch in '0'..'9' -> {
                    digitCount++
                    currentAsciiRun = 0
                }
                else -> currentAsciiRun = 0
            }
        }
        if (controlOrReplacement > 0) return true
        if (mojibakeCount >= 2) return true
        if (mojibakeCount == 1 && ethiopicCount == 0 && asciiLetterCount < 4) return true

        // Reject embedded vector coordinate-operator command when there is no Ethiopic or real word
        if (embeddedOpMatches >= 1 && ethiopicCount == 0 && maxConsecutiveAsciiLetters <= 3) return true

        // Reject lines with zero Ethiopic text and no real 2+ letter word (pure coordinates/symbols)
        if (ethiopicCount == 0 && maxConsecutiveAsciiLetters < 2) return true

        // Reject coordinate/color strings like "000000 0.000000 0.000000 rg" (only 2-letter PDF op + mostly digits)
        if (ethiopicCount == 0 && maxConsecutiveAsciiLetters <= 2 && digitCount >= 4 && digitCount > asciiLetterCount * 2) {
            return true
        }

        // Reject lines where >35% of non-space chars are bizarre punctuation/symbols
        val nonSpace = stripped.count { !it.isWhitespace() }
        if (nonSpace > 0) {
            val cleanChars = stripped.count { ch ->
                ch.isLetterOrDigit() || ch in '\u1200'..'\u137F' || ch in ".,:-/()•[]\"'%&+#"
            }
            if (cleanChars.toFloat() / nonSpace.toFloat() < 0.65f) return true
        }
        return false
    }

    /**
     * Filters any PDF/binary noise lines (and bullet-joined vector coordinate segments)
     * out of stored or extracted text for safe UI display.
     */
    fun sanitizeDisplayText(raw: String): String {
        if (raw.isBlank()) return ""
        return raw.replace("\uFFFD", "")
            .replace("\uFEFF", "")
            .replace(Regex("""\|+"""), " ")
            .replace(Regex("""[ \t]{2,}"""), " ")
            .lines()
            .mapNotNull { rawLine ->
                val trimmed = rawLine.replace(Regex("""\s+"""), " ").trim()
                if (trimmed.isBlank()) return@mapNotNull null
                if (trimmed.contains('•')) {
                    val cleanSegments = trimmed.split('•')
                        .map { it.trim() }
                        .filter { it.isNotBlank() && !isPdfOrBinaryNoiseSegment(it) }
                    if (cleanSegments.isEmpty()) null else cleanSegments.joinToString(" • ")
                } else {
                    if (isPdfOrBinaryNoiseSegment(trimmed)) null else trimmed
                }
            }
            .joinToString("\n")
    }

    fun buildVerificationSummaryAmharic(doc: AnalyzedAnnualDocument): String {
        if (!doc.parsedAutomatically) {
            return doc.parseWarningAmharic.ifBlank {
                "ፋይሉ (${doc.fileName}) ሊነበብ አልቻለም ወይም ምንም ተነባቢ መረጃ አልተገኘበትም።"
            }
        }
        val missing = buildList {
            if (doc.extractedPlan.isBlank()) add("የዕቅድ ዝርዝር")
            if (doc.extractedBudget.isBlank()) add("የበጀት ዝርዝር")
            if (doc.scheduledItems.isEmpty()) add("የጊዜ ሰሌዳ")
        }
        return if (missing.isEmpty()) {
            "ፋይሉ በትክክል ተነቧል፤ ${doc.scheduledItems.size} የጊዜ ሰሌዳ ያላቸው ተግባራት ተለይተዋል።"
        } else {
            "ፋይሉ ተነቧል። በፋይሉ ውስጥ ያልተገኙ መስኮች (—): ${missing.joinToString("፣ ")}።"
        }
    }

    /**
     * Returns true when a stored string still contains legacy raw PDF vector commands,
     * replacement characters, binary mojibake, or broken pipe runs that sanitizeDisplayText removes.
     */
    fun hasCorruptedPdfText(raw: String): Boolean {
        if (raw.isBlank()) return false
        if (raw.contains('\uFFFD') || raw.contains('\uFEFF')) return true
        if (raw.contains("||")) return true
        val originalLines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (originalLines.isEmpty()) return false
        val cleaned = sanitizeDisplayText(raw)
        val cleanedLines = cleaned.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (cleanedLines.size < originalLines.size) return true
        return originalLines.any { line ->
            pdfGraphicsOpLineRegex.matches(line) ||
                pdfEmbeddedGraphicsOpRegex.containsMatchIn(line) ||
                pdfObjectHeaderRegex.matches(line)
        }
    }

    /**
     * Filters out any corrupted PDF-noise tasks stored inside a document's scheduledTasksJson array.
     * Returns Pair(cleanedJson, removedCount).
     */
    fun cleanScheduledTasksJson(rawJson: String?): Pair<String, Int> {
        if (rawJson.isNullOrBlank()) return "[]" to 0
        val parsed = parseScheduledItems(rawJson)
        if (parsed.isEmpty()) return rawJson to 0
        val cleaned = parsed.mapNotNull { item ->
            val cleanTitle = sanitizeDisplayText(item.taskTitle).trim()
            if (cleanTitle.length < 3 || isPdfOrBinaryNoiseLine(cleanTitle)) {
                null
            } else {
                item.copy(taskTitle = cleanTitle)
            }
        }
        val removed = parsed.size - cleaned.size
        return if (removed > 0 || cleaned.zip(parsed).any { (a, b) -> a.taskTitle != b.taskTitle }) {
            serializeScheduledItems(cleaned) to removed.coerceAtLeast(1)
        } else {
            rawJson to 0
        }
    }

    private fun extractPdfText(bytes: ByteArray): String {
        return try {
            val latinContent = String(bytes, StandardCharsets.ISO_8859_1)
            val inflatedStreams = mutableListOf<String>()

            // 1. Locate stream..endstream blocks and safely inflate FlateDecode streams
            var cursor = 0
            var streamsProcessed = 0
            val maxStreams = 140
            while (cursor < latinContent.length && streamsProcessed < maxStreams) {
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
                val inflated = tryInflateBytes(rawStreamBytes)
                if (inflated != null && inflated.isNotEmpty()) {
                    inflatedStreams.add(String(inflated, StandardCharsets.ISO_8859_1))
                }
            }

            // 2. Build merged ToUnicode CMap (decodes CIDFont hex strings for Amharic/Ethiopic & Unicode PDFs)
            val toUnicodeMap = mutableMapOf<Int, String>()
            parseToUnicodeCMap(latinContent, toUnicodeMap)
            inflatedStreams.forEach { streamText ->
                if (streamText.contains("beginbfchar") || streamText.contains("beginbfrange")) {
                    parseToUnicodeCMap(streamText, toUnicodeMap)
                }
            }

            // 3. Extract ONLY real text operators (Tj, TJ, ', ") inside BT..ET / text streams
            // NEVER dump raw vector graphics or font-outline streams!
            val collected = StringBuilder()
            collectPdfTextOperators(latinContent, toUnicodeMap, collected)
            for (streamText in inflatedStreams) {
                if (collected.length >= MAX_EXTRACTED_CHARS) break
                if (streamText.contains("beginbfchar") || streamText.contains("beginbfrange")) continue
                if (streamText.contains("Tj") || streamText.contains("TJ") || streamText.contains("BT")) {
                    collectPdfTextOperators(streamText, toUnicodeMap, collected)
                }
            }

            val sanitized = sanitizeDisplayText(
                collected.toString()
                    .replace(Regex("""[ \t]+"""), " ")
                    .replace(Regex("""\n{3,}"""), "\n\n")
                    .trim()
            )
            if (isMostlyReadableText(sanitized)) sanitized else ""
        } catch (_: Throwable) {
            ""
        }
    }

    /**
     * Parses PDF ToUnicode CMap `beginbfchar` and `beginbfrange` sections into [outMap].
     */
    private fun parseToUnicodeCMap(text: String, outMap: MutableMap<Int, String>) {
        // Parse beginbfchar ... endbfchar
        var pos = 0
        while (pos < text.length && outMap.size < 32_000) {
            val start = text.indexOf("beginbfchar", pos)
            if (start < 0) break
            val end = text.indexOf("endbfchar", start + 11)
            if (end < 0) break
            val block = text.substring(start + 11, end)
            var i = 0
            while (i < block.length) {
                val h1Start = block.indexOf('<', i)
                if (h1Start < 0) break
                val h1End = block.indexOf('>', h1Start + 1)
                if (h1End < 0) break
                val h2Start = block.indexOf('<', h1End + 1)
                if (h2Start < 0) break
                val h2End = block.indexOf('>', h2Start + 1)
                if (h2End < 0) break
                val srcHex = block.substring(h1Start + 1, h1End).trim()
                val dstHex = block.substring(h2Start + 1, h2End).trim()
                val code = srcHex.toIntOrNull(16)
                val unicodeStr = decodeUtf16BeHex(dstHex)
                if (code != null && unicodeStr.isNotEmpty()) {
                    outMap[code] = unicodeStr
                }
                i = h2End + 1
            }
            pos = end + 9
        }

        // Parse beginbfrange ... endbfrange
        pos = 0
        while (pos < text.length && outMap.size < 32_000) {
            val start = text.indexOf("beginbfrange", pos)
            if (start < 0) break
            val end = text.indexOf("endbfrange", start + 12)
            if (end < 0) break
            val block = text.substring(start + 12, end)
            var i = 0
            while (i < block.length) {
                val h1Start = block.indexOf('<', i)
                if (h1Start < 0) break
                val h1End = block.indexOf('>', h1Start + 1)
                if (h1End < 0) break
                val h2Start = block.indexOf('<', h1End + 1)
                if (h2Start < 0) break
                val h2End = block.indexOf('>', h2Start + 1)
                if (h2End < 0) break
                val startCode = block.substring(h1Start + 1, h1End).trim().toIntOrNull(16)
                val endCode = block.substring(h2Start + 1, h2End).trim().toIntOrNull(16)

                var j = h2End + 1
                while (j < block.length && block[j].isWhitespace()) j++
                if (j >= block.length) break

                if (block[j] == '[') {
                    val arrEnd = block.indexOf(']', j + 1)
                    if (arrEnd < 0) break
                    if (startCode != null && endCode != null && endCode >= startCode && (endCode - startCode) <= 2048) {
                        var k = j + 1
                        var curCode = startCode
                        while (k < arrEnd && curCode <= endCode) {
                            val hs = block.indexOf('<', k)
                            if (hs < 0 || hs >= arrEnd) break
                            val he = block.indexOf('>', hs + 1)
                            if (he < 0 || he >= arrEnd) break
                            val uni = decodeUtf16BeHex(block.substring(hs + 1, he).trim())
                            if (uni.isNotEmpty()) outMap[curCode] = uni
                            curCode++
                            k = he + 1
                        }
                    }
                    i = arrEnd + 1
                } else if (block[j] == '<') {
                    val h3End = block.indexOf('>', j + 1)
                    if (h3End < 0) break
                    val dstHex = block.substring(j + 1, h3End).trim()
                    val baseUni = dstHex.toIntOrNull(16)
                    if (startCode != null && endCode != null && baseUni != null && endCode >= startCode && (endCode - startCode) <= 2048) {
                        for (offset in 0..(endCode - startCode)) {
                            val chCode = baseUni + offset
                            if (chCode in 0x20..0xFFFF) {
                                outMap[startCode + offset] = chCode.toChar().toString()
                            }
                        }
                    }
                    i = h3End + 1
                } else {
                    i = j + 1
                }
            }
            pos = end + 10
        }
    }

    private fun decodeUtf16BeHex(hexInput: String): String {
        val hex = hexInput.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        if (hex.length < 2) return ""
        val sb = StringBuilder()
        var idx = 0
        if (hex.length >= 4 && hex.length % 4 == 0) {
            while (idx + 4 <= hex.length) {
                val cp = hex.substring(idx, idx + 4).toIntOrNull(16) ?: 0
                if (cp >= 0x20 || cp == 0x0A || cp == 0x09) {
                    sb.append(cp.toChar())
                }
                idx += 4
            }
        } else {
            while (idx + 2 <= hex.length) {
                val cp = hex.substring(idx, idx + 2).toIntOrNull(16) ?: 0
                if (cp >= 0x20) sb.append(cp.toChar())
                idx += 2
            }
        }
        return sb.toString()
    }

    private fun decodePdfHexString(rawHex: String, toUnicodeMap: Map<Int, String>): String {
        val hex = rawHex.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        if (hex.length < 2) return ""
        // UTF-16BE with BOM
        if (hex.startsWith("FEFF", ignoreCase = true) && hex.length >= 8) {
            return decodeUtf16BeHex(hex.substring(4))
        }
        val sb = StringBuilder()
        if (toUnicodeMap.isNotEmpty()) {
            // Try 2-byte CID chunks first (standard for Identity-H / Amharic Unicode PDFs)
            if (hex.length >= 4 && hex.length % 4 == 0) {
                var matched2 = 0
                val total2 = hex.length / 4
                val sb2 = StringBuilder()
                var i = 0
                while (i + 4 <= hex.length) {
                    val code = hex.substring(i, i + 4).toIntOrNull(16) ?: -1
                    val mapped = toUnicodeMap[code]
                    if (mapped != null) {
                        sb2.append(mapped)
                        matched2++
                    }
                    i += 4
                }
                if (matched2 > 0 && matched2 * 2 >= total2) {
                    return sb2.toString()
                }
            }
            // Try 1-byte CID chunks
            var matched1 = 0
            val total1 = hex.length / 2
            var i = 0
            while (i + 2 <= hex.length) {
                val code = hex.substring(i, i + 2).toIntOrNull(16) ?: -1
                val mapped = toUnicodeMap[code]
                if (mapped != null) {
                    sb.append(mapped)
                    matched1++
                }
                i += 2
            }
            if (matched1 > 0 && matched1 * 2 >= total1) {
                return sb.toString()
            }
        }
        // Fallback: direct 2-byte Unicode (Ethiopic U+1200..U+137F or ASCII 0x0020..0x007E)
        if (hex.length >= 4 && hex.length % 4 == 0) {
            val candidate = StringBuilder()
            var valid = 0
            var i = 0
            while (i + 4 <= hex.length) {
                val cp = hex.substring(i, i + 4).toIntOrNull(16) ?: 0
                if (cp in 0x20..0x7E || cp in 0x1200..0x137F) {
                    candidate.append(cp.toChar())
                    valid++
                }
                i += 4
            }
            if (valid > 0 && valid * 4 >= hex.length / 2) {
                return candidate.toString()
            }
        }
        return ""
    }

    private fun decodePdfLiteralString(raw: String, toUnicodeMap: Map<Int, String>): String {
        if (raw.isEmpty()) return ""
        if (raw.length >= 2 && raw[0].code == 0xFE && raw[1].code == 0xFF) {
            val sb = StringBuilder()
            var i = 2
            while (i + 1 < raw.length) {
                val cp = ((raw[i].code and 0xFF) shl 8) or (raw[i + 1].code and 0xFF)
                if (cp >= 0x20 || cp == 0x0A || cp == 0x09) sb.append(cp.toChar())
                i += 2
            }
            return sb.toString()
        }
        val bytes = raw.toByteArray(StandardCharsets.ISO_8859_1)
        val utf8 = String(bytes, StandardCharsets.UTF_8)
        if (!utf8.contains('\uFFFD') && utf8.any { it in '\u1200'..'\u137F' || it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }) {
            return utf8
        }
        if (toUnicodeMap.isNotEmpty() && bytes.size >= 2 && bytes.size % 2 == 0) {
            val sb = StringBuilder()
            var matched = 0
            var i = 0
            while (i + 1 < bytes.size) {
                val cid = ((bytes[i].toInt() and 0xFF) shl 8) or (bytes[i + 1].toInt() and 0xFF)
                val mapped = toUnicodeMap[cid]
                if (mapped != null) {
                    sb.append(mapped)
                    matched++
                }
                i += 2
            }
            if (matched > 0) return sb.toString()
        }
        return raw.filter { it.code in 0x20..0x7E || it == '\n' || it == '\t' }
    }

    /**
     * Linear O(N) scanner for PDF text operators (`(text) Tj`, `<hex> Tj`, `[...] TJ`, `'`, `"`)
     * with ToUnicode CMap decoding and zero regex backtracking.
     */
    private fun collectPdfTextOperators(
        streamText: String,
        toUnicodeMap: Map<Int, String>,
        out: StringBuilder
    ) {
        val len = streamText.length
        var i = 0

        fun readLiteralString(): String {
            // Assumes streamText[i] == '('
            i++
            val token = StringBuilder()
            var depth = 1
            var escaped = false
            while (i < len && depth > 0 && token.length < 4096) {
                val ch = streamText[i]
                if (escaped) {
                    when (ch) {
                        'n', 'r' -> token.append('\n')
                        't' -> token.append(' ')
                        in '0'..'7' -> {
                            var oct = ch - '0'
                            var digits = 1
                            while (digits < 3 && i + 1 < len && streamText[i + 1] in '0'..'7') {
                                i++
                                oct = (oct shl 3) or (streamText[i] - '0')
                                digits++
                            }
                            token.append((oct and 0xFF).toChar())
                        }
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
            return decodePdfLiteralString(token.toString(), toUnicodeMap)
        }

        fun readHexString(): String {
            // Assumes streamText[i] == '<' and next != '<'
            val end = streamText.indexOf('>', i + 1)
            if (end < 0 || end - i > 8192) {
                i++
                return ""
            }
            val hex = streamText.substring(i + 1, end)
            i = end + 1
            return decodePdfHexString(hex, toUnicodeMap)
        }

        while (i < len && out.length < MAX_EXTRACTED_CHARS) {
            when (streamText[i]) {
                '(' -> {
                    val decoded = readLiteralString()
                    var j = i
                    while (j < len && streamText[j].isWhitespace()) j++
                    val isTextOp = (j + 1 < len && streamText[j] == 'T' && streamText[j + 1] == 'j') ||
                        (j < len && (streamText[j] == '\'' || streamText[j] == '"'))
                    if (isTextOp && decoded.isNotBlank()) {
                        out.append(decoded)
                        if (j < len && (streamText[j] == '\'' || streamText[j] == '"')) {
                            out.append('\n')
                        } else {
                            out.append(' ')
                        }
                        i = if (streamText[j] == 'T') j + 2 else j + 1
                    }
                }
                '<' -> {
                    if (i + 1 < len && streamText[i + 1] == '<') {
                        i += 2
                    } else {
                        val decoded = readHexString()
                        var j = i
                        while (j < len && streamText[j].isWhitespace()) j++
                        val isTextOp = (j + 1 < len && streamText[j] == 'T' && streamText[j + 1] == 'j') ||
                            (j < len && (streamText[j] == '\'' || streamText[j] == '"'))
                        if (isTextOp && decoded.isNotBlank()) {
                            out.append(decoded)
                            if (j < len && (streamText[j] == '\'' || streamText[j] == '"')) {
                                out.append('\n')
                            } else {
                                out.append(' ')
                            }
                            i = if (streamText[j] == 'T') j + 2 else j + 1
                        }
                    }
                }
                '[' -> {
                    // Parse TJ array: [ (abc) -180 <0041> ] TJ
                    i++
                    val arrBuf = StringBuilder()
                    var iterations = 0
                    while (i < len && streamText[i] != ']' && iterations < 4096) {
                        iterations++
                        when {
                            streamText[i] == '(' -> arrBuf.append(readLiteralString())
                            streamText[i] == '<' && (i + 1 >= len || streamText[i + 1] != '<') -> arrBuf.append(readHexString())
                            streamText[i] == '-' || streamText[i].isDigit() -> {
                                val numStart = i
                                if (streamText[i] == '-') i++
                                while (i < len && (streamText[i].isDigit() || streamText[i] == '.')) i++
                                val kern = streamText.substring(numStart, i).toDoubleOrNull() ?: 0.0
                                // Large negative kerning in PDF TJ represents a word space
                                if (kern <= -120.0 && arrBuf.isNotEmpty() && !arrBuf.endsWith(" ")) {
                                    arrBuf.append(' ')
                                }
                            }
                            else -> i++
                        }
                    }
                    if (i < len && streamText[i] == ']') i++
                    var j = i
                    while (j < len && streamText[j].isWhitespace()) j++
                    if (j + 1 < len && streamText[j] == 'T' && streamText[j + 1] == 'J') {
                        val segment = arrBuf.toString().trim()
                        if (segment.isNotBlank()) {
                            out.append(segment).append(' ')
                        }
                        i = j + 2
                    }
                }
                'T' -> {
                    if (i + 1 < len && (streamText[i + 1] == '*' || streamText[i + 1] == 'd' || streamText[i + 1] == 'D' || streamText[i + 1] == 'm')) {
                        val beforeOk = i == 0 || streamText[i - 1].isWhitespace()
                        val afterOk = i + 2 >= len || streamText[i + 2].isWhitespace()
                        if (beforeOk && afterOk && out.isNotEmpty() && !out.endsWith("\n")) {
                            out.append('\n')
                        }
                    }
                    i++
                }
                'E' -> {
                    if (i + 1 < len && streamText[i + 1] == 'T') {
                        val beforeOk = i == 0 || streamText[i - 1].isWhitespace()
                        val afterOk = i + 2 >= len || streamText[i + 2].isWhitespace()
                        if (beforeOk && afterOk && out.isNotEmpty() && !out.endsWith("\n")) {
                            out.append('\n')
                        }
                    }
                    i++
                }
                else -> i++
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
        val hasRealLetters = sample.any { it in '\u1200'..'\u137F' || it in 'A'..'Z' || it in 'a'..'z' }
        return hasRealLetters && (readable.toFloat() / sample.length.toFloat() >= 0.70f)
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
        parsedAutomatically = false,
        parseWarningAmharic = "ፋይሉ ($fileName) ሊነበብ አልቻለም ወይም ተነባቢ ጽሑፍ አልተገኘበትም። እባክዎ ትክክለኛ PDF፣ DOCX፣ CSV ወይም TXT ፋይል ይምረጡ።"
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
