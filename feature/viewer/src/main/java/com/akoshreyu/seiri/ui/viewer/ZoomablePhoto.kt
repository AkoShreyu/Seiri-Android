/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil3.compose.rememberAsyncImagePainter
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.ui.LocalNavAnimatedVisibilityScope
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.VisibleImageRect
import com.akoshreyu.seiri.ui.clipImageRect
import com.akoshreyu.seiri.ui.sharedTransitionKey
import com.akoshreyu.seiri.ui.viewerImageRequest
import com.akoshreyu.seiri.ui.visibleImageRect
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState

/**
 * Full-page zoom gestures, with the shared element sized to the pixels on screen.
 * [rememberZoomableImageState] is kept for the life of this page, including the exit.
 * Telephoto's transformed bounds already include fit, pinch scale, and pan.
 */
@Composable
internal fun ZoomablePhoto(
    item: MediaItem,
    modifier: Modifier,
    shareKey: String?,
    onClick: () -> Unit,
) {
    val imageState = rememberZoomableImageState()
    val zoomState = imageState.zoomableState
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val running = LocalNavAnimatedVisibilityScope.current?.transition?.isRunning == true
    @Suppress("DEPRECATION")
    val transformed = zoomState.transformedContentBounds
    val live = photoRect(item, viewport, transformed)
    var frozen by remember(item.id) { mutableStateOf<VisibleImageRect?>(null) }
    SideEffect {
        if (running) {
            if (frozen == null) frozen = live
        } else if (frozen != null) {
            frozen = null
        }
    }
    val rect = if (running) frozen ?: live else live
    Box(modifier.onSizeChanged { viewport = it }) {
        if (rect != null && rect.width > 1f && rect.height > 1f) {
            SharedPhotoFrame(item, rect, shareKey)
        }
        val context = LocalContext.current
        val request = remember(item.id, item.dateModifiedMillis, item.contentUri) {
            viewerImageRequest(context, item)
        }
        ZoomableAsyncImage(
            model = request,
            contentDescription = item.displayName,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (running && rect != null) 0f else 1f }
                .then(if (rect == null) Modifier.sharedTransitionKey(shareKey) else Modifier),
            state = imageState,
            contentScale = ContentScale.Fit,
            onClick = { onClick() },
        )
    }
}

private fun photoRect(item: MediaItem, viewport: IntSize, transformed: Rect): VisibleImageRect? {
    if (viewport.width <= 0 || viewport.height <= 0) return null
    if (transformed.width > 1f && transformed.height > 1f) {
        return clipImageRect(
            containerWidth = viewport.width.toFloat(),
            containerHeight = viewport.height.toFloat(),
            unclippedLeft = transformed.left,
            unclippedTop = transformed.top,
            unclippedWidth = transformed.width,
            unclippedHeight = transformed.height,
        )
    }
    if (item.width <= 0 || item.height <= 0) return null
    return visibleImageRect(
        containerWidth = viewport.width.toFloat(),
        containerHeight = viewport.height.toFloat(),
        imageWidth = item.width.toFloat(),
        imageHeight = item.height.toFloat(),
    )
}

@Composable
internal fun FittedVideoThumb(
    item: MediaItem,
    modifier: Modifier,
    shareKey: String?,
) {
    if (item.width <= 0 || item.height <= 0) {
        MediaThumbnail(item, modifier.sharedTransitionKey(shareKey), ContentScale.Fit)
        return
    }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.onSizeChanged { viewport = it }) {
        val rect = if (viewport.width > 0 && viewport.height > 0) {
            visibleImageRect(
                viewport.width.toFloat(),
                viewport.height.toFloat(),
                item.width.toFloat(),
                item.height.toFloat(),
            )
        } else {
            null
        }
        if (rect == null || rect.width <= 1f || rect.height <= 1f) {
            MediaThumbnail(item, Modifier.fillMaxSize().sharedTransitionKey(shareKey), ContentScale.Fit)
        } else {
            val density = LocalDensity.current
            Box(
                Modifier
                    .offset { IntOffset(rect.left.toInt(), rect.top.toInt()) }
                    .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                    .sharedTransitionKey(shareKey),
            ) {
                MediaThumbnail(item, Modifier.fillMaxSize(), ContentScale.Fit)
            }
        }
    }
}

@Composable
private fun SharedPhotoFrame(
    item: MediaItem,
    rect: VisibleImageRect,
    shareKey: String?,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val request = remember(item.id, item.dateModifiedMillis, item.contentUri) {
        viewerImageRequest(context, item)
    }
    val painter = rememberAsyncImagePainter(model = request)
    Box(
        Modifier
            .offset { IntOffset(rect.left.toInt(), rect.top.toInt()) }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .sharedTransitionKey(shareKey)
            .clipToBounds(),
    ) {
        Image(
            painter = painter,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .offset {
                    IntOffset(
                        (rect.unclippedLeft - rect.left).toInt(),
                        (rect.unclippedTop - rect.top).toInt(),
                    )
                }
                .size(
                    with(density) { rect.unclippedWidth.toDp() },
                    with(density) { rect.unclippedHeight.toDp() },
                ),
        )
    }
}
