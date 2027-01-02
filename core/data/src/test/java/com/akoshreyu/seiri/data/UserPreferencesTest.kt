/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class UserPreferencesTest {
    @Test
    fun rewriteFolderMovesHiddenAndPinnedPathsIncludingChildren() = runBlocking {
        val directory = Files.createTempDirectory("seiri-prefs")
        try {
            val file = directory.resolve("seiri.preferences_pb").toFile()
            val preferences = UserPreferences(
                PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) { file },
            )
            val album = "/storage/emulated/0/Pictures/Twit"
            val renamed = "/storage/emulated/0/Pictures/Renamed"
            preferences.hideFolder(album)
            preferences.hideFolder("$album/nested")
            preferences.setPinned("$album/kept", true)
            preferences.setPinned("/storage/emulated/0/Pictures/Twitter", true)
            preferences.rewriteFolder(album, renamed)
            val stored = preferences.currentLibraryPrefs()
            assertEquals(setOf(renamed, "$renamed/nested"), stored.hiddenFolders)
            assertEquals(listOf("$renamed/kept", "/storage/emulated/0/Pictures/Twitter"), stored.pinnedPaths)
            assertEquals(null, preferences.currentHomePins())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rewriteFolderMovesBackupAlbumsIncludingChildren() = runBlocking {
        val directory = Files.createTempDirectory("seiri-backup-albums")
        try {
            val file = directory.resolve("seiri.preferences_pb").toFile()
            val preferences = UserPreferences(
                PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) { file },
            )
            val album = "/storage/emulated/0/Pictures/Twit"
            val renamed = "/storage/emulated/0/Pictures/Renamed"
            preferences.setBridgeAlbumBackup(album, true)
            preferences.setBridgeAlbumBackup("$album/nested", true)
            preferences.setBridgeAlbumBackup("/storage/emulated/0/Pictures/Twitter", true)
            preferences.rewriteFolder(album, renamed)
            assertEquals(
                setOf(renamed, "$renamed/nested", "/storage/emulated/0/Pictures/Twitter"),
                preferences.bridgeBackupAlbums.first(),
            )
            assertTrue(preferences.isAlbumBackupEnabled(renamed))
            assertTrue(preferences.isAlbumBackupEnabled("$renamed/nested"))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun homePinsRoundTripAndFollowAFolderRename() = runBlocking {
        val directory = Files.createTempDirectory("seiri-home-pins")
        try {
            val file = directory.resolve("seiri.preferences_pb").toFile()
            val preferences = UserPreferences(
                PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) { file },
            )
            val pins = listOf(
                HomePin.Favorites,
                HomePin.Folder("/storage/emulated/0/Pictures/Twit/kept"),
                HomePin.Tag("general", "solo"),
            )
            preferences.setHomePins(pins)
            assertEquals(pins, preferences.currentHomePins())
            preferences.rewriteFolder("/storage/emulated/0/Pictures/Twit", "/storage/emulated/0/Pictures/Renamed")
            assertEquals(
                listOf(
                    HomePin.Favorites,
                    HomePin.Folder("/storage/emulated/0/Pictures/Renamed/kept"),
                    HomePin.Tag("general", "solo"),
                ),
                preferences.currentHomePins(),
            )
            preferences.hideFolder("/storage/emulated/0/Pictures/Renamed/kept")
            assertEquals(
                listOf(
                    HomePin.Favorites,
                    HomePin.Folder("/storage/emulated/0/Pictures/Renamed/kept"),
                    HomePin.Tag("general", "solo"),
                ),
                preferences.currentHomePins(),
            )
            preferences.setPinned("/storage/emulated/0/DCIM/Camera", true)
            assertEquals(
                listOf(
                    HomePin.Favorites,
                    HomePin.Folder("/storage/emulated/0/Pictures/Renamed/kept"),
                    HomePin.Tag("general", "solo"),
                    HomePin.Folder("/storage/emulated/0/DCIM/Camera"),
                ),
                preferences.currentHomePins(),
            )
            preferences.setPinned("/storage/emulated/0/DCIM/Camera", false)
            assertEquals(
                listOf(
                    HomePin.Favorites,
                    HomePin.Folder("/storage/emulated/0/Pictures/Renamed/kept"),
                    HomePin.Tag("general", "solo"),
                ),
                preferences.currentHomePins(),
            )
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun newPreferencesRoundTripCorrectly() = runBlocking {
        val directory = Files.createTempDirectory("seiri-new-prefs")
        try {
            val file = directory.resolve("seiri.preferences_pb").toFile()
            val preferences = UserPreferences(
                PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) { file },
            )
            preferences.setAlbumGrouping("month")
            assertEquals("month", preferences.albumGrouping.first())
            preferences.setAlbumGrouping("day")
            assertEquals("day", preferences.albumGrouping.first())

            preferences.setTagDefaultSort("name")
            assertEquals("name", preferences.tagDefaultSort.first())

            preferences.setTagShowCounts(false)
            assertEquals(false, preferences.tagShowCounts.first())

            preferences.setSearchSaveHistory(false)
            assertEquals(false, preferences.searchSaveHistory.first())
            preferences.addSearchHistory("ignored")
            assertEquals(emptyList<String>(), preferences.searchHistory.first())

            preferences.setSearchSaveHistory(true)
            assertEquals(true, preferences.searchSaveHistory.first())

            preferences.setViewerQuickActions(listOf("share", "copy"))
            assertEquals(listOf("share", "copy"), preferences.viewerQuickActions.first())

            preferences.addSearchHistory("landscape")
            preferences.addSearchHistory("anime")
            assertEquals(listOf("anime", "landscape"), preferences.searchHistory.first())
            preferences.removeSearchHistory("landscape")
            assertEquals(listOf("anime"), preferences.searchHistory.first())
            preferences.clearSearchHistory()
            assertEquals(emptyList<String>(), preferences.searchHistory.first())

            preferences.pinSearch("solo")
            preferences.pinSearch("blue_hair")
            assertEquals(listOf("blue_hair", "solo"), preferences.searchPinned.first())
            preferences.unpinSearch("blue_hair")
            assertEquals(listOf("solo"), preferences.searchPinned.first())

            assertEquals(UserPreferences.ZOOMED_IN_RIVER, preferences.zoomedInLayout.first())
            preferences.setZoomedInLayout(UserPreferences.ZOOMED_IN_MASONRY)
            assertEquals(UserPreferences.ZOOMED_IN_MASONRY, preferences.zoomedInLayout.first())
            preferences.setZoomedInLayout(UserPreferences.ZOOMED_IN_RIVER)
            assertEquals(UserPreferences.ZOOMED_IN_RIVER, preferences.zoomedInLayout.first())

            assertEquals(false, preferences.amoledBlack.first())
            preferences.setAmoledBlack(true)
            assertEquals(true, preferences.amoledBlack.first())
            preferences.setAmoledBlack(false)
            assertEquals(false, preferences.amoledBlack.first())

            assertEquals("system", preferences.themeMode.first())
            preferences.setThemeMode("dark")
            assertEquals("dark", preferences.themeMode.first())
            preferences.setThemeMode("light")
            assertEquals("light", preferences.themeMode.first())
            preferences.setThemeMode("system")
            assertEquals("system", preferences.themeMode.first())

            assertEquals(true, preferences.dynamicColor.first())
            preferences.setDynamicColor(false)
            assertEquals(false, preferences.dynamicColor.first())
            preferences.setDynamicColor(true)
            assertEquals(true, preferences.dynamicColor.first())

            assertEquals(true, preferences.viewerHideTitle.first())
            preferences.setViewerHideTitle(false)
            assertEquals(false, preferences.viewerHideTitle.first())
            preferences.setViewerHideTitle(true)
            assertEquals(true, preferences.viewerHideTitle.first())

            preferences.resetViewerActionsToDefault()
            assertEquals(UserPreferences.DEFAULT_VIEWER_QUICK_ACTIONS, preferences.viewerQuickActions.first())
            assertEquals(UserPreferences.DEFAULT_VIEWER_OVERFLOW_ACTIONS, preferences.viewerOverflowActions.first())

            preferences.setViewerQuickActions(listOf("share", "favorite"))
            assertEquals(listOf("share", "favorite"), preferences.viewerQuickActions.first())

            preferences.setViewerOverflowActions(listOf("rename", "info"))
            assertEquals(listOf("rename", "info"), preferences.viewerOverflowActions.first())

            preferences.resetViewerActionsToDefault()
            assertEquals(UserPreferences.DEFAULT_VIEWER_QUICK_ACTIONS, preferences.viewerQuickActions.first())
            assertEquals(UserPreferences.DEFAULT_VIEWER_OVERFLOW_ACTIONS, preferences.viewerOverflowActions.first())

            // Simulate an older install before copy_json / clear_tags existed.
            val legacyStore = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) {
                directory.resolve("legacy-actions.preferences_pb").toFile()
            }
            val legacyPrefs = UserPreferences(legacyStore)
            legacyStore.edit { p ->
                p[androidx.datastore.preferences.core.stringPreferencesKey("viewer_overflow_actions")] =
                    """["move","edit","set_as","info","rename"]"""
            }
            assertEquals(
                listOf("move", "edit", "set_as", "info", "rename", "copy_json", "clear_tags", "tag_on_pc"),
                legacyPrefs.viewerOverflowActions.first(),
            )
            // Once user explicitly edits overflow actions, removed actions stay removed.
            legacyPrefs.setViewerOverflowActions(listOf("move", "info"))
            assertEquals(listOf("move", "info"), legacyPrefs.viewerOverflowActions.first())

            assertEquals(UserPreferences.DEFAULT_VIEWER_INFO_ORDER, preferences.viewerInfoOrder.first())
            val customOrder = listOf("characters", "general", "rating", "artist", "franchise", "meta", "details", "info")
            preferences.setViewerInfoOrder(customOrder)
            assertEquals(customOrder, preferences.viewerInfoOrder.first())
            val legacyOrder = listOf("characters", "general", "rating", "info")
            preferences.setViewerInfoOrder(legacyOrder)
            assertEquals(
                listOf("characters", "general", "rating", "info", "artist", "franchise", "meta", "details"),
                preferences.viewerInfoOrder.first(),
            )
            preferences.resetViewerInfoOrderToDefault()
            assertEquals(UserPreferences.DEFAULT_VIEWER_INFO_ORDER, preferences.viewerInfoOrder.first())

            assertEquals(UserPreferences.CONFIDENCE_PERCENT, preferences.viewerConfidenceStyle.first())
            preferences.setViewerConfidenceStyle(UserPreferences.CONFIDENCE_DECIMAL)
            assertEquals(UserPreferences.CONFIDENCE_DECIMAL, preferences.viewerConfidenceStyle.first())
            preferences.setViewerConfidenceStyle(UserPreferences.CONFIDENCE_BAR)
            assertEquals(UserPreferences.CONFIDENCE_BAR, preferences.viewerConfidenceStyle.first())
            preferences.setViewerConfidenceStyle(UserPreferences.CONFIDENCE_HIDDEN)
            assertEquals(UserPreferences.CONFIDENCE_HIDDEN, preferences.viewerConfidenceStyle.first())
            preferences.setViewerConfidenceStyle("unknown")
            assertEquals(UserPreferences.CONFIDENCE_PERCENT, preferences.viewerConfidenceStyle.first())

            assertEquals(true, preferences.viewerConfidenceVisible.first())
            preferences.setViewerConfidenceVisible(false)
            assertEquals(false, preferences.viewerConfidenceVisible.first())
            preferences.setViewerConfidenceVisible(true)
            assertEquals(true, preferences.viewerConfidenceVisible.first())

            assertEquals(UserPreferences.TAG_SORT_ALPHA, preferences.viewerTagSort.first())
            preferences.setViewerTagSort(UserPreferences.TAG_SORT_CONFIDENCE)
            assertEquals(UserPreferences.TAG_SORT_CONFIDENCE, preferences.viewerTagSort.first())
            preferences.setViewerTagSort(UserPreferences.TAG_SORT_ALPHA)
            assertEquals(UserPreferences.TAG_SORT_ALPHA, preferences.viewerTagSort.first())

            assertEquals(UserPreferences.INFO_CARD_BOTTOM, preferences.viewerInfoCardPosition.first())
            preferences.setViewerInfoCardPosition(UserPreferences.INFO_CARD_TOP)
            assertEquals(UserPreferences.INFO_CARD_TOP, preferences.viewerInfoCardPosition.first())
            preferences.setViewerInfoCardPosition(UserPreferences.INFO_CARD_BOTTOM)
            assertEquals(UserPreferences.INFO_CARD_BOTTOM, preferences.viewerInfoCardPosition.first())

            assertEquals(false, preferences.viewerHideInfoFilename.first())
            preferences.setViewerHideInfoFilename(true)
            assertEquals(true, preferences.viewerHideInfoFilename.first())
            preferences.setViewerHideInfoFilename(false)
            assertEquals(false, preferences.viewerHideInfoFilename.first())

            assertEquals(emptySet<String>(), preferences.tagCollapsedCategories.first())
            preferences.setTagCategoryCollapsed("character", true)
            preferences.setTagCategoryCollapsed("rating", true)
            assertEquals(setOf("character", "rating"), preferences.tagCollapsedCategories.first())
            preferences.setTagCategoryCollapsed("character", false)
            assertEquals(setOf("rating"), preferences.tagCollapsedCategories.first())

            assertEquals(true, preferences.tagGroupByCategory.first())
            preferences.setTagGroupByCategory(false)
            assertEquals(false, preferences.tagGroupByCategory.first())
            preferences.setTagGroupByCategory(true)
            assertEquals(true, preferences.tagGroupByCategory.first())

            assertEquals(false, preferences.bridgeEnabled.first())
            assertEquals(true, preferences.bridgeWifiOnly.first())
            assertEquals(false, preferences.bridgeChargingOnly.first())
            assertEquals(null, preferences.bridgeDefaultPcId.first())
            assertEquals("merge", preferences.bridgeRetagPolicy.first())
            assertEquals(false, preferences.bridgeBackupDefault.first())
            assertEquals(emptySet<String>(), preferences.bridgeBackupAlbums.first())

            preferences.setBridgeBackupDefault(true)
            preferences.setBridgeAlbumBackup("/storage/emulated/0/Pictures/Reddit/", true)
            assertEquals(true, preferences.bridgeBackupDefault.first())
            assertEquals(setOf("/storage/emulated/0/Pictures/Reddit"), preferences.bridgeBackupAlbums.first())
            assertEquals(true, preferences.isAlbumBackupEnabled("/storage/emulated/0/Pictures/Other"))

            preferences.setBridgeBackupDefault(false)
            assertEquals(true, preferences.isAlbumBackupEnabled("/storage/emulated/0/Pictures/Reddit"))
            assertEquals(false, preferences.isAlbumBackupEnabled("/storage/emulated/0/Pictures/Other"))
            preferences.setBridgeAlbumBackup("/storage/emulated/0/Pictures/Reddit", false)
            assertEquals(false, preferences.isAlbumBackupEnabled("/storage/emulated/0/Pictures/Reddit"))

            preferences.setBridgeEnabled(true)
            preferences.setBridgeWifiOnly(false)
            preferences.setBridgeChargingOnly(true)
            preferences.setBridgeDefaultPcId("pc-123")
            preferences.setBridgeRetagPolicy("replace")
            assertEquals(true, preferences.bridgeEnabled.first())
            assertEquals(false, preferences.bridgeWifiOnly.first())
            assertEquals(true, preferences.bridgeChargingOnly.first())
            assertEquals("pc-123", preferences.bridgeDefaultPcId.first())
            assertEquals("replace", preferences.bridgeRetagPolicy.first())

            preferences.setBridgeEnabled(false)
            preferences.setBridgeWifiOnly(true)
            preferences.setBridgeChargingOnly(false)
            preferences.setBridgeDefaultPcId(null)
            preferences.setBridgeRetagPolicy("merge")
            assertEquals(false, preferences.bridgeEnabled.first())
            assertEquals(true, preferences.bridgeWifiOnly.first())
            assertEquals(false, preferences.bridgeChargingOnly.first())
            assertEquals(null, preferences.bridgeDefaultPcId.first())
            assertEquals("merge", preferences.bridgeRetagPolicy.first())
            assertEquals(false, preferences.bridgeBackupDefault.first())
            assertEquals(emptySet<String>(), preferences.bridgeBackupAlbums.first())

            preferences.setBridgeBackupDefault(true)
            preferences.setBridgeAlbumBackup("/storage/emulated/0/Pictures/Reddit/", true)
            assertEquals(true, preferences.bridgeBackupDefault.first())
            assertEquals(setOf("/storage/emulated/0/Pictures/Reddit"), preferences.bridgeBackupAlbums.first())
            assertEquals(true, preferences.isAlbumBackupEnabled("/storage/emulated/0/Pictures/Other"))

            preferences.setBridgeBackupDefault(false)
            assertEquals(true, preferences.isAlbumBackupEnabled("/storage/emulated/0/Pictures/Reddit"))
            assertEquals(false, preferences.isAlbumBackupEnabled("/storage/emulated/0/Pictures/Other"))
            preferences.setBridgeAlbumBackup("/storage/emulated/0/Pictures/Reddit", false)
            assertEquals(false, preferences.isAlbumBackupEnabled("/storage/emulated/0/Pictures/Reddit"))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
