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
import com.akoshreyu.seiri.data.db.FolderEntity
import com.akoshreyu.seiri.data.db.ItemEntity
import com.akoshreyu.seiri.data.db.LibraryDao
import com.akoshreyu.seiri.data.db.SeiriDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AlbumFolderLayoutTest {
    private lateinit var database: SeiriDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun columnSetterRejectsOneAndNine() = runBlocking {
        val dao = database.library()
        val path = "/storage/emulated/0/Pictures/Album"
        insertFolder(dao, path)
        assertFalse(dao.setAlbumColumns(path, 1))
        assertNull(dao.folderByPath(path)!!.columns)
        assertFalse(dao.setAlbumColumns(path, 9))
        assertNull(dao.folderByPath(path)!!.columns)
        assertTrue(dao.setAlbumColumns(path, 3))
        assertEquals(3, dao.folderByPath(path)!!.columns)
        assertTrue(dao.setAlbumColumns(path, null))
        assertNull(dao.folderByPath(path)!!.columns)
    }

    @Test
    fun backdropSetterRejectsAnIdFromAnotherFolder() = runBlocking {
        val dao = database.library()
        val album = "/storage/emulated/0/Pictures/Album"
        val other = "/storage/emulated/0/Pictures/Other"
        val albumId = insertFolder(dao, album)
        val otherId = insertFolder(dao, other)
        insertItem(dao, id = 1, folderId = albumId, path = "$album/a.jpg")
        insertItem(dao, id = 2, folderId = otherId, path = "$other/b.jpg")
        assertFalse(dao.setAlbumBackdrop(album, 2L))
        assertNull(dao.folderByPath(album)!!.backdropItemId)
        assertTrue(dao.setAlbumBackdrop(album, 1L))
        assertEquals(1L, dao.folderByPath(album)!!.backdropItemId)
        assertTrue(dao.setAlbumBackdrop(album, null))
        assertNull(dao.folderByPath(album)!!.backdropItemId)
    }

    private suspend fun insertFolder(dao: LibraryDao, path: String): Long = dao.insertFolder(
        FolderEntity(
            path = path,
            name = path.substringAfterLast('/'),
            hidden = false,
            pinned = false,
            pinOrder = 0,
            backdropItemId = null,
            columns = null,
            itemCount = 1,
            totalSize = 1,
            newestItemId = null,
        ),
    )

    private suspend fun insertItem(dao: LibraryDao, id: Long, folderId: Long, path: String) {
        dao.upsertItems(
            listOf(
                ItemEntity(
                    id = id,
                    path = path,
                    folderId = folderId,
                    name = path.substringAfterLast('/'),
                    mime = "image/jpeg",
                    type = "image",
                    size = 1,
                    width = 1,
                    height = 1,
                    dateTaken = id,
                    dateModified = id,
                    duration = 0,
                    sidecarPath = null,
                    sidecarMtime = 0,
                    sidecarSize = 0,
                    rating = null,
                    tagCount = 0,
                    isFavorite = false,
                    isTrashed = false,
                ),
            ),
        )
    }
}
