/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.ui.LocalNavAnimatedVisibilityScope
import com.akoshreyu.seiri.ui.LocalSharedTransitionScope
import com.akoshreyu.seiri.ui.VisibleImageRect
import com.akoshreyu.seiri.ui.sharedTransitionKey
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Swipe-down used to throw the photo away, snap it back to fit, then play the shrink.
 * The shared exit has to start from the dragged rect.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class DismissExitHandoffTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun sharedExitStartsBelowTheFittedPhoto() {
        var peak = 0f
        val pose = DismissPose(translationY = 180f, scale = 0.8f, chrome = 0.3f)
        rule.setContent {
            HandoffFixture(pose) { top -> if (top > peak) peak = top }
        }
        rule.waitForIdle()
        val fittedTop = peak
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("back").performClick()
        repeat(6) {
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
        }
        assertTrue(
            "fitted top $fittedTop, peak during exit $peak — shrink restarted at the fitted photo",
            peak > fittedTop + 80f,
        )
    }
}

@Composable
private fun HandoffFixture(pose: DismissPose, onTop: (Float) -> Unit) {
    var viewer by remember { mutableStateOf(true) }
    var handoff by remember { mutableStateOf(false) }
    LaunchedEffect(handoff) {
        if (!handoff) return@LaunchedEffect
        withFrameNanos { }
        viewer = false
    }
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        val sharedScope = this
        AnimatedContent(targetState = viewer, label = "viewer") { showViewer ->
            val animated = this
            CompositionLocalProvider(
                LocalSharedTransitionScope provides sharedScope,
                LocalNavAnimatedVisibilityScope provides animated,
            ) {
                val place = handoff || animated.transition.isRunning
                if (showViewer) {
                    val fitted = VisibleImageRect(80f, 200f, 200f, 240f, 80f, 200f, 200f, 240f)
                    val rect = exitPhotoRect(fitted, pose, place, viewportWidthPx = 360f, viewportHeightPx = 640f)
                    val density = LocalDensity.current
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        Box(
                            Modifier
                                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                                .onGloballyPositioned { onTop(it.positionInRoot().y) }
                                .size(
                                    with(density) { rect.width.toDp() },
                                    with(density) { rect.height.toDp() },
                                )
                                .sharedTransitionKey("media:photo")
                                .background(Color.Red)
                                .testTag("photo"),
                        )
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .size(48.dp)
                                .testTag("back")
                                .background(Color.White)
                                .clickable { handoff = true },
                        )
                    }
                } else {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        Box(
                            Modifier
                                .offset(20.dp, 40.dp)
                                .size(36.dp)
                                .sharedTransitionKey("media:photo")
                                .background(Color.Blue),
                        )
                    }
                }
            }
        }
    }
}
