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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ViewerGesturesTest {
    private fun draggedPose() = DismissPose(translationX = 4f, translationY = 80f, scale = 0.9f, chrome = 0.4f)

    @Test
    fun dismissTravelClampsAtSixtyDpAndScaleBottomsAtPointEightFive() {
        assertEquals(0f, dismissTravel(0f, 60f), 0f)
        assertEquals(0.5f, dismissTravel(30f, 60f), 1e-5f)
        assertEquals(1f, dismissTravel(60f, 60f), 1e-5f)
        assertEquals(1f, dismissTravel(120f, 60f), 1e-5f)
        assertEquals(0.85f, dismissScale(1f), 1e-5f)
        assertEquals(1f, dismissScale(0f), 1e-5f)
        assertEquals(0f, dismissChrome(1f), 1e-5f)
        assertEquals(0.5f, dismissChrome(0.5f), 1e-5f)
    }

    @Test
    fun dismissCommitsOnlyPastHalfAndFlingPicksTheThrow() {
        assertFalse(dismissCommits(0.5f))
        assertTrue(dismissCommits(0.5001f))
        val slow = dismissSettle(0.8f, velocityYPxPerSec = 450f, screenHeightPx = 1000f)
        assertTrue(slow.dismiss)
        assertEquals(DismissEasing.FastOutSlowIn, slow.easing)
        assertEquals(1000f, slow.translationY, 0f)
        assertEquals(0f, slow.alpha, 0f)
        assertEquals(0.85f, slow.scale, 1e-5f)
        val fast = dismissSettle(0.8f, velocityYPxPerSec = 451f, screenHeightPx = 1000f)
        assertEquals(DismissEasing.LinearOutSlowIn, fast.easing)
        assertEquals(1250f, fast.translationY, 0f)
        val back = dismissSettle(0.5f, velocityYPxPerSec = 900f, screenHeightPx = 1000f)
        assertFalse(back.dismiss)
        assertEquals(0f, back.translationY, 0f)
        assertEquals(1f, back.scale, 0f)
        assertEquals(1f, back.chrome, 0f)
        assertEquals(DismissEasing.LinearOutSlowIn, back.easing)
    }

    @Test
    fun committedSwipeKeepsTheDraggedPoseForTheSharedExit() {
        val close = dismissSettle(0.8f, velocityYPxPerSec = 900f, screenHeightPx = 2000f)
        assertTrue(dismissKeepsDraggedPose(close))
        assertEquals(DismissPoseRest, dismissLayerPose(draggedPose(), placeAtDragPose = true))
        val snap = dismissSettle(0.2f, velocityYPxPerSec = 0f, screenHeightPx = 2000f)
        assertFalse(dismissKeepsDraggedPose(snap))
        assertEquals(draggedPose(), dismissLayerPose(draggedPose(), placeAtDragPose = false))
    }

    @Test
    fun exitRectStartsAtTheDraggedPhotoAndIgnoresThePoseUntilTheTransition() {
        val fitted = VisibleImageRect(
            left = 80f,
            top = 200f,
            width = 200f,
            height = 400f,
            unclippedLeft = 80f,
            unclippedTop = 200f,
            unclippedWidth = 200f,
            unclippedHeight = 400f,
        )
        val pose = DismissPose(translationX = 10f, translationY = 220f, scale = 0.5f, chrome = 0.2f)
        assertEquals(fitted, exitPhotoRect(fitted, pose, placeAtDragPose = false, 360f, 800f))
        assertEquals(fitted, exitPhotoRect(fitted, DismissPoseRest, placeAtDragPose = true, 360f, 800f))
        // Page center is the drag pivot: (180, 400). Scale 0.5, then translate (10, 220).
        val moved = exitPhotoRect(fitted, pose, placeAtDragPose = true, viewportWidthPx = 360f, viewportHeightPx = 800f)
        assertEquals(140f, moved.left, 1e-3f)
        assertEquals(520f, moved.top, 1e-3f)
        assertEquals(100f, moved.width, 1e-3f)
        assertEquals(200f, moved.height, 1e-3f)
        assertEquals(moved.left, moved.unclippedLeft, 0f)
        assertEquals(moved.top, moved.unclippedTop, 0f)
    }

    @Test
    fun dismissSpatialUsesTheFirstThirdAndStillReachesTheTarget() {
        val linear: (Float) -> Float = { it }
        assertEquals(10f, dismissSpatial(0f, 10f, 40f, linear), 0f)
        assertEquals(40f, dismissSpatial(1f, 10f, 40f, linear), 1e-4f)
        assertEquals(25f, dismissSpatial(0.5f, 10f, 40f, linear), 1e-4f)
        val squared: (Float) -> Float = { it * it }
        val mid = dismissSpatial(0.5f, 0f, 30f, squared)
        val expected = 30f * ((0.5f / 3f) * (0.5f / 3f)) / ((1f / 3f) * (1f / 3f))
        assertEquals(expected, mid, 1e-4f)
        assertEquals(12f, dismissLinear(0.4f, 0f, 30f), 1e-4f)
    }

    @Test
    fun doubleTapUsesFillOnlyWhenTheLongSideIsAtLeastTwiceTheShortSide() {
        // 9:16 on a tall phone is wider than the screen and still gets 2.5, not ~1.25 fill.
        assertFalse(isPanorama(1080f, 1920f))
        assertEquals(2.5f, doubleTapUserZoom(1f, 1080f, 1920f, 1080f, 2400f), 1e-3f)
        assertEquals(2.5f, doubleTapUserZoom(1f, 1600f, 1200f, 1080f, 2400f), 1e-3f)
        assertEquals(2.5f, doubleTapUserZoom(1f, 1920f, 1080f, 1080f, 2400f), 1e-3f)
        assertFalse(isPanorama(1999f, 1000f))
        assertTrue(isPanorama(2000f, 1000f))
        assertTrue(isPanorama(1000f, 2000f))
        val fill = doubleTapUserZoom(1f, 4000f, 1000f, 1000f, 2000f)
        assertEquals(8f, fill, 1e-3f)
        assertEquals(1f, doubleTapUserZoom(fill, 4000f, 1000f, 1000f, 2000f), 0f)
        assertEquals(1f, doubleTapUserZoom(2.5f, 1080f, 1920f, 1080f, 2400f), 0f)
    }

    @Test
    fun reciprocalScaleChangesSizeSteadily() {
        assertEquals(1f, reciprocalScale(1f, 2.5f, 0f), 1e-5f)
        assertEquals(2.5f, reciprocalScale(1f, 2.5f, 1f), 1e-5f)
        val mid = reciprocalScale(1f, 2.5f, 0.5f)
        assertEquals(1f / 0.7f, mid, 1e-4f)
        assertTrue(mid < 1.75f)
        val fraction = reciprocalLerpFraction(1f, 2.5f, 0.5f)
        assertEquals((mid - 1f) / 1.5f, fraction, 1e-4f)
        assertEquals(0.4f, reciprocalLerpFraction(2f, 2f, 0.4f), 0f)
    }

    @Test
    fun maxZoomUsesOneHundredFiftyDpiAndNeverDropsTheFloorOrTheFill() {
        val inches = 1000f / 400f
        val expected = 3000f / (inches * 150f)
        assertEquals(expected, maxUserZoom(3000f, 1000f, 400, fillScale = 1.2f), 1e-3f)
        assertEquals(2f, maxUserZoom(100f, 1000f, 400, fillScale = 1f), 1e-4f)
        assertEquals(4f, maxUserZoom(100f, 1000f, 400, fillScale = 4f), 1e-4f)
        assertEquals(12f, maxUserZoom(0f, 1000f, 400, fillScale = 1f), 0f)
        assertEquals(8f, telephotoMaxFactor(4f, baseScale = 2f), 0f)
    }

    @Test
    fun magneticSnapLatchesInsideTheEnterBandAndReleasesOutsideTheStick() {
        val longSide = 1000f
        val entered = magneticSnap(1.01f, longSide, latched = false, enterOutPx = 8f, enterInPx = 14f, stickPx = 4f)
        assertTrue(entered.latched)
        assertEquals(1f, entered.targetUserZoom)
        val outside = magneticSnap(1.05f, longSide, latched = false, enterOutPx = 8f, enterInPx = 14f, stickPx = 4f)
        assertFalse(outside.latched)
        assertNull(outside.targetUserZoom)
        val held = magneticSnap(1.005f, longSide, latched = true, enterOutPx = 8f, enterInPx = 14f, stickPx = 4f)
        assertTrue(held.latched)
        val released = magneticSnap(1.02f, longSide, latched = true, enterOutPx = 8f, enterInPx = 14f, stickPx = 4f)
        assertFalse(released.latched)
        assertTrue(crossedZoomStop(0.9f, 1.1f, 1f))
        assertFalse(crossedZoomStop(1.2f, 1.4f, 1f))
        assertTrue(crossedZoomStop(1.2f, 2f, 2f))
    }

    @Test
    fun pagerFlingNeedsBothDistanceAndSpeedAndSlowDragsUseFortyPercent() {
        val minD = 25f
        val minV = 400f
        assertFalse(pagerFlingCommits(24f, 5000f, minD, minV))
        assertFalse(pagerFlingCommits(80f, 400f, minD, minV))
        assertTrue(pagerFlingCommits(26f, 401f, minD, minV))
        assertFalse(pagerPositionalCommits(0.4f))
        assertTrue(pagerPositionalCommits(0.41f))
        assertTrue(pagerPositionalCommits(-0.41f))
        assertFalse(pagerPositionalCommits(-0.2f))
    }

    @Test
    fun settleDurationMatchesTheViewPagerFormulaAndCapsAtSixHundred() {
        assertEquals(145, viewPagerSettleDurationMillis(100f, 0f, 200f, 20f))
        assertEquals(400, viewPagerSettleDurationMillis(100f, 1000f, 200f, 20f))
        assertEquals(600, viewPagerSettleDurationMillis(100f, 10f, 200f, 20f))
        assertEquals(0f, quinticEaseOut(0f), 0f)
        assertEquals(1f, quinticEaseOut(1f), 1e-5f)
        assertTrue(quinticEaseOut(0.5f) > 0.5f)
    }

    @Test
    fun infoSheetConeHalfwayAndPhotoStrip() {
        assertTrue(openingDragAccepted(0f, -40f, pastSlop = true, atFit = true, pointerCount = 1))
        assertTrue(openingDragAccepted(0.5f, -2f, pastSlop = true, atFit = true, pointerCount = 1))
        assertFalse(openingDragAccepted(2f, -0.5f, pastSlop = true, atFit = true, pointerCount = 1))
        assertFalse(openingDragAccepted(0f, 40f, pastSlop = true, atFit = true, pointerCount = 1))
        assertFalse(openingDragAccepted(0f, -40f, pastSlop = false, atFit = true, pointerCount = 1))
        assertFalse(openingDragAccepted(0f, -40f, pastSlop = true, atFit = false, pointerCount = 1))
        assertFalse(openingDragAccepted(0f, -40f, pastSlop = true, atFit = true, pointerCount = 2))
        assertEquals(SheetTarget.Collapse, sheetSettle(0.5f, 0f))
        assertEquals(SheetTarget.Expand, sheetSettle(0.51f, 0f))
        assertEquals(SheetTarget.Collapse, sheetSettle(0.1f, -9.9f))
        assertEquals(SheetTarget.Expand, sheetSettle(0.6f, -9.9f))
        assertEquals(SheetTarget.Collapse, sheetSettle(0.9f, 10f))
        assertEquals(SheetTarget.Expand, sheetSettle(0.1f, -10f))
        assertEquals(0.25f, sheetSlideOffset(75f, expandedPx = 0f, hiddenPx = 100f), 1e-5f)
        val portrait = photoStripHeightPx(1080, 2400, statusBarPx = 80, portrait = true)
        assertEquals((1080f / 1.7777778f).let { kotlin.math.round(it).toInt() } + 80, portrait)
        val landscape = photoStripHeightPx(2400, 1080, statusBarPx = 40, portrait = false)
        assertEquals((1080f * 0.33333334f).let { kotlin.math.round(it).toInt() } + 40, landscape)
        assertTrue(abs(portrait - (608 + 80)) <= 1)
    }

    @Test
    fun thumbnailDismissPoseCalculatesCropForSquareGrid() {
        // Square thumb (360x360), portrait image (1080x1920) in viewport (1080x2400)
        val squareThumb = Rect(left = 0f, top = 200f, right = 360f, bottom = 560f)
        val pose = thumbnailDismissPose(
            thumb = squareThumb,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            imageWidth = 1080f,
            imageHeight = 1920f,
        )
        // fitted is 1080x1920. scale = maxOf(360/1080, 360/1920) = 360/1080 = 0.33333334
        assertEquals(360f / 1080f, pose.scale, 1e-4f)
        assertEquals(1080f, pose.cropWidth, 1e-4f)
        assertEquals(1080f, pose.cropHeight, 1e-4f)
        assertEquals(0.5f, pose.pivotFractionX, 0f)
        assertEquals(0.5f, pose.pivotFractionY, 0f)
    }

    @Test
    fun thumbnailDismissPosePreservesNaturalAspectForMasonryAndRiver() {
        // Masonry thumb with same aspect ratio as portrait image (500 x 888.88)
        val masonryThumb = Rect(left = 0f, top = 200f, right = 500f, bottom = 1088.8889f)
        val pose = thumbnailDismissPose(
            thumb = masonryThumb,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            imageWidth = 1080f,
            imageHeight = 1920f,
        )
        // No square crop: cropWidth and cropHeight are viewportWidth and viewportHeight
        assertEquals(500f / 1080f, pose.scale, 1e-4f)
        assertEquals(1080f, pose.cropWidth, 0f)
        assertEquals(2400f, pose.cropHeight, 0f)
    }

    @Test
    fun lerpPoseInterpolatesAllFieldsIncludingCrop() {
        val start = DismissPose(
            translationX = 0f,
            translationY = 100f,
            scale = 0.8f,
            alpha = 0.5f,
            chrome = 0.2f,
            rotationZ = 30f,
            cropWidth = 1080f,
            cropHeight = 2400f,
        )
        val end = DismissPose(
            translationX = 200f,
            translationY = 500f,
            scale = 0.4f,
            alpha = 1f,
            chrome = 0f,
            rotationZ = 0f,
            cropWidth = 600f,
            cropHeight = 600f,
        )
        val mid = lerpPose(start, end, 0.5f)
        assertEquals(100f, mid.translationX, 1e-4f)
        assertEquals(300f, mid.translationY, 1e-4f)
        assertEquals(0.6f, mid.scale, 1e-4f)
        assertEquals(0.75f, mid.alpha, 1e-4f)
        assertEquals(0.1f, mid.chrome, 1e-4f)
        assertEquals(15f, mid.rotationZ, 1e-4f)
        assertEquals(840f, mid.cropWidth, 1e-4f)
        assertEquals(1500f, mid.cropHeight, 1e-4f)
    }

    @Test
    fun thumbnailDismissPoseCropsClampedAspectMasonryThumbnailAccurately() {
        // Clamped Masonry thumbnail: 2:1 box (500 x 1000 => 0.5) for ultra-tall 1:4 image (500 x 2000 => 0.25)
        val clampedThumb = Rect(left = 0f, top = 100f, right = 500f, bottom = 1100f)
        val pose = thumbnailDismissPose(
            thumb = clampedThumb,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            imageWidth = 500f,
            imageHeight = 2000f,
        )
        // Fitted 1:4 in 1080x2400 is 600x2400. To fill 500x1000 via ContentScale.Crop: 500/600 = 0.83333
        assertEquals(500f / 600f, pose.scale, 1e-4f)
        assertEquals(600f, pose.cropWidth, 1e-2f)
        assertEquals(1200f, pose.cropHeight, 1e-2f)
    }
}
