/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ProxyEncoderTest {
    @Test
    fun scaledDimensionsNeverUpscaleAndCapLongestEdge() {
        assertEquals(448 to 336, ProxyEncoder.scaledDimensions(1600, 1200))
        assertEquals(224 to 448, ProxyEncoder.scaledDimensions(800, 1600))
        assertEquals(300 to 200, ProxyEncoder.scaledDimensions(300, 200))
        assertEquals(448 to 448, ProxyEncoder.scaledDimensions(448, 448))
    }

    @Test
    fun encodesCachePngWithoutModifyingOriginalAndFlattensAlpha() {
        val tempRoot = Files.createTempDirectory("seiri-proxy-test").toFile()
        try {
            val origFile = File(tempRoot, "orig_alpha.png")
            val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawColor(Color.TRANSPARENT)
            bitmap.setPixel(10, 10, Color.RED)
            FileOutputStream(origFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            val origBytesBefore = origFile.readBytes()
            val origMtimeBefore = origFile.lastModified()
            val cacheDir = File(tempRoot, "cache")

            val res1Raw = ProxyEncoder.encodeToCache(origFile, cacheDir)
            assertTrue("Expected Encoded, got $res1Raw", res1Raw is ProxyEncodeResult.Encoded)
            val res1 = res1Raw as ProxyEncodeResult.Encoded
            val res2 = ProxyEncoder.encodeToCache(origFile, cacheDir) as ProxyEncodeResult.Encoded

            assertEquals(448, res1.width)
            assertEquals(336, res1.height)
            assertEquals(res1.itemKey, res2.itemKey)
            assertArrayEquals(res1.pngBytes, res2.pngBytes)
            assertNotNull(res1.proxyFile)
            assertTrue(res1.proxyFile!!.parentFile == cacheDir)

            val decodedProxy = BitmapFactory.decodeFile(res1.proxyFile.absolutePath)
            assertEquals(448, decodedProxy.width)
            assertEquals(336, decodedProxy.height)
            // Transparent area flattened onto white background.
            assertEquals(Color.WHITE, decodedProxy.getPixel(400, 300))
            decodedProxy.recycle()

            // Original file must remain byte-identical with untouched mtime.
            assertArrayEquals(origBytesBefore, origFile.readBytes())
            assertEquals(origMtimeBefore, origFile.lastModified())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun unsupportedOrCorruptFileReturnsFailureWithoutThrowing() {
        val tempRoot = Files.createTempDirectory("seiri-proxy-bad").toFile()
        try {
            val badJxl = File(tempRoot, "broken.jxl").apply {
                writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
            }
            val result = ProxyEncoder.encodeToBytes(badJxl)
            assertTrue(
                result is ProxyEncodeResult.Unsupported || result is ProxyEncodeResult.DecodeFailed,
            )

            val missing = File(tempRoot, "missing.jpg")
            assertEquals(ProxyEncodeResult.Missing, ProxyEncoder.encodeToBytes(missing))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun animatedGifDecodesFirstFrameAsStaticPng() {
        val tempRoot = Files.createTempDirectory("seiri-proxy-gif").toFile()
        try {
            val gifFile = File(tempRoot, "anim.gif")
            // Minimal valid 1x1 GIF89a with 2 frames (frame 1 = red, frame 2 = blue).
            val bytes = byteArrayOf(
                // Header "GIF89a"
                0x47, 0x49, 0x46, 0x38, 0x39, 0x61,
                // Logical screen descriptor: 1x1, GCT flag + 2 colors (0x80), bg=0, aspect=0
                0x01, 0x00, 0x01, 0x00, 0x80.toByte(), 0x00, 0x00,
                // Global color table: [0] = RED (FF,00,00), [1] = BLUE (00,00,FF)
                0xFF.toByte(), 0x00, 0x00, 0x00, 0x00, 0xFF.toByte(),
                // NETSCAPE2.0 application extension
                0x21, 0xFF.toByte(), 0x0B,
                0x4E, 0x45, 0x54, 0x53, 0x43, 0x41, 0x50, 0x45, 0x32, 0x2E, 0x30,
                0x03, 0x01, 0x00, 0x00, 0x00,
                // Frame 1 GCE (delay 10)
                0x21, 0xF9.toByte(), 0x04, 0x00, 0x0A, 0x00, 0x00, 0x00,
                // Frame 1 Image Descriptor (0,0,1,1) + LZW code (Clear=4, Pix=0, EOI=5)
                0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
                0x02, 0x02, 0x44, 0x01, 0x00,
                // Frame 2 GCE (delay 10)
                0x21, 0xF9.toByte(), 0x04, 0x00, 0x0A, 0x00, 0x00, 0x00,
                // Frame 2 Image Descriptor (0,0,1,1) + LZW code (Clear=4, Pix=1, EOI=5)
                0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
                0x02, 0x02, 0x4C, 0x01, 0x00,
                // Trailer
                0x3B,
            )
            gifFile.writeBytes(bytes)

            val encodedRaw = ProxyEncoder.encodeToBytes(gifFile)
            assertTrue("Expected Encoded for GIF, got $encodedRaw", encodedRaw is ProxyEncodeResult.Encoded)
            val encoded = encodedRaw as ProxyEncodeResult.Encoded
            val decoded = BitmapFactory.decodeByteArray(encoded.pngBytes, 0, encoded.pngBytes.size)
            assertEquals(1, decoded.width)
            assertEquals(1, decoded.height)
            assertEquals(Color.RED, decoded.getPixel(0, 0))
            decoded.recycle()
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
