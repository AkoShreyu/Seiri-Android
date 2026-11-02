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
import com.akoshreyu.seiri.data.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
}
