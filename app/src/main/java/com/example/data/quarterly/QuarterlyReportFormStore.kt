package com.example.data.quarterly

import android.content.Context
import com.example.data.firestore.FirestoreProvider
import com.example.data.model.OfficialAuditAnnualPlan2019
import com.example.data.model.WORKSPACE_ID
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Strict data model matching the user's official 8-page EOTC MK Quarterly Report PDF template:
 * - Header: invocation, org line, center/gibi gubae, main department, fiscal year, quarter, ዓላማ, ግብ
 * - Section ሀ) ዋና ተግባራት - 80% ክብደት
 * - Section ለ) ሌሎች ተግባራት - 20% ክብደት
 * - Section ሀ) ዕቅድ ውጭ የተሠሩ ሥራዎች (1–5)
 * - Section ለ) ያጋጠሙ ችግሮች (1–5)
 * - Section ሐ) የተወሰዱ መፍትሔዎች (1–5)
 * - Section መ) ትኩረት የሚሹ ጉዳዮች (1–5)
 *
 * Strictly forbids `#DIV/0!`, guessing, or inventing missing values — blank fields display "—".
 */
data class QuarterlyFormActivityRow(
    val id: String,
    val code: String = "",
    val majorActivity: String = "",
    val detailedActivity: String = "",
    val expectedOutcome: String = "",
    val unit: String = "",
    val quantityLabel: String = "",
    val weightLabel: String = "",
    val thisQuarterPlan: String = "",
    val thisQuarterActual: String = "",
    val ytdPlan: String = "",
    val ytdActual: String = "",
    val budgetUsed: String = "",
    val remarks: String = ""
) {
    val thisQuarterPercentDisplay: String
        get() = formatSafePercent(thisQuarterActual, thisQuarterPlan)

    val ytdPercentDisplay: String
        get() = formatSafePercent(ytdActual, ytdPlan)

    fun hasMissingCoreFields(): Boolean =
        majorActivity.isBlank() || unit.isBlank() || thisQuarterPlan.isBlank()
}

data class QuarterlyReportFormData(
    val quarterCode: String, // "Q1", "Q2", "Q3", "Q4"
    val fiscalYear: String = OfficialAuditAnnualPlan2019.FISCAL_YEAR,
    val centerLabel: String = "ወልቂጤ ማእከል / ወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ",
    val mainDepartment: String = "የኦዲትና ኢንስፔክሽን",
    val alama: String = "",
    val gib: String = "",
    val attachedPlanFileName: String = "",
    val attachedPlanSourceLabel: String = "",
    val attachedPlanWarnings: List<String> = emptyList(),
    val mainRows: List<QuarterlyFormActivityRow> = emptyList(),
    val otherRows: List<QuarterlyFormActivityRow> = defaultOtherRows(),
    val unplannedWorks: List<String> = List(5) { "" },
    val challenges: List<String> = List(5) { "" },
    val solutionsTaken: List<String> = List(5) { "" },
    val attentionIssues: List<String> = List(5) { "" },
    val updatedAtMs: Long = 0L
) {
    companion object {
        const val INVOCATION = "በስመ አብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን"
        const val ORG_LINE = "በኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን ማኅበረ ቅዱሳን"

        fun defaultOtherRows(): List<QuarterlyFormActivityRow> =
            (1..10).map { idx ->
                QuarterlyFormActivityRow(
                    id = "other_$idx",
                    code = idx.toString()
                )
            }
    }
}

private fun parseCleanNumber(raw: String): Double? {
    val cleaned = raw.trim()
        .replace("%", "")
        .replace(",", "")
        .replace("ብር", "")
        .replace("ETB", "", ignoreCase = true)
        .trim()
    return cleaned.toDoubleOrNull()
}

fun isValidOptionalNumericField(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed == "—") return true
    val num = parseCleanNumber(trimmed) ?: return false
    return !num.isNaN() && !num.isInfinite() && num >= 0.0
}

fun formatSafePercent(actualRaw: String, planRaw: String): String {
    val plan = parseCleanNumber(planRaw) ?: return "—"
    if (plan <= 0.0) return "—"
    val actual = parseCleanNumber(actualRaw) ?: return "—"
    val pct = (actual / plan) * 100.0
    return if (pct.isNaN() || pct.isInfinite()) "—" else String.format(Locale.US, "%.1f%%", pct)
}

private fun formatCleanTarget(value: Double, isPercent: Boolean): String {
    if (value <= 0.0) return ""
    val numText = if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.US, "%.1f", value)
    return if (isPercent) "$numText%" else numText
}

/**
 * Fetches exact planned activities strictly belonging to [quarterCode] from the official
 * 2019 ዓ.ም Audit Department Annual Plan PDF without inventing or altering any values.
 */
fun buildRowsFromOfficial2019Plan(quarterCode: String): List<QuarterlyFormActivityRow> {
    val qOrder = listOf("Q1", "Q2", "Q3", "Q4")
    val qIdx = qOrder.indexOf(quarterCode).coerceAtLeast(0)
    val cumulativeQuarters = qOrder.take(qIdx + 1)

    return OfficialAuditAnnualPlan2019.allRows
        .filter { row -> row.schedule.hasPlannedWorkInQuarter(quarterCode) }
        .map { row ->
            val qTarget = row.schedule.quarterTarget(quarterCode, row.isPercentUnit)
            val ytdTarget = cumulativeQuarters.sumOf { q ->
                row.schedule.quarterTarget(q, row.isPercentUnit)
            }
            QuarterlyFormActivityRow(
                id = "official_${row.code.replace('.', '_')}",
                code = row.code,
                majorActivity = row.majorActivity,
                detailedActivity = row.detailedActivity,
                expectedOutcome = row.expectedOutcome,
                unit = row.unit,
                quantityLabel = row.annualTargetLabel,
                weightLabel = "${row.activityPoint} (${row.weightPercentLabel})",
                thisQuarterPlan = formatCleanTarget(qTarget, row.isPercentUnit),
                thisQuarterActual = "",
                ytdPlan = formatCleanTarget(ytdTarget, row.isPercentUnit),
                ytdActual = "",
                budgetUsed = if (row.budgetBirr > 0.0) String.format(Locale.US, "%.2f", row.budgetBirr) else "0.00",
                remarks = row.remarks
            )
        }
}

/**
 * Extracts matching rows strictly from an uploaded Audit Dept Annual Plan file text.
 * Never guesses missing fields — leaves unparsed fields blank and adds Amharic verification warnings.
 */
fun buildRowsFromUploadedPlanText(
    fileName: String,
    rawText: String,
    quarterCode: String
): Triple<List<QuarterlyFormActivityRow>, List<String>, String> {
    val cleanedLines = rawText
        .replace("\uFEFF", "")
        .lines()
        .map { it.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\uFFFD]"), "") }
        .map { it.replace(Regex("\\s+"), " ").replace(Regex("\\|+"), "|").trim() }
        .filter { it.length >= 4 }

    if (cleanedLines.isEmpty()) {
        return Triple(
            emptyList(),
            listOf("ከፋይሉ ውስጥ የሚነበብ ጽሑፍ አልተገኘም። ፋይሉ ስካን የተደረገ ምስል ከሆነ እባክዎ የጽሑፍ PDF ወይም DOCX/CSV ያስገቡ።"),
            "የተጫነ ፋይል ($fileName)"
        )
    }

    val codeLineRegex = Regex("""^([123]\.\d+)\s+(.+)$""")
    val quarterFilterWords = when (quarterCode) {
        "Q1" -> listOf("መስከረም", "ጥቅምት", "ኅዳር", "ህዳር", "1ኛ ሩብ", "q1")
        "Q2" -> listOf("ታኅሣሥ", "ታህሳስ", "ጥር", "የካቲት", "2ኛ ሩብ", "q2")
        "Q3" -> listOf("መጋቢት", "ሚያዝያ", "ሚያዚያ", "ግንቦት", "3ኛ ሩብ", "q3")
        "Q4" -> listOf("ሰኔ", "ሐምሌ", "ሀምሌ", "ነሐሴ", "ነሃሴ", "4ኛ ሩብ", "q4")
        else -> emptyList()
    }

    val matchedRows = mutableListOf<QuarterlyFormActivityRow>()
    val warnings = mutableListOf<String>()

    cleanedLines.forEachIndexed { idx, line ->
        val codeMatch = codeLineRegex.find(line)
        val isQuarterMention = quarterFilterWords.any { kw -> line.contains(kw, ignoreCase = true) }
        val isDelimited = line.contains("|") || line.contains("\t") || line.contains(",")

        if (codeMatch != null) {
            val code = codeMatch.groupValues[1]
            val body = codeMatch.groupValues[2].trim()
            val parts = body.split('|', '\t').map { it.trim() }.filter { it.isNotBlank() }
            matchedRows.add(
                QuarterlyFormActivityRow(
                    id = "upload_${idx + 1}_${code.replace('.', '_')}",
                    code = code,
                    majorActivity = parts.getOrNull(0).orEmpty(),
                    detailedActivity = parts.getOrNull(1).orEmpty(),
                    expectedOutcome = parts.getOrNull(2).orEmpty(),
                    unit = parts.getOrNull(3).orEmpty(),
                    quantityLabel = parts.getOrNull(4).orEmpty(),
                    weightLabel = parts.getOrNull(5).orEmpty(),
                    thisQuarterPlan = "",
                    thisQuarterActual = "",
                    ytdPlan = "",
                    ytdActual = "",
                    budgetUsed = "",
                    remarks = ""
                )
            )
        } else if (isQuarterMention && isDelimited && matchedRows.size < 40) {
            val parts = line.split('|', '\t', ',').map { it.trim() }.filter { it.isNotBlank() }
            if (parts.isNotEmpty()) {
                matchedRows.add(
                    QuarterlyFormActivityRow(
                        id = "upload_q_${idx + 1}",
                        code = parts.firstOrNull()?.takeIf { it.length <= 6 && it.any(Char::isDigit) }.orEmpty(),
                        majorActivity = parts.getOrNull(if (parts[0].length <= 6 && parts[0].any(Char::isDigit)) 1 else 0).orEmpty(),
                        detailedActivity = parts.getOrNull(2).orEmpty(),
                        expectedOutcome = parts.getOrNull(3).orEmpty(),
                        unit = "",
                        quantityLabel = "",
                        weightLabel = "",
                        thisQuarterPlan = "",
                        thisQuarterActual = "",
                        ytdPlan = "",
                        ytdActual = "",
                        budgetUsed = "",
                        remarks = ""
                    )
                )
            }
        }
    }

    if (matchedRows.isEmpty()) {
        warnings.add("ከተጫነው ፋይል ውስጥ የሩብ ዓመት የታቀዱ ተግባራት ኮዶች (1.x, 2.x, 3.x) በራስ-ሰር ሊለዩ አልቻሉም። እባክዎ ረድፎቹን በእጅ ያረጋግጡ ወይም ከይፋዊው የ2019 ዓ.ም ዕቅድ ያስገቡ።")
    } else {
        val missingUnit = matchedRows.count { it.unit.isBlank() }
        val missingPlan = matchedRows.count { it.thisQuarterPlan.isBlank() }
        if (missingUnit > 0) {
            warnings.add("$missingUnit ተግባራት መለኪያ በራስ-ሰር አልተገኘም — እባክዎ በቅጹ ውስጥ በእጅ ይሙሉ።")
        }
        if (missingPlan > 0) {
            warnings.add("የዚህ ሩብ ዓመት ዕቅድ መጠን ($missingPlan ተግባራት) በፋይሉ ሰንጠረዥ ውስጥ በግልጽ ስላልተለየ ባዶ ተተውቷል — ያረጋግጡና ይሙሉ።")
        }
    }

    return Triple(matchedRows, warnings, "የተጫነ ፋይል ($fileName)")
}

fun buildQuarterlyFormPdfSections(form: QuarterlyReportFormData): List<Pair<String, List<String>>> {
    val qLabel = when (form.quarterCode) {
        "Q1" -> "1ኛ ሩብ ዓመት"
        "Q2" -> "2ኛ ሩብ ዓመት"
        "Q3" -> "3ኛ ሩብ ዓመት"
        else -> "4ኛ ሩብ ዓመት"
    }
    return listOf(
        "${QuarterlyReportFormData.INVOCATION}" to listOf(
            QuarterlyReportFormData.ORG_LINE,
            "የ${form.centerLabel} የ${form.mainDepartment} ዋና ክፍል የ${form.fiscalYear} $qLabel ሪፖርት",
            "ዓላማ፡ ${form.alama.ifBlank { "—" }}",
            "ግብ፡ ${form.gib.ifBlank { "—" }}",
            "የዕቅድ ምንጭ፡ ${form.attachedPlanSourceLabel.ifBlank { "—" }}"
        ),
        "ሀ) ዋና ተግባራት - 80% ክብደት" to buildList {
            add("ተ.ቁ | ዋና ተግባር | መለኪያ | መጠን | ክብደት | የሩብ ዕቅድ | ክንውን | በ% | እስከዚህ ዕቅድ | እስከዚህ ክንውን | በ% | በጀት | ምርመራ")
            if (form.mainRows.isEmpty()) {
                add("ምንም ተግባር አልተመዘገበም።")
            } else {
                form.mainRows.forEach { r ->
                    add(
                        "${r.code.ifBlank { "—" }} | ${r.majorActivity.ifBlank { "—" }} | ${r.unit.ifBlank { "—" }} | " +
                            "${r.quantityLabel.ifBlank { "—" }} | ${r.weightLabel.ifBlank { "—" }} | " +
                            "${r.thisQuarterPlan.ifBlank { "—" }} | ${r.thisQuarterActual.ifBlank { "—" }} | ${r.thisQuarterPercentDisplay} | " +
                            "${r.ytdPlan.ifBlank { "—" }} | ${r.ytdActual.ifBlank { "—" }} | ${r.ytdPercentDisplay} | " +
                            "${r.budgetUsed.ifBlank { "—" }} | ${r.remarks.ifBlank { "—" }}"
                    )
                }
            }
        },
        "ለ) ሌሎች ተግባራት - 20% ክብደት" to buildList {
            val activeOthers = form.otherRows.filter {
                it.majorActivity.isNotBlank() || it.detailedActivity.isNotBlank() || it.thisQuarterActual.isNotBlank()
            }
            if (activeOthers.isEmpty()) {
                add("ምንም ተጨማሪ ተግባር አልተመዘገበም።")
            } else {
                add("ተ.ቁ | ዋና ተግባር | መለኪያ | መጠን | ክብደት | የሩብ ዕቅድ | ክንውን | በ% | እስከዚህ ዕቅድ | እስከዚህ ክንውን | በ% | በጀት | ምርመራ")
                activeOthers.forEach { r ->
                    add(
                        "${r.code.ifBlank { "—" }} | ${r.majorActivity.ifBlank { "—" }} | ${r.unit.ifBlank { "—" }} | " +
                            "${r.quantityLabel.ifBlank { "—" }} | ${r.weightLabel.ifBlank { "—" }} | " +
                            "${r.thisQuarterPlan.ifBlank { "—" }} | ${r.thisQuarterActual.ifBlank { "—" }} | ${r.thisQuarterPercentDisplay} | " +
                            "${r.ytdPlan.ifBlank { "—" }} | ${r.ytdActual.ifBlank { "—" }} | ${r.ytdPercentDisplay} | " +
                            "${r.budgetUsed.ifBlank { "—" }} | ${r.remarks.ifBlank { "—" }}"
                    )
                }
            }
        },
        "ሀ) ዕቅድ ውጭ የተሠሩ ሥራዎች" to form.unplannedWorks.mapIndexed { i, v -> "${i + 1}. ${v.ifBlank { "—" }}" },
        "ለ) ያጋጠሙ ችግሮች" to form.challenges.mapIndexed { i, v -> "${i + 1}. ${v.ifBlank { "—" }}" },
        "ሐ) የተወሰዱ መፍትሔዎች" to form.solutionsTaken.mapIndexed { i, v -> "${i + 1}. ${v.ifBlank { "—" }}" },
        "መ) ትኩረት የሚሹ ጉዳዮች" to form.attentionIssues.mapIndexed { i, v -> "${i + 1}. ${v.ifBlank { "—" }}" }
    )
}

fun buildQuarterlyFormCsvRows(form: QuarterlyReportFormData): Pair<List<String>, List<List<String>>> {
    val headers = listOf(
        "ምድብ",
        "ተ.ቁ",
        "ዋና ተግባር",
        "መለኪያ",
        "መጠን",
        "ክብደት",
        "የሩብ ዕቅድ",
        "የሩብ ክንውን",
        "የሩብ ክንውን %",
        "እስከዚህ ዕቅድ",
        "እስከዚህ ክንውን",
        "እስከዚህ ክንውን %",
        "በጀት (ብር)",
        "ምርመራ"
    )
    val rows = buildList {
        add(listOf("መረጃ", "ዓላማ", form.alama.ifBlank { "—" }, "", "", "", "", "", "", "", "", "", "", ""))
        add(listOf("መረጃ", "ግብ", form.gib.ifBlank { "—" }, "", "", "", "", "", "", "", "", "", "", ""))
        form.mainRows.forEach { r ->
            add(
                listOf(
                    "ሀ) ዋና (80%)",
                    r.code.ifBlank { "—" },
                    r.majorActivity.ifBlank { "—" },
                    r.unit.ifBlank { "—" },
                    r.quantityLabel.ifBlank { "—" },
                    r.weightLabel.ifBlank { "—" },
                    r.thisQuarterPlan.ifBlank { "—" },
                    r.thisQuarterActual.ifBlank { "—" },
                    r.thisQuarterPercentDisplay,
                    r.ytdPlan.ifBlank { "—" },
                    r.ytdActual.ifBlank { "—" },
                    r.ytdPercentDisplay,
                    r.budgetUsed.ifBlank { "—" },
                    r.remarks.ifBlank { "—" }
                )
            )
        }
        form.otherRows.filter {
            it.majorActivity.isNotBlank() || it.detailedActivity.isNotBlank() || it.thisQuarterActual.isNotBlank()
        }.forEach { r ->
            add(
                listOf(
                    "ለ) ሌሎች (20%)",
                    r.code.ifBlank { "—" },
                    r.majorActivity.ifBlank { "—" },
                    r.unit.ifBlank { "—" },
                    r.quantityLabel.ifBlank { "—" },
                    r.weightLabel.ifBlank { "—" },
                    r.thisQuarterPlan.ifBlank { "—" },
                    r.thisQuarterActual.ifBlank { "—" },
                    r.thisQuarterPercentDisplay,
                    r.ytdPlan.ifBlank { "—" },
                    r.ytdActual.ifBlank { "—" },
                    r.ytdPercentDisplay,
                    r.budgetUsed.ifBlank { "—" },
                    r.remarks.ifBlank { "—" }
                )
            )
        }
        form.unplannedWorks.forEachIndexed { i, v ->
            if (v.isNotBlank()) add(listOf("ዕቅድ ውጭ", "${i + 1}", v, "", "", "", "", "", "", "", "", "", "", ""))
        }
        form.challenges.forEachIndexed { i, v ->
            if (v.isNotBlank()) add(listOf("ችግሮች", "${i + 1}", v, "", "", "", "", "", "", "", "", "", "", ""))
        }
        form.solutionsTaken.forEachIndexed { i, v ->
            if (v.isNotBlank()) add(listOf("መፍትሔዎች", "${i + 1}", v, "", "", "", "", "", "", "", "", "", "", ""))
        }
        form.attentionIssues.forEachIndexed { i, v ->
            if (v.isNotBlank()) add(listOf("ትኩረት የሚሹ", "${i + 1}", v, "", "", "", "", "", "", "", "", "", "", ""))
        }
    }
    return headers to rows
}

/**
 * On-device atomic JSON cache + Firestore cloud sync for 3.4 Quarterly Report Forms (Q1–Q4).
 * Always persists locally first for instant offline access, then syncs with Firestore when permitted.
 */
object QuarterlyReportFormStore {
    private const val FILE_NAME = "wku_quarterly_report_forms.json"
    private const val COLLECTION = "quarterly_report_forms"

    private fun storeFile(context: Context): File = File(context.filesDir, FILE_NAME)

    private fun cloudDocId(quarterCode: String, fiscalYear: String): String {
        val safeFy = fiscalYear.replace(Regex("[^a-zA-Z0-9_-]"), "_").trim('_').ifBlank { "fy" }
        val safeQ = quarterCode.replace(Regex("[^a-zA-Z0-9_-]"), "")
        return "${safeQ}_$safeFy".take(80)
    }

    fun loadAll(context: Context): Map<String, QuarterlyReportFormData> = runCatching {
        val file = storeFile(context)
        if (!file.exists()) return emptyMap()
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val out = mutableMapOf<String, QuarterlyReportFormData>()
        root.keys().forEach { key ->
            val obj = root.optJSONObject(key) ?: return@forEach
            out[key] = decodeForm(key, obj)
        }
        out
    }.getOrDefault(emptyMap())

    fun save(context: Context, form: QuarterlyReportFormData) {
        val stamped = if (form.updatedAtMs > 0L) form else form.copy(updatedAtMs = System.currentTimeMillis())
        runCatching {
            val all = loadAll(context).toMutableMap()
            all[stamped.quarterCode] = stamped
            val root = JSONObject()
            all.forEach { (k, v) -> root.put(k, encodeForm(v)) }
            val file = storeFile(context)
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (tmp.exists()) {
                tmp.renameTo(file)
            }
        }
    }

    /**
     * Fetches the newest version of [quarterCode] between local cache and Firestore cloud.
     * Returns Pair(formOrNull, isCloudSynced).
     */
    suspend fun loadWithCloudSync(
        context: Context,
        quarterCode: String,
        fiscalYear: String
    ): Pair<QuarterlyReportFormData?, Boolean> {
        val local = loadAll(context)[quarterCode]
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        if (uid.isNullOrBlank()) return local to false

        val docRef = runCatching {
            FirestoreProvider.getInstance(context)
                .collection(COLLECTION)
                .document(cloudDocId(quarterCode, fiscalYear))
        }.getOrNull() ?: return local to false

        val snap = runCatching { docRef.get(Source.SERVER).await() }.getOrNull()
            ?: runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
        if (snap != null && snap.exists()) {
            val payload = snap.getString("payloadJson").orEmpty()
            val cloudMs = snap.getLong("updatedAtMs") ?: 0L
            val cloudForm = runCatching { decodeForm(quarterCode, JSONObject(payload)) }.getOrNull()
                ?.copy(updatedAtMs = cloudMs)
            if (cloudForm != null && (local == null || cloudForm.updatedAtMs >= local.updatedAtMs)) {
                save(context, cloudForm)
                return cloudForm to !snap.metadata.isFromCache
            }
        }
        return local to false
    }

    /**
     * Saves locally first, then pushes to Firestore cloud.
     * Returns true if cloud sync succeeded, false if stored locally only (offline or rules pending).
     */
    suspend fun saveWithCloudSync(context: Context, form: QuarterlyReportFormData): Boolean {
        val stamped = form.copy(updatedAtMs = System.currentTimeMillis())
        save(context, stamped)
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        if (uid.isNullOrBlank()) return false

        val payloadJson = encodeForm(stamped).toString()
        if (payloadJson.length > 115_000) return false

        return runCatching {
            FirestoreProvider.getInstance(context)
                .collection(COLLECTION)
                .document(cloudDocId(stamped.quarterCode, stamped.fiscalYear))
                .set(
                    mapOf(
                        "workspaceId" to WORKSPACE_ID,
                        "quarterCode" to stamped.quarterCode,
                        "fiscalYear" to stamped.fiscalYear.take(40),
                        "payloadJson" to payloadJson,
                        "updatedBy" to uid,
                        "updatedAtMs" to stamped.updatedAtMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            true
        }.getOrDefault(false)
    }

    private fun encodeRow(r: QuarterlyFormActivityRow): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("code", r.code)
        put("majorActivity", r.majorActivity)
        put("detailedActivity", r.detailedActivity)
        put("expectedOutcome", r.expectedOutcome)
        put("unit", r.unit)
        put("quantityLabel", r.quantityLabel)
        put("weightLabel", r.weightLabel)
        put("thisQuarterPlan", r.thisQuarterPlan)
        put("thisQuarterActual", r.thisQuarterActual)
        put("ytdPlan", r.ytdPlan)
        put("ytdActual", r.ytdActual)
        put("budgetUsed", r.budgetUsed)
        put("remarks", r.remarks)
    }

    private fun decodeRow(o: JSONObject): QuarterlyFormActivityRow = QuarterlyFormActivityRow(
        id = o.optString("id"),
        code = o.optString("code"),
        majorActivity = o.optString("majorActivity"),
        detailedActivity = o.optString("detailedActivity"),
        expectedOutcome = o.optString("expectedOutcome"),
        unit = o.optString("unit"),
        quantityLabel = o.optString("quantityLabel"),
        weightLabel = o.optString("weightLabel"),
        thisQuarterPlan = o.optString("thisQuarterPlan"),
        thisQuarterActual = o.optString("thisQuarterActual"),
        ytdPlan = o.optString("ytdPlan"),
        ytdActual = o.optString("ytdActual"),
        budgetUsed = o.optString("budgetUsed"),
        remarks = o.optString("remarks")
    )

    private fun encodeStringList(list: List<String>): JSONArray = JSONArray().apply {
        list.forEach { put(it) }
    }

    private fun decodeStringList(arr: JSONArray?, expectedSize: Int): List<String> {
        val out = MutableList(expectedSize) { "" }
        if (arr == null) return out
        for (i in 0 until minOf(arr.length(), expectedSize)) {
            out[i] = arr.optString(i, "")
        }
        return out
    }

    private fun encodeForm(f: QuarterlyReportFormData): JSONObject = JSONObject().apply {
        put("quarterCode", f.quarterCode)
        put("fiscalYear", f.fiscalYear)
        put("centerLabel", f.centerLabel)
        put("mainDepartment", f.mainDepartment)
        put("alama", f.alama)
        put("gib", f.gib)
        put("attachedPlanFileName", f.attachedPlanFileName)
        put("attachedPlanSourceLabel", f.attachedPlanSourceLabel)
        put("attachedPlanWarnings", encodeStringList(f.attachedPlanWarnings))
        put("mainRows", JSONArray().apply { f.mainRows.forEach { put(encodeRow(it)) } })
        put("otherRows", JSONArray().apply { f.otherRows.forEach { put(encodeRow(it)) } })
        put("unplannedWorks", encodeStringList(f.unplannedWorks))
        put("challenges", encodeStringList(f.challenges))
        put("solutionsTaken", encodeStringList(f.solutionsTaken))
        put("attentionIssues", encodeStringList(f.attentionIssues))
        put("updatedAtMs", f.updatedAtMs)
    }

    private fun decodeForm(key: String, o: JSONObject): QuarterlyReportFormData {
        val mainArr = o.optJSONArray("mainRows")
        val mainRows = buildList {
            if (mainArr != null) {
                for (i in 0 until mainArr.length()) {
                    mainArr.optJSONObject(i)?.let { add(decodeRow(it)) }
                }
            }
        }
        val otherArr = o.optJSONArray("otherRows")
        val otherRows = if (otherArr != null && otherArr.length() > 0) {
            buildList {
                for (i in 0 until otherArr.length()) {
                    otherArr.optJSONObject(i)?.let { add(decodeRow(it)) }
                }
            }
        } else {
            QuarterlyReportFormData.defaultOtherRows()
        }
        val warnArr = o.optJSONArray("attachedPlanWarnings")
        val warnings = buildList {
            if (warnArr != null) {
                for (i in 0 until warnArr.length()) {
                    val s = warnArr.optString(i)
                    if (s.isNotBlank()) add(s)
                }
            }
        }
        return QuarterlyReportFormData(
            quarterCode = o.optString("quarterCode", key),
            fiscalYear = o.optString("fiscalYear", OfficialAuditAnnualPlan2019.FISCAL_YEAR),
            centerLabel = o.optString("centerLabel", "ወልቂጤ ማእከል / ወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ"),
            mainDepartment = o.optString("mainDepartment", "የኦዲትና ኢንስፔክሽን"),
            alama = o.optString("alama"),
            gib = o.optString("gib"),
            attachedPlanFileName = o.optString("attachedPlanFileName"),
            attachedPlanSourceLabel = o.optString("attachedPlanSourceLabel"),
            attachedPlanWarnings = warnings,
            mainRows = mainRows,
            otherRows = otherRows,
            unplannedWorks = decodeStringList(o.optJSONArray("unplannedWorks"), 5),
            challenges = decodeStringList(o.optJSONArray("challenges"), 5),
            solutionsTaken = decodeStringList(o.optJSONArray("solutionsTaken"), 5),
            attentionIssues = decodeStringList(o.optJSONArray("attentionIssues"), 5),
            updatedAtMs = o.optLong("updatedAtMs", 0L)
        )
    }
}
