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
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.data.db.SeiriDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MediaRepositoryCacheTest {
    private lateinit var root: File
    private lateinit var database: SeiriDatabase
    private lateinit var repository: MediaRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        root = Files.createTempDirectory("seiri-repo-cache").toFile()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) {
            File(root, "seiri.preferences_pb")
        }
        database = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MediaRepository(context, UserPreferences(store), database)
    }

    @After
    fun tearDown() {
        database.close()
        root.deleteRecursively()
    }

    @Test
    fun freshItemDropsTheSeedWhenTheRowIsGone() = runBlocking {
        val photo = File(root, "gone.jpg").apply { writeBytes(byteArrayOf(1)) }
        LibraryIndexer(database, FileSidecarStore).index(listOf(scanned(7, photo)), FolderSync(emptySet(), emptyList()))
        val seeded = repository.freshItem(7)
        assertEquals(photo.absolutePath, seeded?.path)
        repository.seedItem(seeded!!.copy(path = "/stale/gone.jpg"))
        database.library().deleteItems(listOf(7L))
        assertNull(repository.freshItem(7))
        assertNull(repository.cachedItem(7))
    }

    @Test
    fun saveSidecarReplacesTheStaleSeed() = runBlocking {
        val photo = File(root, "kept.jpg").apply { writeBytes(byteArrayOf(2)) }
        LibraryIndexer(database, FileSidecarStore).index(listOf(scanned(8, photo)), FolderSync(emptySet(), emptyList()))
        repository.seedItem(
            MediaItem(
                id = 8,
                path = "/stale/kept.jpg",
                displayName = "kept.jpg",
                mimeType = "image/jpeg",
                dateTakenMillis = 1,
                dateModifiedMillis = 1,
                durationMillis = 0,
                isFavorite = false,
                isTrashed = false,
                contentUri = "content://media/8",
                tagCount = 0,
                tagsKnown = false,
            ),
        )
        val saved = repository.saveSidecar(8, photo.absolutePath, """{"general":{"solo":0.9}}""")
        assertTrue(saved is SidecarSaveResult.Saved)
        val cached = repository.cachedItem(8)
        assertEquals(photo.absolutePath, cached?.path)
        assertEquals(1, cached?.tagCount)
        assertTrue(cached?.tagsKnown == true)
    }

    @Test
    fun hideAlbumBumpsThePhotoPageGeneration() = runBlocking {
        val before = generation()
        repository.hideAlbum("/storage/emulated/0/Pictures/Secret")
        val deadline = System.currentTimeMillis() + 5_000
        var after = generation()
        while (after == before && System.currentTimeMillis() < deadline) {
            Thread.sleep(50)
            after = generation()
        }
        assertTrue("photo pages stayed on generation $before", after > before)
    }

    private fun generation(): Int {
        val field = MediaRepository::class.java.getDeclaredField("generation")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val flow = field.get(repository) as MutableStateFlow<Int>
        return flow.value
    }

    private fun scanned(id: Long, file: File) = ScannedMedia(
        id = id,
        path = file.absolutePath,
        displayName = file.name,
        mimeType = "image/jpeg",
        sizeBytes = file.length(),
        width = 1,
        height = 1,
        dateTakenMillis = 1_000L,
        dateModifiedMillis = file.lastModified(),
        durationMillis = 0L,
        isFavorite = false,
        isTrashed = false,
    )
}
