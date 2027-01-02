/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Bullet(val text: String, val indent: Int = 0) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

/** Pure Kotlin parser for GitHub-style release note Markdown (headings, bullets, paragraphs). */
fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    val blocks = ArrayList<MarkdownBlock>()
    val lines = markdown.replace("\r\n", "\n").split('\n')
    val paragraph = ArrayList<String>()

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks += MarkdownBlock.Paragraph(paragraph.joinToString(" ").trim())
            paragraph.clear()
        }
    }

    for (raw in lines) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            flushParagraph()
            continue
        }
        val heading = HEADING_RE.matchEntire(trimmed)
        if (heading != null) {
            flushParagraph()
            blocks += MarkdownBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim())
            continue
        }
        val bullet = BULLET_RE.matchEntire(raw)
        if (bullet != null) {
            flushParagraph()
            val indent = (bullet.groupValues[1].length / 2).coerceAtMost(3)
            blocks += MarkdownBlock.Bullet(bullet.groupValues[2].trim(), indent)
            continue
        }
        paragraph += trimmed
    }
    flushParagraph()
    return blocks
}

private val HEADING_RE = Regex("""^(#{1,3})\s+(.+)$""")
private val BULLET_RE = Regex("""^(\s*)[-*+]\s+(.+)$""")
private val INLINE_RE = Regex("""\[([^\]]+)\]\((https?://[^)\s]+)\)|\*\*(.+?)\*\*|`([^`]+)`|(?<!\*)\*([^*\n]+)\*(?!\*)""")

fun parseInlineMarkdown(
    text: String,
    linkColor: Color,
    codeBg: Color,
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_RE.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        when {
            match.groups[1] != null && match.groups[2] != null -> {
                val label = match.groupValues[1]
                val url = match.groupValues[2]
                val start = length
                append(label)
                addLink(
                    url = LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                    ),
                    start = start,
                    end = length,
                )
            }
            match.groups[3] != null -> {
                val start = length
                append(match.groupValues[3])
                addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, length)
            }
            match.groups[4] != null -> {
                val start = length
                append(match.groupValues[4])
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBg,
                    ),
                    start,
                    length,
                )
            }
            match.groups[5] != null -> {
                val start = length
                append(match.groupValues[5])
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    bodyStyle: TextStyle = MaterialTheme.typography.bodySmall,
    bodyColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleSmall
                        2 -> MaterialTheme.typography.labelLarge
                        else -> MaterialTheme.typography.labelMedium
                    }
                    Text(
                        text = remember(block.text, linkColor, codeBg) {
                            parseInlineMarkdown(block.text, linkColor, codeBg)
                        },
                        style = style,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                is MarkdownBlock.Bullet -> {
                    Row(modifier = Modifier.padding(start = (block.indent * 12).dp)) {
                        Text(
                            text = "•",
                            style = bodyStyle,
                            color = bodyColor,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                        Text(
                            text = remember(block.text, linkColor, codeBg) {
                                parseInlineMarkdown(block.text, linkColor, codeBg)
                            },
                            style = bodyStyle,
                            color = bodyColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = remember(block.text, linkColor, codeBg) {
                            parseInlineMarkdown(block.text, linkColor, codeBg)
                        },
                        style = bodyStyle,
                        color = bodyColor,
                    )
                }
            }
        }
    }
}
