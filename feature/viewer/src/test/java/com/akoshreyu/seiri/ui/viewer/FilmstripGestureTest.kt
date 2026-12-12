/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class FilmstripGestureTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun widePinchInCrossingTouchSlopBeforeFourPercentClosesViewer() {
        var closed = false
        var active = false
        rule.setContent {
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag("viewer")
                    .filmstripGesture(
                        enabled = true,
                        screenHeightPx = 640f,
                        openInfo = null,
                        onPose = {},
                        onDragActive = { active = it },
                        onClose = { closed = true },
                    ),
            )
        }
        rule.onNodeWithTag("viewer").performTouchInput {
            // Wide finger placement (~320px apart): moving finger 1 inward by 10px is past
            // touchSlop (8px on mdpi) while ratio is still ~0.969 (> 0.96).
            down(0, Offset(20f, 320f))
            down(1, Offset(340f, 320f))
            moveTo(0, Offset(30f, 320f))
            moveTo(1, Offset(339f, 320f))
            moveTo(0, Offset(70f, 320f))
            moveTo(1, Offset(290f, 320f))
            up(0)
            up(1)
        }
        rule.waitForIdle()
        assertTrue(active)
        assertTrue(closed)
    }

    @Test
    fun slightInitialOutwardJitterDoesNotCancelPinchIn() {
        var closed = false
        rule.setContent {
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag("viewer")
                    .filmstripGesture(
                        enabled = true,
                        screenHeightPx = 640f,
                        openInfo = null,
                        onPose = {},
                        onDragActive = {},
                        onClose = { closed = true },
                    ),
            )
        }
        rule.onNodeWithTag("viewer").performTouchInput {
            down(0, Offset(120f, 320f))
            down(1, Offset(240f, 320f))
            // Brief ~3% outward touch-pad jitter before pinching inward.
            moveTo(0, Offset(118f, 320f))
            moveTo(1, Offset(242f, 320f))
            moveTo(0, Offset(150f, 320f))
            moveTo(1, Offset(210f, 320f))
            up(0)
            up(1)
        }
        rule.waitForIdle()
        assertTrue(closed)
    }

    @Test
    fun asymmetricFingerDownWithSmallPreSlopTransitionsToPinchIn() {
        var closed = false
        rule.setContent {
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag("viewer")
                    .filmstripGesture(
                        enabled = true,
                        screenHeightPx = 640f,
                        openInfo = null,
                        onPose = {},
                        onDragActive = {},
                        onClose = { closed = true },
                    ),
            )
        }
        rule.onNodeWithTag("viewer").performTouchInput {
            // Finger 1 touches down and shifts slightly downward past slop before finger 2 lands.
            down(0, Offset(180f, 180f))
            moveTo(0, Offset(180f, 192f))
            down(1, Offset(180f, 440f))
            moveTo(0, Offset(180f, 240f))
            moveTo(1, Offset(180f, 390f))
            up(0)
            up(1)
        }
        rule.waitForIdle()
        assertTrue(closed)
    }

    @Test
    fun largeOutwardPinchHandsOffWithoutActivatingDismiss() {
        var closed = false
        var active = false
        rule.setContent {
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag("viewer")
                    .filmstripGesture(
                        enabled = true,
                        screenHeightPx = 640f,
                        openInfo = null,
                        onPose = {},
                        onDragActive = { active = it },
                        onClose = { closed = true },
                    ),
            )
        }
        rule.onNodeWithTag("viewer").performTouchInput {
            down(0, Offset(140f, 320f))
            down(1, Offset(220f, 320f))
            moveTo(0, Offset(90f, 320f))
            moveTo(1, Offset(270f, 320f))
            up(0)
            up(1)
        }
        rule.waitForIdle()
        assertFalse(active)
        assertFalse(closed)
    }
}
