/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The viewer photo is a fitted rect, not the full page. Button back and predictive back
 * both seek the same media bounds transform, so the red rect shrinks toward the thumbnail.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class ViewerExitBoundsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun predictiveBackShrinksFromTheFittedRect() {
        rule.setContent { ViewerExitFixture() }
        rule.onNodeWithTag("open").performClick()
        rule.waitForIdle()
        val resting = vividBounds(rule.onRoot().captureToImage())
        // Progress 0 is the fitted rect, not the full 640px page. The screen fade hides the
        // unscaled page by 0.3, so later samples are the shared bounds alone.
        val start = seek(0f)
        val mid = seek(0.5f)
        val late = seek(0.9f)
        assertTrue("resting ${resting}", resting.height in 140..220 && resting.top > 80 && resting.height < 400)
        assertTrue("progress 0 ${start}", start.height in 140..240 && start.top > 40 && start.height < 400)
        assertTrue("width ${start.width} ${mid.width} ${late.width}", mid.width < start.width && late.width < mid.width)
        assertTrue("height ${start.height} ${mid.height} ${late.height}", mid.height < start.height && late.height < mid.height)
        assertTrue("late ${late}", late.height < 140 && late.width < 200)
    }

    @Test
    fun buttonBackUsesTheSameShrink() {
        rule.setContent { ViewerExitFixture() }
        rule.onNodeWithTag("open").performClick()
        rule.waitForIdle()
        val start = vividBounds(rule.onRoot().captureToImage())
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("back").performClick()
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy(150)
        rule.waitForIdle()
        val mid = vividBounds(rule.onRoot().captureToImage())
        assertTrue("start ${start.height} mid ${mid.height}", start.height > mid.height)
        assertTrue(start.height in 140..220)
        assertTrue(mid.height > 80)
    }

    private fun seek(progress: Float): RedBounds {
        rule.runOnIdle {
            val dispatcher = rule.activity.onBackPressedDispatcher
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT))
        }
        rule.waitForIdle()
        val bounds = vividBounds(rule.onRoot().captureToImage())
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        rule.waitForIdle()
        return bounds
    }

    private fun vividBounds(image: ImageBitmap): RedBounds {
        val pixels = image.toPixelMap()
        var minX = pixels.width
        var minY = pixels.height
        var maxX = -1
        var maxY = -1
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) {
                val color = pixels[x, y]
                val white = color.red > 0.8f && color.green > 0.8f && color.blue > 0.8f
                val vivid = color.red > 0.5f || color.green > 0.5f || color.blue > 0.5f
                if (!vivid || white) continue
                if (x < minX) minX = x
                if (y < minY) minY = y
                if (x > maxX) maxX = x
                if (y > maxY) maxY = y
            }
        }
        val center = pixels[pixels.width / 2, pixels.height / 2]
        assertTrue(
            "no photo in ${pixels.width}x${pixels.height} center=${center.red},${center.green},${center.blue}",
            maxX >= 0,
        )
        return RedBounds(maxX - minX + 1, maxY - minY + 1, minY)
    }
}

private data class RedBounds(val width: Int, val height: Int, val top: Int)

@Composable
private fun ViewerExitFixture() {
    val navController = rememberNavController()
    val enterFade = fadeIn(animationSpec = SeiriShare.ContentFadeSpec)
    val exitFade = fadeOut(animationSpec = SeiriShare.ContentFadeSpec)
    // Viewer pops are not album pops. Button back and the gesture use this same fade,
    // and the photo itself moves on the media shared bounds.
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            NavHost(
                navController = navController,
                startDestination = "grid",
                modifier = Modifier.fillMaxSize(),
                enterTransition = { enterFade },
                exitTransition = { exitFade },
                popEnterTransition = { enterFade },
                popExitTransition = { exitFade },
                predictivePopEnterTransition = { enterFade },
                predictivePopExitTransition = { exitFade },
                sizeTransform = { null },
            ) {
                composable("grid") {
                    CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                        Box(Modifier.fillMaxSize().background(Color.Black)) {
                            Box(
                                Modifier
                                    .sharedTransitionKey("media:photo")
                                    .size(80.dp)
                                    .background(Color.Blue),
                            )
                            Box(
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(48.dp)
                                    .testTag("open")
                                    .background(Color.White)
                                    .clickable { navController.navigate("viewer") },
                            )
                        }
                    }
                }
                composable("viewer") {
                    CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                        Box(Modifier.fillMaxSize().background(Color.Black)) {
                            Box(
                                Modifier
                                    .align(Alignment.Center)
                                    .sharedTransitionKey("media:photo")
                                    .size(360.dp, 180.dp)
                                    .background(Color.Red),
                            )
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(48.dp)
                                    .testTag("back")
                                    .background(Color.White)
                                    .clickable { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
