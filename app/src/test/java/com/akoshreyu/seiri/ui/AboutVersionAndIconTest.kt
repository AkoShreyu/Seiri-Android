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
import android.content.pm.PackageManager
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.R
import com.akoshreyu.seiri.data.update.AvailableUpdate
import com.akoshreyu.seiri.data.update.UpdateUiState
import com.akoshreyu.seiri.ui.settings.AboutSettingsContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class AboutVersionAndIconTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aboutScreenDisplaysLivePackageVersionAndUpdateStates() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(0),
        )
        val liveVersion = info.versionName ?: error("versionName missing")
        val parts = liveVersion.substringBefore('-').split('.')
        assertEquals("SemVer expected: $liveVersion", 3, parts.size)
        val expectedCode = parts[0].toLong() * 10000L + parts[1].toLong() * 100L + parts[2].toLong()
        assertEquals(expectedCode, info.longVersionCode)

        val nextVersion = "${parts[0]}.${parts[1]}.${parts[2].toInt() + 1}"
        val sampleUpdate = AvailableUpdate(
            tagName = "v$nextVersion",
            versionName = nextVersion,
            releaseNotes = "Updater release notes",
            isPrerelease = false,
            apkName = "Seiri-$nextVersion.apk",
            apkUrl = "https://github.com/AkoShreyu/Seiri-Android/releases/download/v$nextVersion/Seiri-$nextVersion.apk",
            apkSizeBytes = 6_500_000L,
            sha256Url = "https://github.com/AkoShreyu/Seiri-Android/releases/download/v$nextVersion/Seiri-$nextVersion.apk.sha256",
        )
        var state: UpdateUiState by mutableStateOf(UpdateUiState.UpToDate)

        rule.setContent {
            SeiriTheme(darkTheme = false, dynamicColor = false) {
                AboutSettingsContent(
                    onBack = {},
                    updateState = state,
                    justUpdatedTo = liveVersion,
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("v$liveVersion").assertIsDisplayed()
        rule.onNodeWithText("Updated to $liveVersion").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("You're up to date").performScrollTo().assertIsDisplayed()

        state = UpdateUiState.Available(sampleUpdate)
        rule.waitForIdle()
        rule.onNodeWithText("v$nextVersion available").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Download").performScrollTo().assertIsDisplayed()

        state = UpdateUiState.Downloading(sampleUpdate, downloadedBytes = 3_250_000L, totalBytes = 6_500_000L)
        rule.waitForIdle()
        rule.onNodeWithText("Downloading v$nextVersion").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed()

        state = UpdateUiState.ReadyToInstall(sampleUpdate, apkPath = "/tmp/Seiri-$nextVersion.apk")
        rule.waitForIdle()
        rule.onNodeWithText("Install").performScrollTo().assertIsDisplayed()

        state = UpdateUiState.Error("This release was signed with a different key; install it manually after uninstalling")
        rule.waitForIdle()
        rule.onNodeWithText("This release was signed with a different key; install it manually after uninstalling")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun adaptiveLauncherIconLoadsBackgroundForegroundAndMonochrome() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val adaptive = context.getDrawable(R.mipmap.ic_launcher) as? AdaptiveIconDrawable
        assertNotNull(adaptive)
        assertNotNull(adaptive!!.background)
        assertNotNull(adaptive.foreground)
        assertNotNull(adaptive.monochrome)
        assertTrue(adaptive.background != null && adaptive.foreground != null && adaptive.monochrome != null)
    }
}
