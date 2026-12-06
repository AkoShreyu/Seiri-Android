/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

sealed interface ProxyEncodeResult {
    data class Encoded(
        val itemKey: String,
        val pngBytes: ByteArray,
        val proxyFile: File?,
        val width: Int,
        val height: Int,
    ) : ProxyEncodeResult

    data class Unsupported(val reason: String) : ProxyEncodeResult
    data class DecodeFailed(val reason: String) : ProxyEncodeResult
    data object Missing : ProxyEncodeResult
}

/**
 * Decodes local images via [ImageDecoder] into deterministic, 448-px max-edge lossless PNGs
 * (first frame for animated images, alpha flattened onto white) under app cache only.
 * Original MediaStore files are never resized, recompressed, or overwritten.
 */
object ProxyEncoder {
    const val MAX_EDGE = BridgeContract.TAG_INPUT_EDGE
    const val ESTIMATED_PROXY_BYTES_PER_IMAGE = 96_000L

    fun encodeToBytes(sourceFile: File, maxEdge: Int = MAX_EDGE): ProxyEncodeResult {
        if (!sourceFile.isFile) return ProxyEncodeResult.Missing
        var decoded: Bitmap? = null
        var flattened: Bitmap? = null
        return try {
            decoded = decodeBitmapFromFile(sourceFile, maxEdge)
            val finalBitmap = if (decoded.hasAlpha() || decoded.config != Bitmap.Config.ARGB_8888) {
                flattened = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(flattened)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(decoded, 0f, 0f, null)
                flattened
            } else {
                decoded
            }
            val out = ByteArrayOutputStream(64 * 1024)
            if (!finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                return ProxyEncodeResult.DecodeFailed("Failed to encode proxy PNG")
            }
            val bytes = out.toByteArray()
            val itemKey = BridgeCrypto.sha256Hex(bytes)
            ProxyEncodeResult.Encoded(
                itemKey = itemKey,
                pngBytes = bytes,
                proxyFile = null,
                width = finalBitmap.width,
                height = finalBitmap.height,
            )
        } catch (e: ImageDecoder.DecodeException) {
            val mime = sourceFile.extension.lowercase()
            if (mime == "jxl" || mime == "tif" || mime == "tiff") {
                ProxyEncodeResult.Unsupported("Unsupported format ($mime)")
            } else {
                ProxyEncodeResult.DecodeFailed(e.message ?: "Could not decode image")
            }
        } catch (e: IOException) {
            ProxyEncodeResult.DecodeFailed(e.message ?: "Could not read image")
        } catch (e: IllegalArgumentException) {
            ProxyEncodeResult.Unsupported(e.message ?: "Unsupported image")
        } catch (e: OutOfMemoryError) {
            ProxyEncodeResult.DecodeFailed("Image too large to decode")
        } finally {
            if (flattened != null && flattened !== decoded) flattened.recycle()
            decoded?.recycle()
        }
    }

    private fun decodeBitmapFromFile(sourceFile: File, maxEdge: Int): Bitmap {
        val listener = ImageDecoder.OnHeaderDecodedListener { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (targetW, targetH) = scaledDimensions(info.size.width, info.size.height, maxEdge)
            if (targetW != info.size.width || targetH != info.size.height) {
                decoder.setTargetSize(targetW, targetH)
            }
        }
        return try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(sourceFile), listener)
        } catch (e: ImageDecoder.DecodeException) {
            if (e.message?.contains("Only supported on Android") == true) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(sourceFile.readBytes())), listener)
            } else {
                throw e
            }
        }
    }

    fun encodeToCache(
        sourceFile: File,
        jobCacheDir: File,
        maxEdge: Int = MAX_EDGE,
    ): ProxyEncodeResult {
        val encoded = encodeToBytes(sourceFile, maxEdge)
        if (encoded !is ProxyEncodeResult.Encoded) return encoded
        if (!jobCacheDir.isDirectory) {
            jobCacheDir.mkdirs()
            if (!jobCacheDir.isDirectory) {
                return ProxyEncodeResult.DecodeFailed("Could not create proxy cache directory")
            }
        }
        val target = File(jobCacheDir, "${encoded.itemKey}.png")
        if (!target.isFile || target.length() != encoded.pngBytes.size.toLong()) {
            val tmp = File(jobCacheDir, "${encoded.itemKey}.png.tmp")
            try {
                FileOutputStream(tmp).use { it.write(encoded.pngBytes) }
                if (!tmp.renameTo(target)) {
                    FileOutputStream(target).use { it.write(encoded.pngBytes) }
                    tmp.delete()
                }
            } catch (e: IOException) {
                tmp.delete()
                return ProxyEncodeResult.DecodeFailed(e.message ?: "Failed writing proxy cache")
            }
        }
        return encoded.copy(proxyFile = target)
    }

    fun scaledDimensions(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        val longest = max(width, height)
        if (longest <= maxEdge) return width to height
        val scale = maxEdge.toDouble() / longest.toDouble()
        val targetW = (width * scale).roundToInt().coerceAtLeast(1).coerceAtMost(maxEdge)
        val targetH = (height * scale).roundToInt().coerceAtLeast(1).coerceAtMost(maxEdge)
        return targetW to targetH
    }

    fun estimateProxyBytes(files: List<File>, sampleLimit: Int = 20): Long {
        if (files.isEmpty()) return 0L
        val sampleSizes = ArrayList<Long>(minOf(files.size, sampleLimit))
        for (file in files.asSequence().take(sampleLimit)) {
            val res = encodeToBytes(file)
            if (res is ProxyEncodeResult.Encoded) {
                sampleSizes += res.pngBytes.size.toLong()
            }
        }
        if (sampleSizes.isEmpty()) return files.size.toLong() * ESTIMATED_PROXY_BYTES_PER_IMAGE
        sampleSizes.sort()
        val median = sampleSizes[sampleSizes.size / 2]
        return median * files.size.toLong()
    }
}
