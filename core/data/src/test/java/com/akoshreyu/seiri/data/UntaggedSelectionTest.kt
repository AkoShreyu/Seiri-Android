/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UntaggedSelectionTest {
    private lateinit var database: SeiriDatabase
    private lateinit var runner: SearchRunner

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java).build()
        runner = SearchRunner(database.library())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun selectAllUntaggedUsesTheBinderAndSkipsSidecars() = runBlocking {
        val camera = "/storage/emulated/0/Pictures/Camera"
        val twitter = "/storage/emulated/0/Pictures/Twitter"
        val store = MemoryFiles()
        store.put("$camera/tagged.jpg", """{"rating":{"general":0.9},"general":{"smile":0.8}}""")
        val media = listOf(
            photo(1, "$camera/plain.jpg"),
            photo(2, "$camera/tagged.jpg"),
            photo(3, "$twitter/bare.jpg"),
            photo(4, "$camera/gone.jpg", trashed = true),
            photo(5, "$camera/star.jpg", favorite = true),
        )
        LibraryIndexer(database, store).index(media, FolderSync(emptySet(), emptyList()))

        val library = untagged(SearchScope.All, folderId = null)
        assertEquals(setOf(1L, 3L, 5L), library)

        val favorites = untagged(SearchScope.Favorites, folderId = null)
        assertEquals(setOf(5L), favorites)

        val trash = untagged(SearchScope.Trash, folderId = null)
        assertEquals(setOf(4L), trash)

        val folderId = database.library().folderId(camera)!!
        val folder = untagged(SearchScope.Folder(camera), folderId)
        assertEquals(setOf(1L, 5L), folder)
    }

    private suspend fun untagged(scope: SearchScope, folderId: Long?): Set<Long> =
        runner.untaggedIds(scope, folderId, SearchLexicon.EMPTY) { _, _ -> emptyList() }.toSet()

    private fun photo(
        id: Long,
        path: String,
        favorite: Boolean = false,
        trashed: Boolean = false,
    ) = ScannedMedia(
        id = id,
        path = path,
        displayName = path.substringAfterLast('/'),
        mimeType = "image/jpeg",
        sizeBytes = 100,
        width = 8,
        height = 8,
        dateTakenMillis = id,
        dateModifiedMillis = id,
        durationMillis = 0,
        isFavorite = favorite,
        isTrashed = trashed,
    )

    private class MemoryFiles : SidecarStore {
        private val files = HashMap<String, String>()

        fun put(path: String, text: String) {
            files[path] = text
        }

        override fun stat(mediaPath: String): SidecarStat =
            if (mediaPath in files) SidecarStat("${mediaPath.substringBeforeLast('.')}.seiri.json", 1, files.getValue(mediaPath).length.toLong())
            else SidecarStat(null, 0, 0)

        override fun read(mediaPath: String): String = files.getValue(mediaPath)

        override fun write(mediaPath: String, text: String): SidecarStat = stat(mediaPath)
    }
}
