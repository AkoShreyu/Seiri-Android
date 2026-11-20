/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.ui.LocalNavAnimatedVisibilityScope
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.VisibleImageRect
import com.akoshreyu.seiri.ui.clipImageRect
import com.akoshreyu.seiri.ui.sharedTransitionKey
import com.akoshreyu.seiri.ui.viewerImageRequest
import com.akoshreyu.seiri.ui.visibleImageRect
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.DynamicZoomSpec
import me.saket.telephoto.zoomable.OverzoomEffect
import me.saket.telephoto.zoomable.ZoomLimit
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The current page reports its fitted-scale multiplier here. 1 is fit. */
internal val LocalViewerUserZoom = compositionLocalOf<((Float) -> Unit)?> { null }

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
    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current
    val dpi = LocalResources.current.displayMetrics.densityDpi
    val media = rememberUpdatedState(item)
    val zoomSpec = remember(dpi) {
        DynamicZoomSpec { inputs ->
            val current = media.value
            val imageW = if (current.width > 0) current.width.toFloat() else inputs.unscaledContentSize.width
            val imageH = if (current.height > 0) current.height.toFloat() else inputs.unscaledContentSize.height
            val viewW = inputs.paddedViewportBounds.width
            val viewH = inputs.paddedViewportBounds.height
            val unscaledW = inputs.unscaledContentSize.width
            val base = if (unscaledW > 0f) inputs.scaledContentBounds.width / unscaledW else 1f
            val fill = fillUserZoom(imageW, imageH, viewW, viewH)
            val maxUser = maxUserZoom(imageW, viewW, dpi, fill)
            ZoomSpec(
                maximum = ZoomLimit(telephotoMaxFactor(maxUser, base), OverzoomEffect.Disabled),
                minimum = ZoomLimit(1f, OverzoomEffect.Disabled),
            )
        }
    }
    val zoomableState = rememberZoomableState(zoomSpec = zoomSpec)
    val imageState = rememberZoomableImageState(zoomableState)
    val config = LocalConfiguration.current
    val initialViewport = remember(config, density) {
        with(density) {
            IntSize(config.screenWidthDp.dp.roundToPx(), config.screenHeightDp.dp.roundToPx())
        }
    }
    var viewport by remember { mutableStateOf(initialViewport) }
    val viewportState = rememberUpdatedState(viewport)
    val reportZoom = LocalViewerUserZoom.current
    val shareKeyState = rememberUpdatedState(shareKey)
    var latched by remember { mutableStateOf(false) }
    val latchedState = rememberUpdatedState(latched)
    val enterOutPx = with(density) { ViewerMotion.SNAP_ENTER_OUT_DP.dp.toPx() }
    val enterInPx = with(density) { ViewerMotion.SNAP_ENTER_IN_DP.dp.toPx() }
    val stickPx = with(density) { ViewerMotion.SNAP_STICK_DP.dp.toPx() }
    val doubleTap = remember {
        DoubleClickToZoomListener { state, centroid ->
            val transformation = state.contentTransformation
            if (!transformation.isSpecified) return@DoubleClickToZoomListener
            val startUser = transformation.scaleMetadata.userZoom
            val initial = transformation.scaleMetadata.initialScale
            val initialMax = max(initial.scaleX, initial.scaleY)
            if (initialMax <= 0f) return@DoubleClickToZoomListener
            val size = viewportState.value
            val current = media.value
            val targetUser = doubleTapUserZoom(
                userZoom = startUser,
                imageWidthPx = current.width.toFloat(),
                imageHeightPx = current.height.toFloat(),
                viewWidthPx = size.width.toFloat(),
                viewHeightPx = size.height.toFloat(),
            )
            val easing = Easing { t ->
                reciprocalLerpFraction(startUser, targetUser, FastOutSlowInEasing.transform(t))
            }
            state.zoomTo(
                zoomFactor = initialMax * targetUser,
                centroid = centroid,
                animationSpec = tween(durationMillis = ViewerMotion.DOUBLE_TAP_MS, easing = easing),
            )
        }
    }
    LaunchedEffect(zoomableState, enterOutPx, enterInPx, stickPx) {
        var previous: Float? = null
        snapshotFlow {
            val transformation = zoomableState.contentTransformation
            if (!transformation.isSpecified) null else transformation.scaleMetadata.userZoom
        }.collect { zoom ->
            if (zoom == null) return@collect
            if (shareKeyState.value != null) reportZoom?.invoke(zoom)
            val prior = previous
            previous = zoom
            val size = viewportState.value
            val current = media.value
            val longSide = fittedLongSidePx(
                current.width.toFloat(),
                current.height.toFloat(),
                size.width.toFloat(),
                size.height.toFloat(),
            )
            val snap = magneticSnap(zoom, longSide, latched, enterOutPx, enterInPx, stickPx)
            latched = snap.latched
            if (prior != null) {
                val viewW = size.width.toFloat()
                val fill = fillUserZoom(
                    current.width.toFloat(),
                    current.height.toFloat(),
                    viewW,
                    size.height.toFloat(),
                )
                val cap = maxUserZoom(current.width.toFloat(), viewW, dpi, fill)
                if (crossedZoomStop(prior, zoom, 1f) || crossedZoomStop(prior, zoom, cap)) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
            }
        }
    }
    val running = LocalNavAnimatedVisibilityScope.current?.transition?.isRunning == true
    val pose = LocalDismissPose.current
    val bakePose = LocalBakeDismissPose.current || running
    @Suppress("DEPRECATION")
    val transformed = zoomableState.transformedContentBounds
    val live = photoRect(item, viewport, transformed)
    val exitRect = if (live == null) {
        null
    } else {
        exitPhotoRect(live, pose, bakePose, viewport.width.toFloat(), viewport.height.toFloat())
    }
    var frozen by remember(item.id) { mutableStateOf<VisibleImageRect?>(null) }
    SideEffect {
        if (running) {
            if (frozen == null) frozen = exitRect
        } else if (frozen != null) {
            frozen = null
        }
    }
    // Handoff already uses the dragged exit rect. Freeze it once the shared transition
    // is running so a later pose change cannot pull the shrink back to fit.
    val rect = if (running && frozen != null) frozen else exitRect
    Box(
        modifier
            .onSizeChanged { viewport = it }
            .pointerInput(zoomableState) {
                val input = this
                coroutineScope {
                    val scope = this
                    input.awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.none { it.pressed }) break
                        }
                        if (!latchedState.value || zoomableState.isAnimationRunning) return@awaitEachGesture
                        val transformation = zoomableState.contentTransformation
                        if (!transformation.isSpecified) return@awaitEachGesture
                        val user = transformation.scaleMetadata.userZoom
                        if (abs(user - 1f) <= ViewerMotion.FIT_EPSILON) return@awaitEachGesture
                        val initial = transformation.scaleMetadata.initialScale
                        val initialMax = max(initial.scaleX, initial.scaleY)
                        if (initialMax <= 0f) return@awaitEachGesture
                        scope.launch {
                            zoomableState.zoomTo(
                                zoomFactor = initialMax,
                                animationSpec = spring(stiffness = 380f, dampingRatio = 0.8f),
                            )
                        }
                    }
                }
            },
    ) {
        if (rect != null && rect.width > 1f && rect.height > 1f) {
            SharedPhotoFrame(item, rect, shareKey)
        }
        val request = remember(item.id, item.dateModifiedMillis, item.contentUri) {
            viewerImageRequest(context, item)
        }
        ZoomableAsyncImage(
            model = request,
            contentDescription = item.displayName,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (bakePose && rect != null) 0f else 1f }
                .then(if (rect == null) Modifier.sharedTransitionKey(shareKey) else Modifier),
            state = imageState,
            contentScale = ContentScale.Fit,
            onClick = { onClick() },
            onDoubleClick = doubleTap,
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
    val running = LocalNavAnimatedVisibilityScope.current?.transition?.isRunning == true
    val pose = LocalDismissPose.current
    val bakePose = LocalBakeDismissPose.current || running
    Box(modifier.onSizeChanged { viewport = it }) {
        val fitted = if (viewport.width > 0 && viewport.height > 0) {
            visibleImageRect(
                viewport.width.toFloat(),
                viewport.height.toFloat(),
                item.width.toFloat(),
                item.height.toFloat(),
            )
        } else {
            null
        }
        val rect = if (fitted == null) {
            null
        } else {
            exitPhotoRect(fitted, pose, bakePose, viewport.width.toFloat(), viewport.height.toFloat())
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
