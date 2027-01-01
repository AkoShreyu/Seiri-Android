/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search.tags

import android.app.Application
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.db.SeiriDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TagsViewModelTest {
    private lateinit var database: SeiriDatabase
    private lateinit var repository: MediaRepository
    private lateinit var preferences: UserPreferences

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        preferences = UserPreferences(context)
        database = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MediaRepository(context, preferences, database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test(timeout = 20_000)
    fun seedsSortAndPersistsCollapsedCategories() = runBlocking {
        preferences.setTagDefaultSort("name")
        preferences.setTagCategoryCollapsed(com.akoshreyu.seiri.tags.TagCategory.CHARACTER, true)
        preferences.setTagCategoryCollapsed(com.akoshreyu.seiri.tags.TagCategory.FRANCHISE, true)
        repository.tagCatalog()
        assertTrue(repository.tagCatalogFlow.value != null)
        val viewModel = TagsViewModel(repository, preferences)
        val job = CoroutineScope(Dispatchers.Unconfined).launch { viewModel.ui.collect { } }
        val main = shadowOf(Looper.getMainLooper())
        val end = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < end &&
            (viewModel.ui.value.sort != TagSort.Name ||
                com.akoshreyu.seiri.tags.TagCategory.CHARACTER !in viewModel.ui.value.collapsedCategories)
        ) {
            main.idleFor(50, TimeUnit.MILLISECONDS)
        }
        assertEquals(TagSort.Name, viewModel.ui.value.sort)
        assertTrue(com.akoshreyu.seiri.tags.TagCategory.CHARACTER in viewModel.ui.value.collapsedCategories)
        assertTrue(com.akoshreyu.seiri.tags.TagCategory.FRANCHISE in viewModel.ui.value.collapsedCategories)
        viewModel.toggleSort()
        viewModel.toggleCategoryCollapsed(com.akoshreyu.seiri.tags.TagCategory.CHARACTER)
        viewModel.toggleCategoryCollapsed(com.akoshreyu.seiri.tags.TagCategory.RATING)
        val toggled = System.currentTimeMillis() + 2_000
        while (System.currentTimeMillis() < toggled &&
            (viewModel.ui.value.sort != TagSort.Count ||
                com.akoshreyu.seiri.tags.TagCategory.CHARACTER in viewModel.ui.value.collapsedCategories ||
                com.akoshreyu.seiri.tags.TagCategory.RATING !in viewModel.ui.value.collapsedCategories)
        ) {
            main.idleFor(50, TimeUnit.MILLISECONDS)
        }
        assertEquals(TagSort.Count, viewModel.ui.value.sort)
        assertFalse(com.akoshreyu.seiri.tags.TagCategory.CHARACTER in viewModel.ui.value.collapsedCategories)
        assertTrue(com.akoshreyu.seiri.tags.TagCategory.RATING in viewModel.ui.value.collapsedCategories)
        assertTrue(com.akoshreyu.seiri.tags.TagCategory.FRANCHISE in viewModel.ui.value.collapsedCategories)
        job.cancel()
    }
}
