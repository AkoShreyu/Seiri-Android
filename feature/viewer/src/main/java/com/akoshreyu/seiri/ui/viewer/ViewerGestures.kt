/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import androidx.compose.ui.geometry.Rect
import com.akoshreyu.seiri.ui.VisibleImageRect
import com.akoshreyu.seiri.ui.visibleImageRect
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Numbers from the Photos one-up spec. Pure, so the gesture tests can lock them. */
internal object ViewerMotion {
    const val DISMISS_DISTANCE_DP = 60f
    const val DISMISS_SCALE_DROP = 0.15f
    const val DISMISS_COMMIT_T = 0.5f
    const val DISMISS_SETTLE_MS = 150
    const val DISMISS_FLING_PX_PER_SEC = 450f
    const val DISMISS_FAST_THROW = 1.25f
    const val DOUBLE_TAP_ZOOM = 2.5f

    /** Long side / short side. A real panorama, not merely wider than the screen. */
    const val PANORAMA_MIN_RATIO = 2f
    const val DOUBLE_TAP_MS = 250
    const val FIT_EPSILON = 0.001f
    const val PAGE_GAP_DP = 24
    const val FLING_DISTANCE_DP = 25f
    const val FLING_VELOCITY_DP_PER_SEC = 400f
    const val SNAP_POSITIONAL_THRESHOLD = 0.4f
    const val SETTLE_CAP_MS = 600
    const val DISTANCE_INFLUENCE = 0.47123894f
    const val SHEET_SETTLE_MS = 225
    const val SHEET_VELOCITY_PX_PER_SEC = 10f
    const val SHEET_HALF = 0.5f
    const val SHEET_CONE_MIN_DEG = -120.0
    const val SHEET_CONE_MAX_DEG = -60.0
    const val PHOTO_STRIP_WIDTH_FACTOR = 1.7777778f
    const val LANDSCAPE_PHOTO_FRACTION = 0.33333334f
    const val SHEET_SHADOW_DP = 132
    const val SHEET_HEADER_DP = 48
    const val SHEET_HEADER_PADDING_DP = 16
    const val MAX_ZOOM_PIXELS_PER_INCH = 150f
    const val MAX_ZOOM_FLOOR = 2f
    const val MAX_ZOOM_NO_IMAGE = 12f
    const val SNAP_ENTER_OUT_DP = 8f
    const val SNAP_ENTER_IN_DP = 14f
    const val SNAP_STICK_DP = 4f
}

internal fun isAtFit(userZoom: Float): Boolean =
    abs(userZoom - 1f) <= ViewerMotion.FIT_EPSILON

/** `t` in 0..1 from the finger's straight-line travel over 60 dp. */
internal fun dismissTravel(distancePx: Float, normalizerPx: Float): Float {
    if (normalizerPx <= 0f || distancePx <= 0f) return 0f
    return (distancePx / normalizerPx).coerceIn(0f, 1f)
}

internal fun dismissScale(t: Float): Float =
    1f - ViewerMotion.DISMISS_SCALE_DROP * t.coerceIn(0f, 1f)

internal fun dismissChrome(t: Float): Float = 1f - t.coerceIn(0f, 1f)

/** Past halfway (30 dp when travel is straight). Exactly 0.5 snaps back. */
internal fun dismissCommits(t: Float): Boolean = t > ViewerMotion.DISMISS_COMMIT_T

/**
 * A committed swipe closes from the finger's pose. The shared shrink is the only exit,
 * so the off-screen throw is not played and the pose is not restored to fit first.
 */
internal fun dismissKeepsDraggedPose(settle: DismissSettle): Boolean = settle.dismiss

/** While the pose is baked into the shared-element layout, the drag layer must not stack on it. */
internal fun dismissLayerPose(pose: DismissPose, placeAtDragPose: Boolean): DismissPose =
    if (placeAtDragPose) DismissPoseRest else pose

/**
 * Scale around the page center (the drag layer's pivot), then add the finger translation.
 * The result is unclipped so a photo that has crossed the page edge keeps its full rect.
 */
internal fun dismissVisualRect(
    rect: VisibleImageRect,
    pose: DismissPose,
    pivotX: Float,
    pivotY: Float,
): VisibleImageRect {
    val scale = pose.scale
    val left = pivotX + (rect.unclippedLeft - pivotX) * scale + pose.translationX
    val top = pivotY + (rect.unclippedTop - pivotY) * scale + pose.translationY
    val width = rect.unclippedWidth * scale
    val height = rect.unclippedHeight * scale
    return VisibleImageRect(
        left = left,
        top = top,
        width = width,
        height = height,
        unclippedLeft = left,
        unclippedTop = top,
        unclippedWidth = width,
        unclippedHeight = height,
    )
}

/**
 * Drag draws through a graphics layer. For the handoff frame and the exit after it, that
 * layer is removed and the shared element is placed on this rect so the shrink starts at the finger.
 */
internal fun exitPhotoRect(
    fitted: VisibleImageRect,
    pose: DismissPose,
    placeAtDragPose: Boolean,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
): VisibleImageRect {
    if (!placeAtDragPose || pose == DismissPoseRest) return fitted
    return dismissVisualRect(
        fitted,
        pose,
        viewportWidthPx * pose.pivotFractionX,
        viewportHeightPx * pose.pivotFractionY,
    )
}

internal enum class DismissEasing { FastOutSlowIn, LinearOutSlowIn }

internal data class DismissSettle(
    val dismiss: Boolean,
    val easing: DismissEasing,
    val translationX: Float,
    val translationY: Float,
    val scale: Float,
    val alpha: Float,
    val chrome: Float,
)

/**
 * Velocity above 450 px/s throws to 1.25× the screen height with linear-out-slow-in.
 * At or below that, fast-out-slow-in stops at the bottom edge. Snap-back targets the fit pose.
 */
internal fun dismissSettle(
    t: Float,
    velocityYPxPerSec: Float,
    screenHeightPx: Float,
): DismissSettle {
    val dismiss = dismissCommits(t)
    val fast = velocityYPxPerSec > ViewerMotion.DISMISS_FLING_PX_PER_SEC
    val easing = if (fast) DismissEasing.LinearOutSlowIn else DismissEasing.FastOutSlowIn
    if (!dismiss) {
        return DismissSettle(
            dismiss = false,
            easing = easing,
            translationX = 0f,
            translationY = 0f,
            scale = 1f,
            alpha = 1f,
            chrome = 1f,
        )
    }
    val throwY = if (fast) screenHeightPx * ViewerMotion.DISMISS_FAST_THROW else screenHeightPx
    return DismissSettle(
        dismiss = true,
        easing = easing,
        translationX = 0f,
        translationY = throwY,
        scale = dismissScale(1f),
        alpha = 0f,
        chrome = 0f,
    )
}

/**
 * Translation and scale sample the easing at `progress / 3`, then stretch that first third
 * so a 0→1 progress still lands on the target. Alpha and chrome stay linear in [progress].
 */
internal fun dismissSpatial(
    progress: Float,
    from: Float,
    to: Float,
    easing: (Float) -> Float,
): Float {
    val clamped = progress.coerceIn(0f, 1f)
    val end = easing(1f / 3f)
    val raw = easing(clamped / 3f)
    val fraction = if (end == 0f) clamped else (raw / end).coerceIn(0f, 1f)
    return from + (to - from) * fraction
}

internal fun dismissLinear(progress: Float, from: Float, to: Float): Float {
    val clamped = progress.coerceIn(0f, 1f)
    return from + (to - from) * clamped
}

internal fun fillUserZoom(
    imageWidthPx: Float,
    imageHeightPx: Float,
    viewWidthPx: Float,
    viewHeightPx: Float,
): Float {
    if (imageWidthPx <= 0f || imageHeightPx <= 0f || viewWidthPx <= 0f || viewHeightPx <= 0f) {
        return ViewerMotion.DOUBLE_TAP_ZOOM
    }
    val fit = min(viewWidthPx / imageWidthPx, viewHeightPx / imageHeightPx)
    if (fit <= 0f) return ViewerMotion.DOUBLE_TAP_ZOOM
    val fittedW = imageWidthPx * fit
    val fittedH = imageHeightPx * fit
    if (fittedW <= 0f || fittedH <= 0f) return ViewerMotion.DOUBLE_TAP_ZOOM
    return max(viewWidthPx / fittedW, viewHeightPx / fittedH)
}

/** Long side at least twice the short side. Ordinary 3:2, 4:3, and 16:9 photos are not panoramas. */
internal fun isPanorama(imageWidthPx: Float, imageHeightPx: Float): Boolean {
    if (imageWidthPx <= 0f || imageHeightPx <= 0f) return false
    val longSide = max(imageWidthPx, imageHeightPx)
    val shortSide = min(imageWidthPx, imageHeightPx)
    if (shortSide <= 0f) return false
    return longSide / shortSide >= ViewerMotion.PANORAMA_MIN_RATIO
}

/** User zoom after a double tap. 1 is fit. Above fit, the tap returns to fit. */
internal fun doubleTapUserZoom(
    userZoom: Float,
    imageWidthPx: Float,
    imageHeightPx: Float,
    viewWidthPx: Float,
    viewHeightPx: Float,
): Float {
    if (!isAtFit(userZoom)) return 1f
    if (isPanorama(imageWidthPx, imageHeightPx)) {
        return fillUserZoom(imageWidthPx, imageHeightPx, viewWidthPx, viewHeightPx)
    }
    return ViewerMotion.DOUBLE_TAP_ZOOM
}

/** Displayed scale when fast-out-slow-in has already been applied to [eased]. */
internal fun reciprocalScale(start: Float, end: Float, eased: Float): Float {
    if (start <= 0f || end <= 0f) return end
    val t = eased.coerceIn(0f, 1f)
    val inv = (1f / start) + ((1f / end) - (1f / start)) * t
    if (inv == 0f) return end
    return 1f / inv
}

/** Fraction for a linear lerp of user-zoom that matches [reciprocalScale]. */
internal fun reciprocalLerpFraction(start: Float, end: Float, eased: Float): Float {
    if (start == end) return eased.coerceIn(0f, 1f)
    return (reciprocalScale(start, end, eased) - start) / (end - start)
}

/** Multiplier on the fitted rect. No image size → 12. Otherwise max(2, 150 dpi cap, fill). */
internal fun maxUserZoom(
    imageWidthPx: Float,
    viewWidthPx: Float,
    densityDpi: Int,
    fillScale: Float,
): Float {
    val fill = if (fillScale.isFinite() && fillScale > 0f) fillScale else 1f
    if (imageWidthPx <= 0f || viewWidthPx <= 0f || densityDpi <= 0) {
        return max(ViewerMotion.MAX_ZOOM_NO_IMAGE, fill)
    }
    val inches = viewWidthPx / densityDpi.toFloat()
    if (inches <= 0f) return max(ViewerMotion.MAX_ZOOM_NO_IMAGE, fill)
    val dpiCap = imageWidthPx / (inches * ViewerMotion.MAX_ZOOM_PIXELS_PER_INCH)
    return max(max(dpiCap, ViewerMotion.MAX_ZOOM_FLOOR), fill)
}

/** Telephoto's max factor is relative to the original pixels, not the fitted rect. */
internal fun telephotoMaxFactor(maxUserZoom: Float, baseScale: Float): Float {
    val base = if (baseScale.isFinite() && baseScale > 0f) baseScale else 1f
    return maxUserZoom * base
}

internal fun fittedLongSidePx(
    imageWidthPx: Float,
    imageHeightPx: Float,
    viewWidthPx: Float,
    viewHeightPx: Float,
): Float {
    if (imageWidthPx <= 0f || imageHeightPx <= 0f || viewWidthPx <= 0f || viewHeightPx <= 0f) {
        return max(viewWidthPx, viewHeightPx)
    }
    val fit = min(viewWidthPx / imageWidthPx, viewHeightPx / imageHeightPx)
    return max(imageWidthPx * fit, imageHeightPx * fit)
}

internal data class MagneticSnap(val latched: Boolean, val targetUserZoom: Float?)

/**
 * Enter the 1× magnet between +8 dp and −14 dp on the long fitted side (both edges, so ×2).
 * Once latched, ±4 dp on that side keeps the stick.
 */
internal fun magneticSnap(
    userZoom: Float,
    longSidePx: Float,
    latched: Boolean,
    enterOutPx: Float,
    enterInPx: Float,
    stickPx: Float,
): MagneticSnap {
    if (longSidePx <= 0f) return MagneticSnap(latched, null)
    val upperEnter = (longSidePx + 2f * enterOutPx) / longSidePx
    val lowerEnter = (longSidePx - 2f * enterInPx) / longSidePx
    val stick = 2f * stickPx / longSidePx
    if (!latched) {
        if (userZoom in lowerEnter..upperEnter && abs(userZoom - 1f) > ViewerMotion.FIT_EPSILON) {
            return MagneticSnap(true, 1f)
        }
        return MagneticSnap(false, null)
    }
    if (userZoom < 1f - stick || userZoom > 1f + stick) return MagneticSnap(false, null)
    val target = if (abs(userZoom - 1f) <= ViewerMotion.FIT_EPSILON) null else 1f
    return MagneticSnap(true, target)
}

internal fun crossedZoomStop(previous: Float, current: Float, stop: Float): Boolean {
    if (previous == current) return false
    val before = previous - stop
    val after = current - stop
    if (before == 0f || after == 0f) return before != after
    return before * after < 0f
}

internal fun pagerFlingCommits(
    distancePx: Float,
    velocityPxPerSec: Float,
    minDistancePx: Float,
    minVelocityPx: Float,
): Boolean = abs(distancePx) > minDistancePx && abs(velocityPxPerSec) > minVelocityPx

/** 0.4 forward. The 0.6 back bias is the same 40% measured from the other side. */
internal fun pagerPositionalCommits(
    offsetFraction: Float,
    threshold: Float = ViewerMotion.SNAP_POSITIONAL_THRESHOLD,
): Boolean = abs(offsetFraction) > threshold

internal fun viewPagerSettleDurationMillis(
    dxPx: Float,
    velocityPxPerSec: Float,
    pageWidthPx: Float,
    pageMarginPx: Float,
): Int {
    if (pageWidthPx <= 0f) return 0
    if (velocityPxPerSec == 0f) {
        val denom = pageWidthPx + pageMarginPx
        if (denom <= 0f) return 0
        return ((abs(dxPx) / denom + 1f) * 100f).roundToInt().coerceAtMost(ViewerMotion.SETTLE_CAP_MS)
    }
    val half = pageWidthPx / 2f
    val ratio = (abs(dxPx) / pageWidthPx).coerceAtMost(1f)
    val influence = sin((ratio - 0.5f) * ViewerMotion.DISTANCE_INFLUENCE)
    val distance = abs(half + influence * half)
    val millis = (distance / abs(velocityPxPerSec) * 1000f).roundToInt() * 4
    return millis.coerceAtMost(ViewerMotion.SETTLE_CAP_MS)
}

internal fun quinticEaseOut(t: Float): Float {
    val u = t - 1f
    return u * u * u * u * u + 1f
}

internal enum class SheetTarget { Expand, Collapse }

/** Positive Y collapses. Under 10 px/s, halfway decides. */
internal fun sheetSettle(slideOffset: Float, velocityYPxPerSec: Float): SheetTarget {
    if (abs(velocityYPxPerSec) < ViewerMotion.SHEET_VELOCITY_PX_PER_SEC) {
        return if (slideOffset > ViewerMotion.SHEET_HALF) SheetTarget.Expand else SheetTarget.Collapse
    }
    return if (velocityYPxPerSec > 0f) SheetTarget.Collapse else SheetTarget.Expand
}

/** 0 collapsed … 1 expanded, from the sheet's top offset. */
internal fun sheetSlideOffset(offsetPx: Float, expandedPx: Float, hiddenPx: Float): Float {
    val span = hiddenPx - expandedPx
    if (span == 0f) return 0f
    return ((hiddenPx - offsetPx) / span).coerceIn(0f, 1f)
}

/** Straight up is −90°. The drag is accepted inside ±30° of that, one finger, at fit, past slop. */
internal fun openingDragAccepted(
    dx: Float,
    dy: Float,
    pastSlop: Boolean,
    atFit: Boolean,
    pointerCount: Int,
): Boolean {
    if (!pastSlop || !atFit || pointerCount != 1) return false
    val degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
    return degrees in ViewerMotion.SHEET_CONE_MIN_DEG..ViewerMotion.SHEET_CONE_MAX_DEG
}

/** Portrait keeps a 16:9 band plus the status bar. Landscape keeps about the top third. */
internal fun photoStripHeightPx(
    screenWidthPx: Int,
    screenHeightPx: Int,
    statusBarPx: Int,
    portrait: Boolean,
): Int {
    val band = if (portrait) {
        (screenWidthPx / ViewerMotion.PHOTO_STRIP_WIDTH_FACTOR).roundToInt()
    } else {
        (screenHeightPx * ViewerMotion.LANDSCAPE_PHOTO_FRACTION).roundToInt()
    }
    return band + statusBarPx.coerceAtLeast(0)
}

/**
 * Calculates the [DismissPose] that scales and positions the fitted photo directly
 * over the gallery thumbnail [thumb] on screen.
 */
internal fun thumbnailDismissPose(
    thumb: Rect,
    viewportWidth: Float,
    viewportHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
): DismissPose {
    if (viewportWidth <= 0f || viewportHeight <= 0f) return DismissPose(scale = 0.8f, alpha = 0f, chrome = 0f)
    val imgW = if (imageWidth > 0f) imageWidth else thumb.width
    val imgH = if (imageHeight > 0f) imageHeight else thumb.height
    val fitted = visibleImageRect(viewportWidth, viewportHeight, imgW, imgH)
    val thumbAspect = thumb.width / thumb.height.coerceAtLeast(1f)
    val imgAspect = imgW / imgH.coerceAtLeast(1f)
    val isSquareCropped = abs(thumb.width - thumb.height) < 2f && abs(thumbAspect - imgAspect) > 0.05f

    val scale = if (isSquareCropped) {
        maxOf(thumb.width / fitted.width, thumb.height / fitted.height).coerceIn(0.02f, 2f)
    } else {
        if (fitted.width > 0f) (thumb.width / fitted.width).coerceIn(0.02f, 2f) else 0.25f
    }
    val transX = (thumb.left + thumb.width / 2f) - (viewportWidth / 2f)
    val transY = (thumb.top + thumb.height / 2f) - (viewportHeight / 2f)
    val cropW = if (isSquareCropped) thumb.width / scale else viewportWidth
    val cropH = if (isSquareCropped) thumb.height / scale else viewportHeight
    return DismissPose(
        translationX = transX,
        translationY = transY,
        scale = scale,
        alpha = 1f,
        chrome = 0f,
        rotationZ = 0f,
        pivotFractionX = 0.5f,
        pivotFractionY = 0.5f,
        cropWidth = cropW,
        cropHeight = cropH,
    )
}

/** Linearly interpolates between two [DismissPose] values. */
internal fun lerpPose(start: DismissPose, end: DismissPose, fraction: Float): DismissPose {
    val f = fraction.coerceIn(0f, 1f)
    return DismissPose(
        translationX = start.translationX + (end.translationX - start.translationX) * f,
        translationY = start.translationY + (end.translationY - start.translationY) * f,
        scale = start.scale + (end.scale - start.scale) * f,
        alpha = start.alpha + (end.alpha - start.alpha) * f,
        chrome = start.chrome + (end.chrome - start.chrome) * f,
        rotationZ = start.rotationZ + (end.rotationZ - start.rotationZ) * f,
        pivotFractionX = start.pivotFractionX + (end.pivotFractionX - start.pivotFractionX) * f,
        pivotFractionY = start.pivotFractionY + (end.pivotFractionY - start.pivotFractionY) * f,
        cropWidth = start.cropWidth + (end.cropWidth - start.cropWidth) * f,
        cropHeight = start.cropHeight + (end.cropHeight - start.cropHeight) * f,
    )
}

