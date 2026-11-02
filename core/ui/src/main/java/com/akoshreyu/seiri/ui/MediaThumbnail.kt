/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.compose.rememberAsyncImagePainter
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.crossfade
import com.akoshreyu.seiri.data.MediaItem

/** MediaStore URI. A filesystem path decode is cancelled when the next scan batch changes the cover. */
internal fun thumbnailModel(item: MediaItem): String = item.contentUri

fun thumbnailCacheKey(item: MediaItem): String = "${item.id}:${item.dateModifiedMillis}"

/** Full-size viewer request. The grid thumbnail is the placeholder, so the shared move does not flash. */
fun viewerImageRequest(context: android.content.Context, item: MediaItem): ImageRequest =
    ImageRequest.Builder(context)
        .data(item.contentUri)
        .memoryCacheKey("full:${thumbnailCacheKey(item)}")
        .placeholderMemoryCacheKey(MemoryCache.Key(thumbnailCacheKey(item)))
        .crossfade(false)
        .build()

internal fun thumbnailRequest(context: android.content.Context, item: MediaItem): ImageRequest =
    ImageRequest.Builder(context)
        .data(MediaStoreThumb(thumbnailModel(item)))
        .size(512)
        .memoryCacheKey(thumbnailCacheKey(item))
        .diskCacheKey(thumbnailCacheKey(item))
        .crossfade(false)
        .build()

@Composable
fun MediaThumbnail(
    item: MediaItem,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    // Keep the cover that is already loading or painted. A newer item replaces it only after it decodes,
    // so a scan batch cannot blank the thumbnail back to the grey placeholder.
    var shown by remember { mutableStateOf(item) }
    LaunchedEffect(item.id, item.dateModifiedMillis, item.contentUri) {
        if (item.id == shown.id && item.dateModifiedMillis == shown.dateModifiedMillis && item.contentUri == shown.contentUri) {
            return@LaunchedEffect
        }
        val result = SingletonImageLoader.get(context).execute(thumbnailRequest(context, item))
        if (result is SuccessResult) shown = item
    }
    val request = remember(shown.id, shown.dateModifiedMillis, shown.contentUri) {
        thumbnailRequest(context, shown)
    }
    val painter = rememberAsyncImagePainter(model = request)
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        Image(
            painter = painter,
            contentDescription = null,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
