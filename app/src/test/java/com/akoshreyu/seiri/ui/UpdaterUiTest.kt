/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.update.AvailableUpdate
import com.akoshreyu.seiri.ui.album.AlbumContent
import com.akoshreyu.seiri.ui.album.AlbumUiState
import com.akoshreyu.seiri.ui.home.AlbumsHomeContent
import com.akoshreyu.seiri.ui.home.AlbumsHomeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class UpdaterUiTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun collectionsBannerShowsUpdateAndTriggersViewAndDismiss() {
        var openedUpdates = false
        var dismissedTag: String? = null
        val update = AvailableUpdate(
            tagName = "v0.6.1",
            versionName = "0.6.1",
            releaseNotes = "Fixes",
            isPrerelease = false,
            apkName = "Seiri-0.6.1.apk",
            apkUrl = "https://github.com/AkoShreyu/Seiri-Android/releases/download/v0.6.1/Seiri-0.6.1.apk",
            apkSizeBytes = 6_500_000L,
            sha256Url = "https://github.com/AkoShreyu/Seiri-Android/releases/download/v0.6.1/Seiri-0.6.1.apk.sha256",
        )
        rule.setContent {
            SeiriTheme(darkTheme = false, dynamicColor = false) {
                AlbumsHomeContent(
                    state = AlbumsHomeUiState(
                        loading = false,
                        shortcuts = emptyList(),
                        albums = emptyList(),
                        pinnedPaths = emptySet(),
                        availableUpdate = update,
                    ),
                    overflowExpanded = false,
                    onOverflowExpandedChange = {},
                    onOpenShortcut = {},
                    onOpenAlbum = {},
                    onOpenHiddenFolders = {},
                    onOpenSettings = {},
                    onRefresh = {},
                    onOpenUpdates = { openedUpdates = true },
                    onDismissUpdate = { dismissedTag = it },
                    thumbnail = { _, m -> Box(m.background(Color.Gray)) },
                )
            }
        }
        rule.onNodeWithText("Seiri v0.6.1 available").assertIsDisplayed()
        rule.onNodeWithText("View").performClick()
        rule.onNodeWithText("Dismiss").performClick()
        assertTrue(openedUpdates)
        assertEquals("v0.6.1", dismissedTag)
    }

    @Test
    fun photosRootHeaderExposesSeiriBrandHeader() {
        SeiriBrandLaunchState.reset()
        rule.setContent {
            SeiriTheme(darkTheme = false, dynamicColor = false) {
                AlbumContent(
                    state = AlbumUiState(
                        title = AlbumTitle.All,
                        loading = false,
                        items = emptyList(),
                        totalSizeBytes = 0L,
                    ),
                    showBack = false,
                    onBack = {},
                    onOpenItem = { _, _ -> },
                    thumbnail = { _, m -> Box(m) },
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Seiri").assertIsDisplayed()
    }
}
