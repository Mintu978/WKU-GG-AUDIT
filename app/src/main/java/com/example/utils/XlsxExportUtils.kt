package com.example.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin standards-compliant Excel (.xlsx / OpenXML) exporter.
 * Adds zero external dependencies while supporting full UTF-8 (Amharic + English)
 * and opening cleanly in Microsoft Excel, Google Sheets, WPS Office, and LibreOffice.
 */
object XlsxExportUtils {

    private const val XLSX_MIME =
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun exportUsersAsXlsxAndShare(
        context: Context,
        users: List<UserProfile>,
        fileName: String = "WKU_Audit_Users.xlsx"
    ): Result<Uri> {
        val headers = listOf(
            "ሙሉ ስም",
            "ስልክ ቁጥር",
            "ሚና",
            "ጾታ",
            "መታወቂያ ቁጥር",
            "የንስሐ አባት",
            "ዲፓርትመንት",
            "ባች",
            "የአገልግሎት ክፍል",
            "ኃላፊነት",
            "የተመደበበት ቡድን",
            "ኢሜይል"
        )
        val sortedUsers = users.sortedWith(
            compareBy<UserProfile> { roleSortOrder(it.role) }
                .thenBy { it.displayName.lowercase() }
        )
        val rows = sortedUsers.map { user ->
            listOf(
                user.displayName.ifBlank { "—" },
                user.phone.ifBlank { "—" },
                formatRoleLabel(user.role),
                user.sex.ifBlank { "—" },
                user.idNumber.ifBlank { "—" },
                user.yenesehaAbat.ifBlank { "—" },
                user.department.ifBlank { "—" },
                user.batch.ifBlank { "—" },
                user.serviceDepartment.ifBlank { "—" },
                user.responsibility.ifBlank { "—" },
                if (user.role == UserRoles.AUDITOR) user.assignedGroup.ifBlank { "ያልተመደበ" } else "—",
                user.email
            )
        }
        return exportTableAsXlsxAndShare(
            context = context,
            fileName = fileName,
            sheetName = "የተጠቃሚዎች ዝርዝር",
            headers = headers,
            rows = rows,
            shareTitle = "የተጠቃሚዎች ዝርዝር ኤክሴል አጋራ"
        )
    }

    data class XlsxSheetData(
        val sheetName: String,
        val headers: List<String>,
        val rows: List<List<String>>
    )

    fun exportMultiSheetXlsxAndShare(
        context: Context,
        fileName: String,
        sheets: List<XlsxSheetData>,
        shareTitle: String
    ): Result<Uri> {
        return try {
            val nonEmptySheets = sheets.ifEmpty {
                listOf(XlsxSheetData("ማጠቃለያ", listOf("መረጃ"), listOf(listOf("ምንም መረጃ የለም"))))
            }
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")
            val finalFile = File(exportDir, if (safeName.endsWith(".xlsx")) safeName else "$safeName.xlsx")

            val sanitizedSheets = mutableListOf<XlsxSheetData>()
            val usedNames = mutableSetOf<String>()
            nonEmptySheets.forEachIndexed { idx, sheet ->
                val cleaned = sheet.sheetName
                    .replace(Regex("[\\\\/*?:\\[\\]]"), " ")
                    .trim()
                    .take(28)
                    .ifBlank { "Sheet${idx + 1}" }
                var candidate = cleaned
                var suffix = 2
                while (!usedNames.add(candidate.lowercase())) {
                    candidate = "${cleaned.take(25)}_$suffix"
                    suffix++
                }
                sanitizedSheets.add(sheet.copy(sheetName = candidate))
            }

            ZipOutputStream(FileOutputStream(finalFile)).use { zip ->
                addEntry(zip, "[Content_Types].xml", buildMultiSheetContentTypesXml(sanitizedSheets.size))
                addEntry(zip, "_rels/.rels", buildRootRelsXml())
                addEntry(zip, "xl/workbook.xml", buildMultiSheetWorkbookXml(sanitizedSheets))
                addEntry(zip, "xl/_rels/workbook.xml.rels", buildMultiSheetWorkbookRelsXml(sanitizedSheets.size))
                addEntry(zip, "xl/styles.xml", buildStylesXml())
                sanitizedSheets.forEachIndexed { idx, sheet ->
                    addEntry(
                        zip,
                        "xl/worksheets/sheet${idx + 1}.xml",
                        buildWorksheetXml(sheet.headers, sheet.rows)
                    )
                }
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                finalFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = XLSX_MIME
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, shareTitle)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, shareTitle))
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportTableAsXlsxAndShare(
        context: Context,
        fileName: String,
        sheetName: String,
        headers: List<String>,
        rows: List<List<String>>,
        shareTitle: String
    ): Result<Uri> = exportMultiSheetXlsxAndShare(
        context = context,
        fileName = fileName,
        sheets = listOf(XlsxSheetData(sheetName = sheetName, headers = headers, rows = rows)),
        shareTitle = shareTitle
    )

    private fun addEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildMultiSheetContentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append('\n')
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append('\n')
        append("""  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append('\n')
        append("""  <Default Extension="xml" ContentType="application/xml"/>""")
        append('\n')
        append("""  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append('\n')
        for (i in 1..sheetCount) {
            append("""  <Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
            append('\n')
        }
        append("""  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        append('\n')
        append("</Types>")
    }

    private fun buildRootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun buildMultiSheetWorkbookXml(sheets: List<XlsxSheetData>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append('\n')
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append('\n')
        append("  <sheets>\n")
        sheets.forEachIndexed { idx, sheet ->
            val num = idx + 1
            append("""    <sheet name="${escapeXml(sheet.sheetName)}" sheetId="$num" r:id="rId$num"/>""")
            append('\n')
        }
        append("  </sheets>\n")
        append("</workbook>")
    }

    private fun buildMultiSheetWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append('\n')
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        append('\n')
        for (i in 1..sheetCount) {
            append("""  <Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
            append('\n')
        }
        val styleRelId = sheetCount + 1
        append("""  <Relationship Id="rId$styleRelId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append('\n')
        append("</Relationships>")
    }

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font>
      <sz val="11"/>
      <name val="Calibri"/>
    </font>
    <font>
      <b/>
      <sz val="11"/>
      <color rgb="FFFFFFFF"/>
      <name val="Calibri"/>
    </font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill>
      <patternFill patternType="solid">
        <fgColor rgb="FF15803D"/>
        <bgColor indexed="64"/>
      </patternFill>
    </fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFD4D8D5"/></left>
      <right style="thin"><color rgb="FFD4D8D5"/></right>
      <top style="thin"><color rgb="FFD4D8D5"/></top>
      <bottom style="thin"><color rgb="FFD4D8D5"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
  </cellXfs>
</styleSheet>"""

    private fun buildWorksheetXml(
        headers: List<String>,
        rows: List<List<String>>
    ): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append('\n')
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append('\n')

        // Compute readable column widths
        val colCount = headers.size
        sb.append("  <cols>\n")
        for (c in 0 until colCount) {
            val maxLen = maxOf(
                headers[c].length,
                rows.maxOfOrNull { it.getOrNull(c)?.length ?: 0 } ?: 0
            )
            val width = (maxLen + 5).coerceIn(14, 38)
            val colIdx = c + 1
            sb.append("""    <col min="$colIdx" max="$colIdx" width="$width" customWidth="1"/>""")
            sb.append('\n')
        }
        sb.append("  </cols>\n")

        sb.append("  <sheetData>\n")
        // Header row (Row 1, style s="1")
        sb.append("""    <row r="1" ht="24" customHeight="1">""")
        headers.forEachIndexed { colIndex, header ->
            val ref = "${columnLetters(colIndex)}1"
            sb.append("""<c r="$ref" t="inlineStr" s="1"><is><t>${escapeXml(header)}</t></is></c>""")
        }
        sb.append("</row>\n")

        // Data rows (Row 2+, style s="0")
        rows.forEachIndexed { rowIndex, row ->
            val excelRow = rowIndex + 2
            sb.append("""    <row r="$excelRow">""")
            for (colIndex in 0 until colCount) {
                val cellVal = row.getOrNull(colIndex).orEmpty()
                val ref = "${columnLetters(colIndex)}$excelRow"
                sb.append("""<c r="$ref" t="inlineStr" s="0"><is><t>${escapeXml(cellVal)}</t></is></c>""")
            }
            sb.append("</row>\n")
        }

        sb.append("  </sheetData>\n")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun columnLetters(zeroBasedIndex: Int): String {
        var n = zeroBasedIndex + 1
        val result = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            result.insert(0, ('A' + rem))
            n = (n - 1) / 26
        }
        return result.toString()
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> {
                    // Strip invalid XML 1.0 control characters while preserving tabs/newlines & Ethiopic Unicode
                    if (ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20) {
                        append(ch)
                    }
                }
            }
        }
    }

    private fun roleSortOrder(role: String): Int = when (role) {
        UserRoles.OWNER -> 0
        UserRoles.ADMIN -> 1
        UserRoles.AUDITOR -> 2
        UserRoles.SIRA_ASFETSAMI -> 3
        UserRoles.MAEKEL -> 4
        else -> 5
    }

    private fun formatRoleLabel(role: String): String = when (role) {
        UserRoles.OWNER -> "ኃላፊ"
        UserRoles.ADMIN -> "አስተዳዳሪ"
        UserRoles.AUDITOR -> "ኦዲተር"
        UserRoles.SIRA_ASFETSAMI -> "ሥራ አስፈጻሚ"
        UserRoles.MAEKEL -> "ማዕከል"
        else -> "ጎብኚ"
    }
}
