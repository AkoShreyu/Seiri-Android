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
import com.akoshreyu.seiri.data.db.ItemTagEntity
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.data.db.TagEntity
import com.akoshreyu.seiri.tags.SidecarFiles
import com.akoshreyu.seiri.tags.TagCategory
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
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FileActionsTest {
    private lateinit var root: File
    private lateinit var database: SeiriDatabase
    private lateinit var files: JavaPairIo
    private lateinit var media: FakeMedia
    private lateinit var actions: FileActions

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        root = File(context.cacheDir, "actions-${System.nanoTime()}").apply { mkdirs() }
        database = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java).allowMainThreadQueries().build()
        files = JavaPairIo()
        media = FakeMedia()
        actions = FileActions(RoomActionIndex(database, SidecarEditor(database, FileSidecarStore)), files, media)
    }

    @After
    fun tearDown() {
        database.close()
        root.deleteRecursively()
    }

    @Test
    fun renameCarriesSidecarBytes() = runBlocking {
        val item = seed(7, "photo.jpg", "smile\n")
        media.scanId = item.id
        val report = actions.rename(item.id, "portrait")
        assertTrue(report.errors.isEmpty())
        val moved = database.library().item(item.id)!!
        assertEquals("portrait.jpg", moved.name)
        assertEquals("smile\n", SidecarFiles.fileFor(moved.path).readText())
        assertFalse(File(item.path).exists())
        assertFalse(SidecarFiles.fileFor(item.path).exists())
    }

    @Test
    fun sidecarFailurePutsTheMediaBack() = runBlocking {
        val item = seed(3, "photo.jpg", "keep\n")
        val scripted = FailTxtOnce(files)
        actions = FileActions(RoomActionIndex(database, SidecarEditor(database, FileSidecarStore)), scripted, media)
        media.scanId = item.id
        val report = actions.rename(item.id, "portrait")
        assertEquals(FileActions.SIDECAR_ROLLBACK, report.errors.single().reason)
        assertEquals("keep\n", SidecarFiles.fileFor(item.path).readText())
        assertTrue(File(item.path).readText().isNotEmpty())
        assertFalse(File(root, "portrait.jpg").exists())
        assertEquals(item.path, database.library().item(item.id)!!.path)
    }

    @Test
    fun roomFailurePutsBothFilesBack() = runBlocking {
        val item = seed(4, "photo.jpg", "keep\n")
        val real = RoomActionIndex(database, SidecarEditor(database, FileSidecarStore))
        actions = FileActions(ThrowingRename(real), files, media)
        media.scanId = item.id
        val report = actions.rename(item.id, "portrait")
        assertEquals(FileActions.ROOM_ROLLBACK, report.errors.single().reason)
        assertTrue(File(item.path).exists())
        assertEquals("keep\n", SidecarFiles.fileFor(item.path).readText())
        assertFalse(File(root, "portrait.jpg").exists())
    }

    @Test
    fun outsideSidecarChangeIsRefused() = runBlocking {
        val item = seed(8, "photo.jpg", "rating: general\nsmile\n", indexedMtime = 1L)
        val report = actions.rename(item.id, "portrait")
        assertEquals(FileActions.OUTSIDE, report.errors.single().reason)
        assertTrue(File(item.path).exists())
        assertFalse(File(root, "portrait.jpg").exists())
        val reloaded = database.library().item(item.id)!!
        assertEquals(item.path, reloaded.path)
        assertTrue(reloaded.tagCount >= 1)
    }

    @Test
    fun collisionLeavesTheDestinationUntouched() = runBlocking {
        val item = seed(9, "photo.jpg", "source\n")
        val dest = File(root, "portrait.jpg")
        dest.writeText("KEEP")
        val report = actions.rename(item.id, "portrait")
        assertEquals(FileActions.COLLISION, report.errors.single().reason)
        assertEquals("KEEP", dest.readText())
        assertEquals("source\n", SidecarFiles.fileFor(item.path).readText())
        assertTrue(File(item.path).exists())
    }

    @Test
    fun rekeyMovesItemTagsInOneTransaction() = runBlocking {
        val item = seed(7, "photo.jpg", "smile\n")
        val tagId = database.library().insertTag(
            TagEntity(name = "smile", displayName = "smile", category = TagCategory.GENERAL, usageCount = 1),
        )
        database.library().insertItemTags(listOf(ItemTagEntity(item.id, tagId)))
        media.renameResult = { _, name ->
            val destination = File(root, name)
            files.rename(item.path, destination.path)
            StoredFile(id = 99, path = destination.path, name = name, favorite = false, trashed = false)
        }
        val report = actions.rename(item.id, "portrait")
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        assertNull(database.library().item(7))
        val moved = database.library().item(99)!!
        assertEquals("portrait.jpg", moved.name)
        assertEquals(listOf(tagId), database.library().itemTagIds(99))
        assertEquals("smile\n", SidecarFiles.fileFor(moved.path).readText())
    }

    @Test
    fun favouriteDoesNotTouchTheSidecar() = runBlocking {
        val item = seed(2, "photo.jpg", "stay\n")
        val report = actions.favorite(listOf(item.id), true)
        assertTrue(report.errors.isEmpty())
        assertTrue(database.library().item(item.id)!!.isFavorite)
        assertEquals("stay\n", SidecarFiles.fileFor(item.path).readText())
    }

    @Test
    fun trashKeepsTheSidecarAndTheTags() = runBlocking {
        val item = seed(6, "photo.jpg", "stay\n")
        val tagId = database.library().insertTag(
            TagEntity(name = "stay", displayName = "stay", category = TagCategory.GENERAL, usageCount = 1),
        )
        database.library().insertItemTags(listOf(ItemTagEntity(item.id, tagId)))
        val trashedPath = "${root.path}/.trashed-photo.jpg"
        media.trashRows = listOf(StoredFile(item.id, trashedPath, ".trashed-photo.jpg", favorite = false, trashed = true))
        val report = actions.trash(listOf(item.id), true)
        assertTrue(report.errors.isEmpty())
        val stored = database.library().item(item.id)!!
        assertTrue(stored.isTrashed)
        assertEquals(trashedPath, stored.path)
        assertEquals(SidecarFiles.fileFor(item.path).path, stored.sidecarPath)
        assertTrue(SidecarFiles.fileFor(item.path).exists())
        assertEquals(listOf(tagId), database.library().itemTagIds(item.id))
        media.trashRows = listOf(StoredFile(item.id, item.path, item.name, favorite = false, trashed = false))
        actions.trash(listOf(item.id), false)
        assertFalse(database.library().item(item.id)!!.isTrashed)
        assertTrue(SidecarFiles.fileFor(item.path).exists())
    }

    @Test
    fun permanentDeleteRemovesTheSidecarAndTheRow() = runBlocking {
        val item = seed(11, "photo.jpg", "gone\n")
        val tagId = database.library().insertTag(
            TagEntity(name = "gone", displayName = "gone", category = TagCategory.GENERAL, usageCount = 1),
        )
        database.library().insertItemTags(listOf(ItemTagEntity(item.id, tagId)))
        val report = actions.delete(listOf(item.id))
        assertTrue(report.errors.isEmpty())
        assertNull(database.library().item(item.id))
        assertFalse(SidecarFiles.fileFor(item.path).exists())
        assertTrue(database.library().itemTagIds(item.id).isEmpty())
    }

    @Test
    fun oneMissingIdDoesNotStopTheNextFile() = runBlocking {
        val item = seed(2, "b.jpg", null)
        media.trashRows = listOf(StoredFile(item.id, item.path, item.name, favorite = false, trashed = true))
        val report = actions.trash(listOf(1L, item.id), true)
        assertEquals(FileActions.MISSING, report.errors.single().reason)
        assertEquals("1", report.errors.single().name)
        assertTrue(database.library().item(item.id)!!.isTrashed)
    }

    private suspend fun seed(
        id: Long,
        name: String,
        sidecar: String?,
        indexedMtime: Long? = null,
    ): ItemEntity {
        val mediaFile = File(root, name)
        mediaFile.writeText("bytes-$id")
        val side = sidecar?.let {
            val file = SidecarFiles.fileFor(mediaFile.path)
            file.writeText(it)
            file
        }
        val dao = database.library()
        val folderId = dao.folderId(root.path) ?: dao.insertFolder(
            FolderEntity(
                path = root.path,
                name = root.name,
                hidden = false,
                pinned = false,
                pinOrder = 0,
                backdropItemId = null,
                columns = null,
                itemCount = 0,
                totalSize = 0,
                newestItemId = null,
            ),
        )
        val entity = ItemEntity(
            id = id,
            path = mediaFile.path,
            folderId = folderId,
            name = name,
            mime = "image/jpeg",
            type = "image",
            size = mediaFile.length(),
            width = 1,
            height = 1,
            dateTaken = id,
            dateModified = id,
            duration = 0,
            sidecarPath = side?.path,
            sidecarMtime = indexedMtime ?: side?.lastModified() ?: 0L,
            sidecarSize = side?.length() ?: 0L,
            rating = null,
            tagCount = 0,
            isFavorite = false,
            isTrashed = false,
        )
        dao.upsertItems(listOf(entity))
        return entity
    }

    private class FakeMedia : MediaPort {
        var scanId: Long = 1
        var renameResult: ((Long, String) -> StoredFile?)? = null
        var trashRows: List<StoredFile> = emptyList()

        override fun tryRename(id: Long, displayName: String): StoredFile? = renameResult?.invoke(id, displayName)

        override fun scan(path: String): StoredFile = StoredFile(
            id = scanId,
            path = path,
            name = path.substringAfterLast('/'),
            favorite = false,
            trashed = false,
        )

        override fun snapshot(id: Long): StoredFile? = null

        override fun favorite(ids: List<Long>, favorite: Boolean): MediaStep = MediaStep.Applied(
            ids.map { StoredFile(it, "", "", favorite, false) },
        )

        override fun trash(ids: List<Long>, trash: Boolean): MediaStep = MediaStep.Applied(trashRows)

        override fun delete(ids: List<Long>): MediaStep = MediaStep.Applied(emptyList())
    }

    private class FailTxtOnce(private val real: PairIo) : PairIo {
        private var armed = true

        override fun exists(path: String) = real.exists(path)

        override fun sidecarStat(mediaPath: String) = real.sidecarStat(mediaPath)

        override fun rename(from: String, to: String) {
            if (armed && to.endsWith(".txt")) {
                armed = false
                throw IOException("txt")
            }
            real.rename(from, to)
        }

        override fun delete(path: String) = real.delete(path)
    }

    private class ThrowingRename(private val real: ActionIndex) : ActionIndex by real {
        override suspend fun applyRename(previous: ItemEntity, stored: StoredFile, sidecar: SidecarStat): Unit =
            throw IOException("room")
    }
}
