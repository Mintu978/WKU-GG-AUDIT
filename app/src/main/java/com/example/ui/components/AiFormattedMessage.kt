package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private sealed interface AiBlock {
    data class Heading(val level: Int, val text: String) : AiBlock
    data class Paragraph(val text: String) : AiBlock
    data class BulletItem(val text: String) : AiBlock
    data class NumberedItem(val number: String, val text: String) : AiBlock
    data class Quote(val text: String) : AiBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : AiBlock
    data object Divider : AiBlock
}

private data class ParsedAiContent(
    val blocks: List<AiBlock>,
    val followUpSuggestions: List<String>
)

/**
 * Clean, interactive Markdown-style renderer for AI responses:
 * - Renders headings, bold/italic/inline code, bullets, numbered lists, blockquotes, dividers,
 *   and horizontally scrollable tables with zero raw markdown clutter.
 * - Extracts trailing `>> ` follow-up questions as clickable chips.
 */
@Composable
fun AiFormattedMessage(
    rawText: String,
    textColor: Color,
    accentColor: Color,
    showFollowUps: Boolean = true,
    onFollowUpClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val parsed = remember(rawText) { parseAiMarkdown(rawText) }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                parsed.blocks.forEach { block ->
                    when (block) {
                        is AiBlock.Heading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(if (block.level <= 2) 18.dp else 15.dp)
                                        .background(accentColor, RoundedCornerShape(2.dp))
                                )
                                Text(
                                    text = parseInlineStyles(block.text, accentColor),
                                    style = if (block.level <= 2) {
                                        MaterialTheme.typography.titleSmall
                                    } else {
                                        MaterialTheme.typography.labelLarge
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = textColor
                                )
                            }
                        }

                        is AiBlock.Paragraph -> {
                            Text(
                                text = parseInlineStyles(block.text, accentColor),
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor
                            )
                        }

                        is AiBlock.BulletItem -> {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(start = 4.dp)
                            ) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor
                                )
                                Text(
                                    text = parseInlineStyles(block.text, accentColor),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        is AiBlock.NumberedItem -> {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.padding(start = 2.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = accentColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = block.number,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accentColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = parseInlineStyles(block.text, accentColor),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        is AiBlock.Quote -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        accentColor.copy(alpha = 0.08f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .heightIn(min = 18.dp)
                                        .background(accentColor, RoundedCornerShape(2.dp))
                                )
                                Text(
                                    text = parseInlineStyles(block.text, accentColor),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontStyle = FontStyle.Italic,
                                    color = textColor.copy(alpha = 0.9f),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        is AiBlock.Table -> {
                            AiMarkdownTable(
                                headers = block.headers,
                                rows = block.rows,
                                textColor = textColor,
                                accentColor = accentColor
                            )
                        }

                        AiBlock.Divider -> {
                            HorizontalDivider(
                                color = textColor.copy(alpha = 0.14f),
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showFollowUps && onFollowUpClick != null && parsed.followUpSuggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "ቀጣይ ጥያቄዎች",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accentColor
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                parsed.followUpSuggestions.take(3).forEach { suggestion ->
                    Surface(
                        onClick = { onFollowUpClick(suggestion) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "ይህን ጥያቄ ላክ",
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiMarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
    textColor: Color,
    accentColor: Color
) {
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    if (colCount == 0) return

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, textColor.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Row(
                modifier = Modifier
                    .background(accentColor.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                for (c in 0 until colCount) {
                    Text(
                        text = headers.getOrElse(c) { "" }.trim(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        modifier = Modifier
                            .widthIn(min = 84.dp, max = 180.dp)
                            .padding(end = 8.dp)
                    )
                }
            }
            rows.forEachIndexed { rIdx, row ->
                HorizontalDivider(color = textColor.copy(alpha = 0.1f))
                Row(
                    modifier = Modifier
                        .background(if (rIdx % 2 == 1) textColor.copy(alpha = 0.03f) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    for (c in 0 until colCount) {
                        Text(
                            text = parseInlineStyles(row.getOrElse(c) { "" }.trim(), accentColor),
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor,
                            modifier = Modifier
                                .widthIn(min = 84.dp, max = 180.dp)
                                .padding(end = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

private val numberedItemRegex = Regex("""^(\d+)[.)]\s+(.*)$""")
private val bulletItemRegex = Regex("""^(?:[-*•])\s+(.*)$""")
private val headingRegex = Regex("""^(#{1,4})\s+(.*)$""")
private val tableSeparatorRegex = Regex("""^\|?[\s:\-|]+\|?$""")

private fun parseAiMarkdown(raw: String): ParsedAiContent {
    val lines = raw.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<AiBlock>()
    val followUps = mutableListOf<String>()
    var i = 0

    while (i < lines.size) {
        val trimmed = lines[i].trim()
        if (trimmed.isEmpty()) {
            i++
            continue
        }
        if (trimmed.startsWith(">>")) {
            val suggestion = trimmed.removePrefix(">>").trim().removeSurrounding("\"").removeSurrounding("«", "»").trim()
            if (suggestion.length in 4..140) followUps += suggestion
            i++
            continue
        }
        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            blocks += AiBlock.Divider
            i++
            continue
        }
        headingRegex.matchEntire(trimmed)?.let { m ->
            blocks += AiBlock.Heading(level = m.groupValues[1].length, text = m.groupValues[2].trim())
            i++
            continue
        }
        if (trimmed.startsWith("|") && trimmed.count { it == '|' } >= 2 && i + 1 < lines.size && tableSeparatorRegex.matches(lines[i + 1].trim())) {
            val headers = splitTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                rows += splitTableRow(lines[i].trim())
                i++
            }
            blocks += AiBlock.Table(headers, rows)
            continue
        }
        if (trimmed.startsWith(">")) {
            val qLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">") && !lines[i].trim().startsWith(">>")) {
                qLines += lines[i].trim().removePrefix(">").trim()
                i++
            }
            blocks += AiBlock.Quote(qLines.joinToString("\n"))
            continue
        }
        numberedItemRegex.matchEntire(trimmed)?.let { m ->
            blocks += AiBlock.NumberedItem(number = m.groupValues[1], text = m.groupValues[2].trim())
            i++
            continue
        }
        bulletItemRegex.matchEntire(trimmed)?.let { m ->
            blocks += AiBlock.BulletItem(text = m.groupValues[1].trim())
            i++
            continue
        }
        // Merge consecutive normal paragraph lines
        val para = mutableListOf<String>()
        while (i < lines.size) {
            val cur = lines[i].trim()
            if (cur.isEmpty() ||
                cur.startsWith(">>") ||
                cur.startsWith(">") ||
                cur.startsWith("|") ||
                cur == "---" ||
                cur == "***" ||
                headingRegex.matches(cur) ||
                bulletItemRegex.matches(cur) ||
                numberedItemRegex.matches(cur)
            ) {
                break
            }
            para += cur
            i++
        }
        if (para.isNotEmpty()) {
            blocks += AiBlock.Paragraph(para.joinToString(" "))
        } else {
            i++
        }
    }
    return ParsedAiContent(blocks = blocks, followUpSuggestions = followUps)
}

private fun splitTableRow(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

/**
 * Parses inline **bold**, *italic*, and `code` spans cleanly without displaying raw markers.
 */
private fun parseInlineStyles(text: String, accentColor: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    val inner = text.substring(i + 2, end)
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(inner)
                    pop()
                    i = end + 2
                } else {
                    append('*')
                    i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    val inner = text.substring(i + 1, end)
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            background = accentColor.copy(alpha = 0.1f)
                        )
                    )
                    append(" $inner ")
                    pop()
                    i = end + 1
                } else {
                    append('`')
                    i++
                }
            }
            text[i] == '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    val inner = text.substring(i + 1, end)
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(inner)
                    pop()
                    i = end + 1
                } else {
                    append('*')
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}
