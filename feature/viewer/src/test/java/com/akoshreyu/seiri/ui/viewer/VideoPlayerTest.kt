/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import com.akoshreyu.seiri.data.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlayerTest {
    @Test
    fun shouldPlayIsTrueOnlyForASettledVideo() {
        val video = item("video/mp4")
        val photo = item("image/jpeg")
        assertTrue(shouldPlay(video, pageSettled = true))
        assertFalse(shouldPlay(video, pageSettled = false))
        assertFalse(shouldPlay(photo, pageSettled = true))
        assertFalse(shouldPlay(photo, pageSettled = false))
    }

    @Test
    fun formatClockMapsZeroAndSixtyFiveSeconds() {
        assertEquals("0:00", formatClock(0))
        assertEquals("1:05", formatClock(65_000))
        assertEquals("1:02:03", formatClock(3_723_000))
    }

    @Test
    fun viewerBarGrowsOnlyAboveFontScaleOnePointThree() {
        assertEquals(64, viewerChromeContentDp(1f))
        assertEquals(64, viewerChromeContentDp(1.3f))
        assertEquals(96, viewerChromeContentDp(1.31f))
        assertEquals(96, VIEWER_GRADIENT_DP)
    }

    @Test
    fun doubleTapThirdsSeekFiveSecondsAndClamp() {
        val width = 300f
        assertEquals(VideoSeekSide.Rewind, videoSeekSide(0f, width))
        assertEquals(VideoSeekSide.Rewind, videoSeekSide(width * SEEK_LEFT_FRACTION, width))
        assertEquals(VideoSeekSide.None, videoSeekSide(width * 0.5f, width))
        assertEquals(VideoSeekSide.Forward, videoSeekSide(width * SEEK_RIGHT_FRACTION, width))
        assertEquals(VideoSeekSide.Forward, videoSeekSide(width, width))
        assertEquals(VideoSeekSide.None, videoSeekSide(10f, 0f))
        assertEquals(0L, clampedSeek(1_000L, 10_000L, -SEEK_DELTA_MS))
        assertEquals(6_000L, clampedSeek(1_000L, 10_000L, SEEK_DELTA_MS))
        assertEquals(10_000L, clampedSeek(8_000L, 10_000L, SEEK_DELTA_MS))
        assertEquals("-5s", seekOverlayText(VideoSeekSide.Rewind, 5))
        assertEquals("+5s", seekOverlayText(VideoSeekSide.Forward, 5))
        assertEquals(null, seekOverlayText(VideoSeekSide.None, 5))
        assertEquals(5_000L, VIDEO_CONTROLS_HIDE_MS)
        assertEquals(650L, SEEK_OVERLAY_MS)
    }

    @Test
    fun speedsAreTheQuarterToDoubleSetAtPitchOne() {
        assertEquals(listOf(0.25f, 0.5f, 1f, 1.5f, 2f), PLAYBACK_SPEEDS.toList())
        assertEquals(1f, PLAYBACK_PITCH, 0f)
        assertEquals("0.25X", speedLabel(0.25f))
        assertEquals("1X", speedLabel(1f))
        assertEquals("2X", speedLabel(2f))
    }

    @Test
    fun pipAspectIsNullWhenEitherSideIsZeroAndClamps() {
        assertEquals(null, pipAspect(0, 1080))
        assertEquals(null, pipAspect(1920, 0))
        assertEquals(PipAspect(16, 9), pipAspect(1920, 1080))
        assertEquals(PipAspect(9, 16), pipAspect(1080, 1920))
        assertEquals(PipAspect(239, 100), pipAspect(10_000, 100))
        assertEquals(PipAspect(100, 239), pipAspect(100, 10_000))
    }

    @Test
    fun pipAutoEnterIsTrueOnlyForAPlayingVideoPage() {
        val video = item("video/mp4")
        val photo = item("image/jpeg")
        assertTrue(pipAutoEnter(video, pageSettled = true, isPlaying = true))
        assertFalse(pipAutoEnter(video, pageSettled = true, isPlaying = false))
        assertFalse(pipAutoEnter(video, pageSettled = false, isPlaying = true))
        assertFalse(pipAutoEnter(photo, pageSettled = true, isPlaying = true))
    }

    @Test
    fun pauseOnStopIsFalseWhileInPictureInPicture() {
        assertFalse(pauseOnStop(inPip = true))
        assertTrue(pauseOnStop(inPip = false))
    }

    private fun item(mime: String) = MediaItem(
        id = 1,
        path = "/storage/emulated/0/DCIM/Camera/item",
        displayName = "item",
        mimeType = mime,
        dateTakenMillis = 0,
        dateModifiedMillis = 0,
        durationMillis = 65_000,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/1",
    )
}
