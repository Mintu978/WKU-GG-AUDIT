package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Official WKU Audit & Inspection Fasting Bread Price Tiers (9, 10, 11, 12, 15 ETB)
 * Matching Form 3 verbatim: ባለ 9 ብር, ባለ 10 ብር, ባለ 11 ብር, ባለ 12 ብር, ባለ 15 ብር.
 */
val OFFICIAL_BREAD_PRICE_TIERS: List<Int> = listOf(9, 10, 11, 12, 15)

const val OFFICIAL_BREAD_HEADER_PREFIX = "በወ/ዩ/ግ/ጉ/ ኦዲትና ኢንሰፔክሽን ክፍል የተዘጋጀ"
const val OFFICIAL_BREAD_INVOCATION = "በስመአብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን"
const val OFFICIAL_BREAD_DAILY_UNIFIED_TITLE = "የወልቂጤ ዩኒቨርሲቲ የዕለታዊ ዳቦ ሪፖርትና የነጋዴዎች መከታተያ ሰነድ"
const val OFFICIAL_BREAD_MERCHANT_SHEET_TITLE = "መሰረታዊ መረጃ — የነጋዴዎች ዳቦ እና ዱቤ መከታተያ ሠንጠረዥ"
const val OFFICIAL_BREAD_WEEKLY_TITLE = "በወር ውስጥ በጾም ወቅት የሚወጡ ዳቦዎች መከታተያና ወርሃዊ/ሳምንታዊ ሪፖርት ማቅረቢያ ቅጽ"
const val OFFICIAL_BREAD_HANDOVER_NOTICE =
    "ማሳሰቢያ፡ ይህን ረፖርት ለቀጣይ አገልጋይ ይስጡ ፡ ተረካቢውም ያልተከፈለ ዱቤ መከፈሉን ያረጋግጥ፡፡"
const val WEEKLY_META_SHEET_PREFIX = "__WEEKLY_META__::"

data class BreadTierRowData(
    val priceBirr: Double,
    val count: Long = 0L,
    val bankDeposited: Double = 0.0,
    val unpaidCreditToday: Double = 0.0,
    val yesterdayCreditCollected: Double = 0.0
) {
    val valuedBirr: Double get() = priceBirr * count.toDouble()
}

fun formatPriceTierValue(priceBirr: Double): String {
    return if (priceBirr % 1.0 == 0.0) {
        priceBirr.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", priceBirr).trimEnd('0').trimEnd('.')
    }
}

fun formatPriceNumber(value: Double): String = formatPriceTierValue(value)

fun formatPriceTierLabel(priceBirr: Double): String = "ባለ ${formatPriceTierValue(priceBirr)} ብር"

private val MERCHANT_PRICE_REGEX = Regex("(\\d+(?:\\.\\d+)?)")

fun formatMerchantPriceStorage(priceBirr: Double): String {
    val safe = priceBirr.coerceAtLeast(0.0)
    return if (safe > 0.0) formatPriceTierLabel(safe) else "ባለ 10 ብር"
}

fun parseMerchantBreadPriceBirr(log: com.example.data.model.BreadMerchantLog): Double {
    val raw = log.grade.trim()
    if (!raw.startsWith("ደረጃ") && !raw.equals("ጠቅላላ", ignoreCase = true)) {
        val directNum = raw.toDoubleOrNull()
        if (directNum != null && directNum > 0.0) return directNum
        val match = MERCHANT_PRICE_REGEX.find(raw)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        if (match != null && match > 0.0) return match
    }
    if (log.breadCount > 0L && log.breadBirr > 0.0) {
        val unit = log.breadBirr / log.breadCount.toDouble()
        val snapped = OFFICIAL_BREAD_PRICE_TIERS.firstOrNull { kotlin.math.abs(it - unit) < 0.05 }
        return snapped?.toDouble() ?: unit
    }
    return 0.0
}

data class ParsedDailySheetData(
    val rows: List<BreadTierRowData>
) {
    val totalCount: Long get() = rows.sumOf { it.count }
    val totalValuedBirr: Double get() = rows.sumOf { it.valuedBirr }
    val totalBankDeposited: Double get() = rows.sumOf { it.bankDeposited }
    val totalUnpaidCredit: Double get() = rows.sumOf { it.unpaidCreditToday }
    val totalYesterdayCredit: Double get() = rows.sumOf { it.yesterdayCreditCollected }
}

/**
 * Compact serializer fitting safely inside Firestore's 500-char `tierBreakdown` rule limit.
 * Format: `T9=qty,bank,unpaid,yest|T10=...|T11=...|T12=...|T15=...`
 */
object BreadTierCodec {
    fun encode(rows: List<BreadTierRowData>): String {
        val tiersPart = rows.joinToString("|") { row ->
            "T${fmtCompact(row.priceBirr)}=${row.count},${fmtCompact(row.bankDeposited)},${fmtCompact(row.unpaidCreditToday)},${fmtCompact(row.yesterdayCreditCollected)}"
        }
        return tiersPart.take(500)
    }

    fun decode(
        encoded: String,
        fallbackSoldCount: Long = 0L,
        fallbackRevenue: Double = 0.0,
        fallbackBank: Double = 0.0
    ): ParsedDailySheetData {
        if (encoded.startsWith("T")) {
            val mainParts = encoded.split(";SIG=", limit = 2)
            val parsedRows = mutableListOf<BreadTierRowData>()
            mainParts[0].split("|").forEach { entry ->
                if (entry.startsWith("T") && entry.contains("=")) {
                    val price = entry.substringAfter("T").substringBefore("=").toDoubleOrNull()
                    val nums = entry.substringAfter("=").split(",")
                    if (price != null) {
                        parsedRows.add(
                            BreadTierRowData(
                                priceBirr = price,
                                count = nums.getOrNull(0)?.toLongOrNull() ?: 0L,
                                bankDeposited = nums.getOrNull(1)?.toDoubleOrNull() ?: 0.0,
                                unpaidCreditToday = nums.getOrNull(2)?.toDoubleOrNull() ?: 0.0,
                                yesterdayCreditCollected = nums.getOrNull(3)?.toDoubleOrNull() ?: 0.0
                            )
                        )
                    }
                }
            }
            val resultRows = if (parsedRows.isNotEmpty()) {
                parsedRows
            } else {
                OFFICIAL_BREAD_PRICE_TIERS.map { price -> BreadTierRowData(priceBirr = price.toDouble()) }
            }
            return ParsedDailySheetData(rows = resultRows)
        }

        // Backwards-compatible fallback for older reports saved with "10 ብር x 50"
        val legacyPrice = encoded.substringBefore(" ").toDoubleOrNull()
        val rows = OFFICIAL_BREAD_PRICE_TIERS.map { price ->
            if (legacyPrice != null && legacyPrice == price.toDouble()) {
                BreadTierRowData(
                    priceBirr = price.toDouble(),
                    count = fallbackSoldCount,
                    bankDeposited = fallbackBank
                )
            } else {
                BreadTierRowData(priceBirr = price.toDouble())
            }
        }
        val hasMatched = rows.any { it.count > 0L }
        val finalRows = if (hasMatched || fallbackSoldCount == 0L) {
            rows
        } else {
            val inferredPrice = if (fallbackSoldCount > 0L) {
                (fallbackRevenue / fallbackSoldCount).toInt()
            } else 10
            val targetTier = OFFICIAL_BREAD_PRICE_TIERS.minByOrNull { kotlin.math.abs(it - inferredPrice) } ?: 10
            OFFICIAL_BREAD_PRICE_TIERS.map { price ->
                if (price == targetTier) {
                    BreadTierRowData(
                        priceBirr = price.toDouble(),
                        count = fallbackSoldCount,
                        bankDeposited = fallbackBank
                    )
                } else {
                    BreadTierRowData(priceBirr = price.toDouble())
                }
            }
        }
        return ParsedDailySheetData(rows = finalRows)
    }

    private fun fmtCompact(value: Double): String {
        return if (value == 0.0) {
            "0"
        } else if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        }
    }
}

fun formatTableNumber(value: Double): String {
    if (value == 0.0) return "—"
    return if (value % 1.0 == 0.0) {
        String.format(Locale.US, "%,d", value.toLong())
    } else {
        String.format(Locale.US, "%,.2f", value)
    }
}

fun formatTableCount(value: Long): String {
    return if (value == 0L) "—" else String.format(Locale.US, "%,d", value)
}

/**
 * Official paper-document card frame for Fasting Bread forms.
 */
@Composable
fun OfficialBreadPaperCard(
    fiscalYear: String,
    modifier: Modifier = Modifier,
    showInvocation: Boolean = false,
    documentTitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Exact top header line from all 3 attached documents
            Text(
                text = "$OFFICIAL_BREAD_HEADER_PREFIX  |  ${fiscalYear.ifBlank { "2019 ዓ.ም" }}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            if (showInvocation) {
                Text(
                    text = OFFICIAL_BREAD_INVOCATION,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (!documentTitle.isNullOrBlank()) {
                Text(
                    text = documentTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            content()
        }
    }
}

@Composable
fun PaperTableHeaderCell(
    text: String,
    width: Dp,
    height: Dp = 48.dp,
    backgroundColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(width)
            .height(height)
            .background(backgroundColor)
            .border(0.75.dp, MaterialTheme.colorScheme.outline)
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PaperTableDataCell(
    text: String,
    width: Dp,
    height: Dp = 38.dp,
    bold: Boolean = false,
    textAlign: TextAlign = TextAlign.Center,
    backgroundColor: Color = Color.Transparent,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Box(
        contentAlignment = when (textAlign) {
            TextAlign.Start -> Alignment.CenterStart
            TextAlign.End -> Alignment.CenterEnd
            else -> Alignment.Center
        },
        modifier = Modifier
            .width(width)
            .height(height)
            .background(backgroundColor)
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            textAlign = textAlign,
            color = textColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EditableTableNumericCell(
    value: String,
    onValueChange: (String) -> Unit,
    width: Dp,
    height: Dp = 48.dp,
    decimal: Boolean = true,
    bold: Boolean = false,
    placeholder: String = "0",
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    textAlign: TextAlign = TextAlign.Center,
    enabled: Boolean = true,
    tag: String = ""
) {
    Box(
        contentAlignment = when (textAlign) {
            TextAlign.Start -> Alignment.CenterStart
            TextAlign.End -> Alignment.CenterEnd
            else -> Alignment.Center
        },
        modifier = Modifier
            .width(width)
            .height(height)
            .background(backgroundColor)
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
            .padding(horizontal = 6.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = { raw ->
                onValueChange(if (decimal) filterDecimalInput(raw) else raw.filter(Char::isDigit))
            },
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(
                fontSize = 12.sp,
                textAlign = textAlign,
                color = textColor,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number
            ),
            decorationBox = { inner ->
                Box(
                    contentAlignment = when (textAlign) {
                        TextAlign.Start -> Alignment.CenterStart
                        TextAlign.End -> Alignment.CenterEnd
                        else -> Alignment.Center
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = 11.5.sp,
                            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                            textAlign = textAlign,
                            color = textColor.copy(alpha = 0.45f)
                        )
                    }
                    inner()
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
        )
    }
}

fun filterDecimalInput(input: String): String {
    var dotSeen = false
    return buildString {
        for (c in input) {
            if (c.isDigit()) {
                append(c)
            } else if (c == '.' && !dotSeen) {
                dotSeen = true
                append(c)
            }
        }
    }
}
