/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTextTest {
    @Test
    fun parsesHeadingsBulletsAndParagraphs() {
        val md = """
            ## What's new
            - Added **bold** and `code`
            - Fixed *italic* [link](https://example.com)

            Plain summary line.
        """.trimIndent()
        val blocks = parseMarkdownBlocks(md)
        assertEquals(4, blocks.size)
        assertEquals(MarkdownBlock.Heading(2, "What's new"), blocks[0])
        assertEquals(MarkdownBlock.Bullet("Added **bold** and `code`", 0), blocks[1])
        assertEquals(MarkdownBlock.Bullet("Fixed *italic* [link](https://example.com)", 0), blocks[2])
        assertEquals(MarkdownBlock.Paragraph("Plain summary line."), blocks[3])

        val inline = parseInlineMarkdown("Added **bold** and `code` [site](https://example.com)", Color.Blue, Color.Gray)
        assertEquals("Added bold and code site", inline.text)
        assertTrue(inline.spanStyles.isNotEmpty())
        assertEquals(1, inline.getLinkAnnotations(0, inline.length).size)
    }
}
