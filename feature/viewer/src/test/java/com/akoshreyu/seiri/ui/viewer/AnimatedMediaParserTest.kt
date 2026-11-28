/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimatedMediaParserTest {
    @Test
    fun parsesMotionPhotoV2ContainerItemLength() {
        val xmp = """
            <x:xmpmeta><rdf:RDF><Container:Directory>
            <Container:Item Item:Semantic="Primary" Item:Mime="image/jpeg"/>
            <Container:Item Item:Semantic="MotionPhoto" Item:Mime="video/mp4" Item:Length="48210"/>
            </Container:Directory></rdf:RDF></x:xmpmeta>
        """.trimIndent().toByteArray(Charsets.ISO_8859_1)
        val tail = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 0, 0, 0, 0)
        val range = findMotionPhotoRange(xmp, fileLength = 150_000L, tailHeader = tail)
        assertEquals(MotionPhotoRange(startOffset = 101_790L, length = 48_210L), range)
    }

    @Test
    fun parsesLegacyMicroVideoOffset() {
        val xmp = """<rdf:Description GCamera:MicroVideo="1" GCamera:MicroVideoOffset="32000"/>"""
            .toByteArray(Charsets.ISO_8859_1)
        val tail = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        val range = findMotionPhotoRange(xmp, fileLength = 100_000L, tailHeader = tail)
        assertEquals(MotionPhotoRange(startOffset = 68_000L, length = 32_000L), range)
    }

    @Test
    fun rejectsMissingFtypHeaderOrInvalidLength() {
        val xmp = """<Container:Item Mime="video/mp4" Length="50000"/>""".toByteArray(Charsets.ISO_8859_1)
        val badTail = byteArrayOf(0, 0, 0, 0, 'n'.code.toByte(), 'o'.code.toByte(), 'p'.code.toByte(), 'e'.code.toByte())
        assertNull(findMotionPhotoRange(xmp, fileLength = 100_000L, tailHeader = badTail))
        val goodTail = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        assertNull(findMotionPhotoRange(xmp, fileLength = 50_000L, tailHeader = goodTail))
    }

    @Test
    fun detectsWebpAnimChunk() {
        val animHeader = "RIFF\u0000\u0000\u0000\u0000WEBPVP8X\u0000\u0000\u0000\u0000ANIM".toByteArray(Charsets.ISO_8859_1)
        val staticHeader = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 \u0000\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
        assertTrue(hasWebpAnimChunk(animHeader))
        assertFalse(hasWebpAnimChunk(staticHeader))
    }
}
