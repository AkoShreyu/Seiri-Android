/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search

import android.app.Application
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.data.FolderSync
import com.akoshreyu.seiri.data.LibraryIndexer
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.ScannedMedia
import com.akoshreyu.seiri.data.SidecarStat
import com.akoshreyu.seiri.data.SidecarStore
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.tags.search.SearchChip
import com.akoshreyu.seiri.tags.search.SearchScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SearchViewModelTest {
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

    @Test
    fun startsInAlbumScopeEvenWhenSavedStateHasTheGlobalDefault() = runBlocking {
        val camera = "/storage/emulated/0/Pictures/Camera"
        val twitter = "/storage/emulated/0/Pictures/Twitter"
        val store = MemorySidecars()
        store.put("$camera/a.jpg", """{"general":{"1girl":0.9}}""")
        store.put("$twitter/b.jpg", """{"general":{"1girl":0.9}}""")
        LibraryIndexer(database, store).index(
            media = listOf(
                photo(1, "$camera/a.jpg"),
                photo(2, "$twitter/b.jpg"),
            ),
            sync = FolderSync(emptySet(), emptyList()),
        )
        val albumKey = "folder:$camera"
        val viewModel = SearchViewModel(
            repository = repository,
            preferences = preferences,
            savedState = SavedStateHandle(mapOf("scope" to "global", "albumKey" to "")),
            albumKey = albumKey,
            initialScope = albumKey,
            initialQuery = "1girl",
            initialSort = "newest",
        )
        assertEquals(SearchScope.Folder(camera), viewModel.scopeState.value)
        await { viewModel.count.value == 1 }
        assertEquals(
            "chips=${viewModel.editor.value.chips} count=${viewModel.count.value}",
            1,
            viewModel.count.value,
        )
        viewModel.setScope(SearchScope.Global)
        await { viewModel.count.value == 2 }
        assertEquals(2, viewModel.count.value)
        assertTrue(viewModel.scopeState.value is SearchScope.Global)
    }

    private fun await(ready: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!ready() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
    }

    private fun photo(id: Long, path: String) = ScannedMedia(
        id = id,
        path = path,
        displayName = path.substringAfterLast('/'),
        mimeType = "image/jpeg",
        sizeBytes = 100,
        width = 10,
        height = 10,
        dateTakenMillis = 1_700_000_000_000,
        dateModifiedMillis = 1_700_000_000_000,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
    )

    private class MemorySidecars : SidecarStore {
        private val files = HashMap<String, String>()

        fun put(path: String, text: String) {
            files[path] = text
        }

        override fun stat(mediaPath: String): SidecarStat =
            if (mediaPath in files) SidecarStat("${mediaPath.substringBeforeLast('.')}.seiri.json", 1, files.getValue(mediaPath).length.toLong())
            else SidecarStat(null, 0, 0)

        override fun read(mediaPath: String): String = files.getValue(mediaPath)

        override fun write(mediaPath: String, text: String): SidecarStat {
            files[mediaPath] = text
            return stat(mediaPath)
        }
    }
}
