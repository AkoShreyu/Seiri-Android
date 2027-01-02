/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SettingsPreferenceTest {
    @Test
    fun untaggedCountPreferenceRoundTrips() = runBlocking {
        val file = Files.createTempDirectory("seiri-prefs").resolve("seiri.preferences_pb").toFile()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) { file }
        val preferences = UserPreferences(store)
        assertFalse(preferences.showUntaggedCounts.first())
        preferences.setShowUntaggedCounts(true)
        assertTrue(preferences.showUntaggedCounts.first())
        preferences.setShowUntaggedCounts(false)
        assertFalse(preferences.showUntaggedCounts.first())
    }

    @Test
    fun holdToSelectAlbumSortAndTrashConfirmRoundTrip() = runBlocking {
        val file = Files.createTempDirectory("seiri-prefs").resolve("seiri.preferences_pb").toFile()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) { file }
        val preferences = UserPreferences(store)
        assertFalse(preferences.confirmTrash.first())
        assertTrue(preferences.holdToSelect.first())
        assertEquals(com.akoshreyu.seiri.data.AlbumSort.LastEdited, preferences.albumSort.first())
        assertEquals(emptyList<String>(), preferences.albumManualOrder.first())

        preferences.setConfirmTrash(true)
        preferences.setHoldToSelect(false)
        preferences.setAlbumSort(com.akoshreyu.seiri.data.AlbumSort.Manual)
        preferences.setAlbumManualOrder(listOf("/storage/emulated/0/B", "/storage/emulated/0/A"))
        assertTrue(preferences.confirmTrash.first())
        assertFalse(preferences.holdToSelect.first())
        assertEquals(com.akoshreyu.seiri.data.AlbumSort.Manual, preferences.albumSort.first())
        assertEquals(
            listOf("/storage/emulated/0/B", "/storage/emulated/0/A"),
            preferences.albumManualOrder.first(),
        )

        preferences.setConfirmTrash(false)
        preferences.setHoldToSelect(true)
        preferences.setAlbumSort(com.akoshreyu.seiri.data.AlbumSort.LastEdited)
        preferences.setAlbumManualOrder(emptyList())
        assertFalse(preferences.confirmTrash.first())
        assertTrue(preferences.holdToSelect.first())
        assertEquals(com.akoshreyu.seiri.data.AlbumSort.LastEdited, preferences.albumSort.first())
        assertEquals(emptyList<String>(), preferences.albumManualOrder.first())
    }
}
