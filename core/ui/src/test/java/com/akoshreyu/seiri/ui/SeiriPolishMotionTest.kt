/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class SeiriPolishMotionTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var context: Context
    private var previousScale: Float = 1f

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        previousScale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        SeiriBrandLaunchState.reset()
    }

    @After
    fun tearDown() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
        SeiriBrandLaunchState.reset()
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Test
    fun seiriThemeProvidesExpressiveMotionScheme() {
        var scheme: MotionScheme? = null
        rule.setContent {
            SeiriTheme(darkTheme = false, dynamicColor = false) {
                scheme = MaterialTheme.motionScheme
            }
        }
        rule.waitForIdle()
        assertEquals(MotionScheme.expressive(), scheme)
    }

    @Test
    fun brandHeaderExposesSeiriTextAndPlaysOncePerLaunch() {
        assertFalse(SeiriBrandLaunchState.hasAnimated)
        rule.setContent {
            SeiriTheme(darkTheme = false, dynamicColor = false) {
                SeiriBrandHeader()
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Seiri").assertIsDisplayed()
        assertTrue(SeiriBrandLaunchState.hasAnimated)
    }

    @Test
    fun reducedMotionSkipsBrandHeaderLaunchAnimation() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertFalse(areSeiriAnimationsEnabled(context))
        assertFalse(SeiriBrandLaunchState.hasAnimated)

        rule.setContent {
            SeiriTheme(darkTheme = false, dynamicColor = false) {
                SeiriBrandHeader()
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Seiri").assertIsDisplayed()
        assertFalse(SeiriBrandLaunchState.hasAnimated)
    }
}
