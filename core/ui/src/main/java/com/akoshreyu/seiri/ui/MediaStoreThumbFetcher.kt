/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Size
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.size.Dimension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/** Coil model for a grid thumbnail. Full-size viewer loads use a plain content URI instead. */
data class MediaStoreThumb(val contentUri: String)

/**
 * Prefers [android.content.ContentResolver.loadThumbnail], then a size-bounded decode.
 * Both run off the main thread.
 */
class MediaStoreThumbFetcher(
    private val context: Context,
    private val model: MediaStoreThumb,
    private val options: Options,
) : Fetcher {
    override suspend fun fetch(): ImageFetchResult = withContext(Dispatchers.IO) {
        val edge = edgePx(options.size)
        val uri = model.contentUri.toUri()
        val bitmap = tryLoadThumbnail(uri, edge)
            ?: decodeBounded(edge)
            ?: run {
                kotlinx.coroutines.delay(40)
                tryLoadThumbnail(uri, edge)
            }
        val image = bitmap ?: error("No thumbnail for ${model.contentUri}")
        ImageFetchResult(image.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    private fun tryLoadThumbnail(uri: android.net.Uri, edge: Int): Bitmap? = try {
        context.contentResolver.loadThumbnail(uri, Size(edge, edge), null)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private fun decodeBounded(edge: Int): Bitmap? = try {
        val uri = model.contentUri.toUri()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            val sample = sampleSize(bounds.outWidth, bounds.outHeight, edge)
            val decode = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decode)
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    class Factory(context: Context) : Fetcher.Factory<MediaStoreThumb> {
        private val appContext = context.applicationContext
        override fun create(data: MediaStoreThumb, options: Options, imageLoader: ImageLoader): Fetcher =
            MediaStoreThumbFetcher(appContext, data, options)
    }
}

private fun edgePx(size: coil3.size.Size): Int {
    if (size == coil3.size.Size.ORIGINAL) return 512
    val width = (size.width as? Dimension.Pixels)?.px ?: 512
    val height = (size.height as? Dimension.Pixels)?.px ?: 512
    return max(width, height).coerceIn(1, 512)
}

private fun sampleSize(width: Int, height: Int, edge: Int): Int {
    var sample = 1
    val largest = max(width, height)
    while (sample < 64 && largest / sample > edge) sample *= 2
    return sample
}
