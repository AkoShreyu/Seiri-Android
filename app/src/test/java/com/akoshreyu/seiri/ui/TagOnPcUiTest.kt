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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.akoshreyu.seiri.bridge.BridgeJobState
import com.akoshreyu.seiri.bridge.BridgePolicy
import com.akoshreyu.seiri.bridge.BridgeProgressUi
import com.akoshreyu.seiri.bridge.BridgeSelectionSummary
import com.akoshreyu.seiri.bridge.PairedPc
import com.akoshreyu.seiri.bridge.PcLiveStatus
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
class TagOnPcUiTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun collectionsChromeHiddenWhenFeatureOffAndClickableWhenOn() {
        var openedStatus = 0
        var enabled by mutableStateOf(false)
        rule.setContent {
            SeiriTheme {
                AlbumsHomeContent(
                    state = AlbumsHomeUiState(
                        loading = false,
                        shortcuts = emptyList(),
                        albums = emptyList(),
                        pinnedPaths = emptySet(),
                        bridgeEnabled = enabled,
                        bridgeProgress = BridgeProgressUi(
                            localJobId = "j1",
                            albumName = "Reddit",
                            pcName = "Desktop",
                            state = BridgeJobState.RUNNING,
                            done = 340,
                            total = 1300,
                        ),
                    ),
                    overflowExpanded = false,
                    onOverflowExpandedChange = {},
                    onOpenShortcut = {},
                    onOpenAlbum = {},
                    onOpenHiddenFolders = {},
                    onOpenSettings = {},
                    onRefresh = {},
                    onOpenTagOnPc = { openedStatus++ },
                    thumbnail = { _, modifier -> Box(modifier.background(Color.Gray)) },
                )
            }
        }
        rule.onAllNodesWithContentDescription("Tag on PC").assertCountEquals(0)
        rule.onAllNodesWithText("Tagging on PC").assertCountEquals(0)

        enabled = true
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Tag on PC").assertIsDisplayed().performClick()
        rule.onNodeWithText("Tagging on PC").assertIsDisplayed()
        rule.onNodeWithText("340/1300").assertIsDisplayed().performClick()
        assertEquals(2, openedStatus)
    }

    @Test
    fun selectionBarShowsTagOnPcOnlyWhenWired() {
        var clicked = false
        rule.setContent {
            SeiriTheme {
                SelectionBar(
                    count = 5,
                    onClear = {},
                    onSelectUntagged = {},
                    onTagOnPc = { clicked = true },
                )
            }
        }
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Tag on PC").assertIsDisplayed().performClick()
        assertTrue(clicked)
    }

    @Test
    fun confirmSheetDisplaysSummaryAndStartsJob() {
        var started = false
        var policy = BridgePolicy.MERGE
        val pc = PairedPc("b1", "Workstation", "abcd", "192.168.1.5", 47821, "d1", true, 1000L)
        rule.setContent {
            SeiriTheme {
                ConfirmTagOnPcSheetContent(
                    albumName = "Reddit",
                    summary = BridgeSelectionSummary(
                        imageIds = listOf(1L, 2L, 3L),
                        albumPath = "/storage/emulated/0/Pictures/Reddit",
                        albumName = "Reddit",
                        skippedVideos = 2,
                        alreadyTaggedCount = 1,
                        totalOrigBytes = 4_000_000L,
                        estimatedProxyBytes = 250_000L,
                    ),
                    estimatedProxyBytes = 250_000L,
                    pcs = listOf(pc),
                    selectedPcId = pc.bridgeId,
                    pcStatuses = mapOf(pc.bridgeId to PcLiveStatus(pc.bridgeId, online = true, checkedAt = 1000L)),
                    policy = policy,
                    wifiOnly = true,
                    chargingOnly = false,
                    starting = false,
                    onSelectPc = {},
                    onPolicyChange = { policy = it },
                    onWifiOnlyChange = {},
                    onChargingOnlyChange = {},
                    onDismiss = {},
                    onStart = { started = true },
                )
            }
        }
        rule.onNodeWithText("Workstation").assertIsDisplayed()
        rule.onNodeWithText("2 videos skipped").assertIsDisplayed()
        rule.onNodeWithText("1 already have tags").assertIsDisplayed()
        rule.onNodeWithText("Start").performScrollTo().assertIsEnabled().performClick()
        rule.waitForIdle()
        assertTrue(started)
    }
}
