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
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlin.math.max
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * NavHost predictive back, driven the way navigation-compose 2.10.2 drives it:
 * [BackEventCompat.getProgress] is seeked with no further easing in the dispatcher.
 * Pixels are the composited root. Home is opaque blue. The album is red, with a
 * matched cover (white, top start; home's match is green at the bottom end) and an
 * unmatched `media:` thumbnail (yellow). Red-channel of a red or yellow pixel over
 * blue is that layer's alpha.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class AlbumPopPredictiveBackTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun albumContentIsGoneAtTheProgressAThirtyPercentDragDelivers() {
        rule.setContent { PredictiveBackFixture() }
        rule.onNodeWithTag("open").performClick()
        rule.waitForIdle()

        val midway = seek(SeiriShare.ALBUM_POP_FADE_FRACTION / 2f)
        val done = seek(SeiriShare.ALBUM_POP_FADE_FRACTION)
        // Progress the API 36 injection has actually delivered when the finger is near 30%.
        val lagged = seek(0.15f)
        val fingerAtThirtyPercent = seek(0.32f)

        assertTrue(midway.contentAlpha() > 0.4f)
        assertTrue(midway.contentAlpha() < 0.6f)
        assertTrue(midway.thumbAlpha() > 0.4f)
        assertTrue(midway.thumbAlpha() < 0.6f)
        assertCoverSolid(midway)

        assertTrue("content ${done.contentAlpha()}", done.contentAlpha() < 0.05f)
        assertTrue("thumb ${done.thumbAlpha()}", done.thumbAlpha() < 0.05f)
        assertCoverSolid(done)

        assertTrue("lagged content ${lagged.contentAlpha()}", lagged.contentAlpha() < 0.05f)
        assertTrue("lagged thumb ${lagged.thumbAlpha()}", lagged.thumbAlpha() < 0.05f)
        assertCoverSolid(lagged)

        assertTrue(fingerAtThirtyPercent.contentAlpha() < 0.05f)
        assertTrue(fingerAtThirtyPercent.thumbAlpha() < 0.05f)
        assertCoverSolid(fingerAtThirtyPercent)
    }

    private fun seek(progress: Float): Sample {
        rule.runOnIdle {
            val dispatcher = rule.activity.onBackPressedDispatcher
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT))
        }
        rule.waitForIdle()
        val sample = Sample(rule.onRoot().captureToImage())
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        rule.waitForIdle()
        return sample
    }

    private fun assertCoverSolid(sample: Sample) {
        assertTrue("cover blue ${sample.coverBlue()} rgb=${sample.coverRgb()}", sample.coverBlue() < 0.1f)
        assertTrue("cover peak ${sample.coverPeak()} rgb=${sample.coverRgb()}", sample.coverPeak() > 0.9f)
    }

    private class Sample(image: ImageBitmap) {
        private val pixels = image.toPixelMap()

        fun contentAlpha(): Float = pixels[180, 400].red

        fun thumbAlpha(): Float = pixels[40, 240].red

        fun coverBlue(): Float = pixels[40, 40].blue

        fun coverPeak(): Float = max(pixels[40, 40].red, pixels[40, 40].green)

        fun coverRgb(): String {
            val c = pixels[40, 40]
            return "${c.red},${c.green},${c.blue}"
        }
    }
}

@Composable
private fun PredictiveBackFixture() {
    val navController = rememberNavController()
    val navEnter = fadeIn(animationSpec = SeiriShare.ContentFadeSpec)
    val navExit = fadeOut(animationSpec = SeiriShare.ContentFadeSpec)
    val albumExit = fadeOut(animationSpec = SeiriShare.AlbumPopFadeSpec)
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            NavHost(
                navController = navController,
                startDestination = "home",
                modifier = Modifier.fillMaxSize(),
                enterTransition = { navEnter },
                exitTransition = { navExit },
                popEnterTransition = { popEnter(navEnter) },
                popExitTransition = { popExit(albumExit, navExit) },
                predictivePopEnterTransition = { popEnter(navEnter) },
                predictivePopExitTransition = { popExit(albumExit, navExit) },
                sizeTransform = { null },
            ) {
                composable("home") {
                    CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                        Box(Modifier.fillMaxSize().background(Color.Blue)) {
                            Box(
                                Modifier
                                    .size(80.dp)
                                    .offset(280.dp, 520.dp)
                                    .sharedTransitionKey("album:test")
                                    .background(Color.Green),
                            )
                            Box(
                                Modifier
                                    .size(80.dp)
                                    .offset(200.dp, 200.dp)
                                    .testTag("open")
                                    .background(Color.Blue)
                                    .clickable { navController.navigate("album") },
                            )
                        }
                    }
                }
                composable("album") {
                    CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                        Box(Modifier.fillMaxSize().background(Color.Red)) {
                            Box(
                                Modifier
                                    .size(80.dp)
                                    .sharedTransitionKey("album:test")
                                    .background(Color.White),
                            )
                            Box(
                                Modifier
                                    .size(80.dp)
                                    .offset(0.dp, 200.dp)
                                    .sharedTransitionKey("media:1")
                                    .background(Color.Yellow),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popEnter(
    fallback: EnterTransition,
): EnterTransition = if (initialState.destination.route == "album") EnterTransition.None else fallback

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popExit(
    albumExit: ExitTransition,
    fallback: ExitTransition,
): ExitTransition = if (initialState.destination.route == "album") albumExit else fallback
