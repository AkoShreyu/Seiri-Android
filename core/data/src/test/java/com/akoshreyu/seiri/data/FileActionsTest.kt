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
        val item = seed(8, "photo.jpg", """{"rating":{"general":0.9},"general":{"smile":0.8}}""", indexedMtime = 1L)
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
        val item = seed(6, "photo.jpg", """{"general":{"stay":0.9}}""")
        val tagId = database.library().insertTag(
            TagEntity(name = "stay", displayName = "stay", category = TagCategory.GENERAL, usageCount = 1),
        )
        database.library().insertItemTags(listOf(ItemTagEntity(item.id, tagId)))
        val trashedPath = "${root.path}/.trash-storage/.trashed-9-photo.jpg"
        media.trashRows = listOf(StoredFile(item.id, trashedPath, ".trashed-9-photo.jpg", favorite = false, trashed = true))
        val report = actions.trash(listOf(item.id), true)
        assertTrue(report.errors.isEmpty())
        val stored = database.library().item(item.id)!!
        assertTrue(stored.isTrashed)
        assertEquals(File(trashedPath).invariantSeparatorsPath, File(stored.path).invariantSeparatorsPath)
        assertEquals(item.folderId, stored.folderId)
        assertEquals(SidecarFiles.fileFor(item.path).invariantSeparatorsPath, File(stored.sidecarPath!!).invariantSeparatorsPath)
        assertTrue(SidecarFiles.fileFor(item.path).exists())
        assertEquals(listOf(tagId), database.library().itemTagIds(item.id))
        media.trashRows = listOf(StoredFile(item.id, item.path, item.name, favorite = false, trashed = false))
        actions.trash(listOf(item.id), false)
        val restored = database.library().item(item.id)!!
        assertFalse(restored.isTrashed)
        assertEquals(File(item.path).invariantSeparatorsPath, File(restored.path).invariantSeparatorsPath)
        assertEquals(item.folderId, restored.folderId)
        assertEquals(SidecarFiles.fileFor(item.path).path, restored.sidecarPath)
        assertEquals(listOf(tagId), database.library().itemTagIds(item.id))
        assertTrue(SidecarFiles.fileFor(item.path).exists())
    }

    @Test
    fun permanentDeleteOfAnInPlaceTrashedPhotoRemovesTheOriginalSidecar() = runBlocking {
        val item = seed(12, "photo.jpg", """{"general":{"gone":0.9}}""")
        val tagId = database.library().insertTag(
            TagEntity(name = "gone", displayName = "gone", category = TagCategory.GENERAL, usageCount = 1),
        )
        database.library().insertItemTags(listOf(ItemTagEntity(item.id, tagId)))
        val side = SidecarFiles.fileFor(item.path)
        val trashed = File(root, ".trashed-9-photo.jpg")
        database.library().setTrashed(item.id, trashed.invariantSeparatorsPath, trashed.name, true)
        val report = actions.delete(listOf(item.id))
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        assertNull(database.library().item(item.id))
        assertFalse(side.exists())
        assertFalse(File(root, ".trashed-9-photo.seiri.json").exists())
        assertTrue(database.library().itemTagIds(item.id).isEmpty())
    }

    @Test
    fun permanentDeleteOfATrashStoragePhotoRemovesTheAlbumSidecar() = runBlocking {
        val item = seed(13, "photo.jpg", """{"general":{"gone":0.9}}""")
        val side = SidecarFiles.fileFor(item.path)
        val trashed = File(root, ".trash-storage/.trashed-9-photo.jpg")
        database.library().setTrashed(item.id, trashed.invariantSeparatorsPath, trashed.name, true)
        val report = actions.delete(listOf(item.id))
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        assertNull(database.library().item(item.id))
        assertFalse(side.exists())
        assertFalse(File(trashed.parentFile, "photo.seiri.json").exists())
        assertFalse(File(trashed.parentFile, ".trashed-9-photo.seiri.json").exists())
    }

    @Test
    fun trashedDeleteRemovesSidecarEvenWhenChangedOutside() = runBlocking {
        val item = seed(14, "photo.jpg", """{"general":{"stay":0.9}}""")
        val side = SidecarFiles.fileFor(item.path)
        val trashed = File(root, ".trashed-9-photo.jpg")
        database.library().setTrashed(item.id, trashed.invariantSeparatorsPath, trashed.name, true)
        side.writeText("""{"rating":{"general":0.9},"general":{"edited":0.8}}""")
        val report = actions.delete(listOf(item.id))
        assertTrue(report.errors.isEmpty())
        assertFalse(side.exists())
        assertNull(database.library().item(item.id))
    }

    @Test
    fun inPlaceTrashRenamesSidecarAndRestoreReloadsIt() = runBlocking {
        val item = seed(18, "sunset.jpg", """{"general":{"sky":0.9}}""")
        val originalSide = SidecarFiles.fileFor(item.path)
        val trashedMedia = File(root, ".trashed-123-sunset.jpg")
        val trashedSide = SidecarFiles.trashedFileFor(trashedMedia.path)
        media.trashRows = listOf(StoredFile(item.id, trashedMedia.path, trashedMedia.name, favorite = false, trashed = true, mime = "image/jpeg"))
        val trashReport = actions.trash(listOf(item.id), true)
        assertTrue(trashReport.errors.isEmpty())
        assertFalse(originalSide.exists())
        assertTrue(trashedSide.exists())

        // Simulate outside edit while trashed; restore should move back and reload metadata.
        trashedSide.writeText("""{"rating":{"general":0.9},"general":{"sky":0.9,"cloud":0.8}}""")
        media.trashRows = listOf(StoredFile(item.id, item.path, item.name, favorite = false, trashed = false, mime = "image/jpeg"))
        val restoreReport = actions.trash(listOf(item.id), false)
        assertTrue(restoreReport.errors.isEmpty())
        assertFalse(trashedSide.exists())
        assertTrue(originalSide.exists())
        val restored = database.library().item(item.id)!!
        assertFalse(restored.isTrashed)
        assertEquals("general", restored.rating)
        assertEquals(2, restored.tagCount)
    }

    @Test
    fun foreignTrashedUnindexedItemCanBeRestoredAndDeleted() = runBlocking {
        val foreignId = 555L
        val trashedPath = File(root, ".trashed-77-foreign.jpg").path
        media.snapshots[foreignId] = StoredFile(foreignId, trashedPath, ".trashed-77-foreign.jpg", favorite = false, trashed = true, mime = "image/jpeg")
        media.trashRows = listOf(StoredFile(foreignId, File(root, "foreign.jpg").path, "foreign.jpg", favorite = false, trashed = false, mime = "image/jpeg"))
        val restoreReport = actions.trash(listOf(foreignId), false)
        assertTrue(restoreReport.errors.isEmpty())
        assertEquals(listOf(foreignId), media.lastTrashIds)

        val deleteReport = actions.delete(listOf(foreignId))
        assertTrue(deleteReport.errors.isEmpty())
    }

    @Test
    fun finishDeleteRefusesToDropRowWhenMediaStoreStillHasItem() = runBlocking {
        val item = seed(19, "stubborn.jpg", """{"general":{"keep":0.9}}""")
        val side = SidecarFiles.fileFor(item.path)
        media.snapshots[item.id] = StoredFile(item.id, item.path, item.name, favorite = false, trashed = true, mime = "image/jpeg")
        val report = actions.finishDelete(listOf(item.id))
        assertEquals(FileActions.DELETE_REJECTED, report.errors.single().reason)
        assertTrue(side.exists())
        assertTrue(database.library().item(item.id) != null)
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

    @Test
    fun copyBytesMatchAndCopyIsNotFavourite() = runBlocking {
        val item = seed(7, "photo.jpg", "smile\n", favorite = true)
        val tagId = database.library().insertTag(
            TagEntity(name = "smile", displayName = "smile", category = TagCategory.GENERAL, usageCount = 1),
        )
        database.library().insertItemTags(listOf(ItemTagEntity(item.id, tagId)))
        val dest = File(root, "out").apply { mkdirs() }
        media.scanId = 70
        val report = actions.copy(item.id, dest.path)
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        val copiedFile = File(dest, "photo.jpg")
        assertTrue(File(item.path).readBytes().contentEquals(copiedFile.readBytes()))
        assertEquals("smile\n", SidecarFiles.fileFor(copiedFile.path).readText())
        assertEquals("smile\n", SidecarFiles.fileFor(item.path).readText())
        assertTrue(File(item.path).exists())
        val copied = database.library().item(70)!!
        assertFalse(copied.isFavorite)
        assertTrue(database.library().item(item.id)!!.isFavorite)
        assertEquals(listOf(tagId), database.library().itemTagIds(70))
        assertEquals(listOf(tagId), database.library().itemTagIds(item.id))
        assertEquals(2, usage(tagId))
        assertEquals(database.library().folderId(FolderRules.normalizeFolderPath(dest.path)), copied.folderId)
        assertTrue(dest.listFiles()!!.none { it.name.endsWith(JavaPairIo.TEMP_SUFFIX) })
    }

    @Test
    fun moveSidecarFailureRollsThePairBack() = runBlocking {
        val item = seed(3, "photo.jpg", "keep\n")
        val dest = File(root, "dest").apply { mkdirs() }
        actions = FileActions(RoomActionIndex(database, SidecarEditor(database, FileSidecarStore)), FailTxtOnce(files), media)
        media.scanId = item.id
        val report = actions.move(item.id, dest.path)
        assertEquals(FileActions.SIDECAR_ROLLBACK, report.errors.single().reason)
        assertEquals("keep\n", SidecarFiles.fileFor(item.path).readText())
        assertEquals("bytes-3", File(item.path).readText())
        assertFalse(File(dest, "photo.jpg").exists())
        assertFalse(SidecarFiles.fileFor(File(dest, "photo.jpg").path).exists())
        assertEquals(item.path, database.library().item(item.id)!!.path)
    }

    @Test
    fun moveCollisionLeavesTheDestinationUntouched() = runBlocking {
        val item = seed(9, "photo.jpg", "source\n")
        val destDir = File(root, "dest").apply { mkdirs() }
        val dest = File(destDir, "photo.jpg")
        dest.writeText("KEEP")
        val report = actions.move(item.id, destDir.path)
        assertEquals(FileActions.COLLISION, report.errors.single().reason)
        assertEquals("KEEP", dest.readText())
        assertEquals("source\n", SidecarFiles.fileFor(item.path).readText())
        assertTrue(File(item.path).exists())
        assertFalse(SidecarFiles.fileFor(dest.path).exists())
    }

    @Test
    fun cancelStopsBeforeTheNextFile() = runBlocking {
        val first = seed(1, "done.jpg", "done\n")
        val second = seed(2, "later.jpg", "later\n")
        val dest = File(root, "dest").apply { mkdirs() }
        media.scanIds = { path -> if (path.endsWith("done.jpg")) first.id else second.id }
        var checks = 0
        val report = actions.moveAll(listOf(first.id, second.id), dest.path) {
            checks += 1
            checks > 1
        }
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        val moved = File(dest, "done.jpg")
        assertEquals("bytes-1", moved.readText())
        assertEquals("done\n", SidecarFiles.fileFor(moved.path).readText())
        assertFalse(File(first.path).exists())
        assertEquals(moved.invariantSeparatorsPath, File(database.library().item(first.id)!!.path).invariantSeparatorsPath)
        assertFalse(File(dest, "later.jpg").exists())
        assertTrue(File(second.path).exists())
        assertEquals("later\n", SidecarFiles.fileFor(second.path).readText())
        assertEquals(File(second.path).invariantSeparatorsPath, File(database.library().item(second.id)!!.path).invariantSeparatorsPath)
    }

    @Test
    fun moveRekeysTagsWhenTheScanIdChanges() = runBlocking {
        val item = seed(7, "photo.jpg", "smile\n", favorite = true)
        val tagId = database.library().insertTag(
            TagEntity(name = "smile", displayName = "smile", category = TagCategory.GENERAL, usageCount = 1),
        )
        database.library().insertItemTags(listOf(ItemTagEntity(item.id, tagId)))
        val dest = File(root, "dest").apply { mkdirs() }
        media.scanId = 99
        val report = actions.move(item.id, dest.path)
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        assertNull(database.library().item(7))
        val moved = database.library().item(99)!!
        assertTrue(moved.isFavorite)
        assertEquals(listOf(tagId), database.library().itemTagIds(99))
        assertTrue(database.library().itemTagIds(7).isEmpty())
        assertEquals(File(dest, "photo.jpg").invariantSeparatorsPath, File(moved.path).invariantSeparatorsPath)
        assertEquals("smile\n", SidecarFiles.fileFor(moved.path).readText())
        assertFalse(File(item.path).exists())
        assertEquals(1, usage(tagId))
    }

    @Test
    fun failedMidPairRollsBackAndCancelSkipsTheRest() = runBlocking {
        val first = seed(1, "done.jpg", null)
        val mid = seed(2, "mid.jpg", "mid\n")
        val later = seed(3, "later.jpg", "later\n")
        val dest = File(root, "dest").apply { mkdirs() }
        actions = FileActions(RoomActionIndex(database, SidecarEditor(database, FileSidecarStore)), FailTxtOnce(files), media)
        media.scanIds = { path ->
            val norm = path.replace('\\', '/')
            when {
                norm.endsWith("done.jpg") -> first.id
                norm.endsWith("mid.jpg") -> mid.id
                else -> later.id
            }
        }
        var checks = 0
        val report = actions.moveAll(listOf(first.id, mid.id, later.id), dest.path) {
            checks += 1
            checks > 2
        }
        assertEquals(FileActions.SIDECAR_ROLLBACK, report.errors.single().reason)
        assertEquals("bytes-1", File(dest, "done.jpg").readText())
        assertEquals(File(dest, "done.jpg").invariantSeparatorsPath, File(database.library().item(first.id)!!.path).invariantSeparatorsPath)
        assertEquals("bytes-2", File(mid.path).readText())
        assertEquals("mid\n", SidecarFiles.fileFor(mid.path).readText())
        assertFalse(File(dest, "mid.jpg").exists())
        assertEquals(File(mid.path).invariantSeparatorsPath, File(database.library().item(mid.id)!!.path).invariantSeparatorsPath)
        assertFalse(File(dest, "later.jpg").exists())
        assertEquals("later\n", SidecarFiles.fileFor(later.path).readText())
        assertEquals(File(later.path).invariantSeparatorsPath, File(database.library().item(later.id)!!.path).invariantSeparatorsPath)
    }

    @Test
    fun albumRenameUpdatesFolderPathAndCarriesNestedPairs() = runBlocking {
        val album = File(root, "Vacation")
        val direct = seed(21, "photo.jpg", "smile\n", directory = album)
        val nested = seed(22, "inner.jpg", "nest\n", directory = File(album, "nested"))
        media.scanIds = { path ->
            val norm = path.replace('\\', '/')
            when {
                norm.endsWith("/photo.jpg") -> direct.id
                norm.endsWith("/inner.jpg") -> nested.id
                else -> error(path)
            }
        }
        val holiday = File(root, "Holiday")
        val report = actions.renameFolder(album.path, "Holiday")
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        assertEquals(listOf(album.invariantSeparatorsPath to holiday.invariantSeparatorsPath), report.movedFolders)
        assertFalse(album.exists())
        assertTrue(holiday.isDirectory)
        val moved = database.library().item(direct.id)!!
        assertEquals(File(holiday, "photo.jpg").invariantSeparatorsPath, File(moved.path).invariantSeparatorsPath)
        assertEquals(direct.folderId, moved.folderId)
        assertEquals("smile\n", SidecarFiles.fileFor(moved.path).readText())
        assertFalse(SidecarFiles.fileFor(direct.path).exists())
        val movedNested = database.library().item(nested.id)!!
        assertEquals(File(holiday, "nested/inner.jpg").invariantSeparatorsPath, File(movedNested.path).invariantSeparatorsPath)
        assertEquals("nest\n", SidecarFiles.fileFor(movedNested.path).readText())
        val folders = database.library().allFolders()
        val renamed = folders.single { it.id == direct.folderId }
        assertEquals(holiday.invariantSeparatorsPath, renamed.path)
        assertEquals("Holiday", renamed.name)
        val renamedNested = folders.single { it.id == nested.folderId }
        assertEquals(File(holiday, "nested").invariantSeparatorsPath, renamedNested.path)
        assertEquals("nested", renamedNested.name)
    }

    @Test
    fun albumRenameRestoresTheDirectoryWhenTheLibraryUpdateFails() = runBlocking {
        val album = File(root, "Vacation")
        val item = seed(23, "photo.jpg", "keep\n", directory = album)
        val real = RoomActionIndex(database, SidecarEditor(database, FileSidecarStore))
        actions = FileActions(ThrowingFolderRename(real), files, media)
        media.scanId = item.id
        val report = actions.renameFolder(album.path, "Holiday")
        assertEquals(FileActions.ROOM_ROLLBACK, report.errors.single().reason)
        assertFalse(report.changed)
        assertTrue(report.movedFolders.isEmpty())
        assertTrue(album.isDirectory)
        assertFalse(File(root, "Holiday").exists())
        assertEquals("bytes-23", File(album, "photo.jpg").readText())
        assertEquals("keep\n", SidecarFiles.fileFor(item.path).readText())
        assertEquals(item.path.replace('\\', '/'), database.library().item(item.id)!!.path)
        assertEquals(album.invariantSeparatorsPath, database.library().allFolders().single { it.id == item.folderId }.path)
    }

    @Test
    fun caseOnlyAlbumRenameKeepsTheNewCasing() = runBlocking {
        val album = File(root, "RenamedC")
        val item = seed(24, "photo.jpg", "smile\n", directory = album)
        val folding = CaseFoldDirs(files)
        actions = FileActions(RoomActionIndex(database, SidecarEditor(database, FileSidecarStore)), folding, media)
        media.scanId = item.id
        val report = actions.renameFolder(album.path, "renamedc")
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        assertEquals("renamedc", exactChild(root, "renamedc"))
        assertEquals(FolderRules.normalizeFolderPath(File(root, "renamedc").path), FolderRules.normalizeFolderPath(database.library().item(item.id)!!.path).substringBeforeLast('/'))
        assertTrue(root.list().orEmpty().none { it.startsWith(".seiri-rename-") })
    }

    @Test
    fun caseOnlyAlbumRenameRestoresTheOriginalCasingWhenTheLibraryUpdateFails() = runBlocking {
        val album = File(root, "RenamedC")
        val item = seed(25, "photo.jpg", "keep\n", directory = album)
        val real = RoomActionIndex(database, SidecarEditor(database, FileSidecarStore))
        actions = FileActions(ThrowingFolderRename(real), CaseFoldDirs(files), media)
        media.scanId = item.id
        val report = actions.renameFolder(album.path, "renamedc")
        assertEquals(FileActions.ROOM_ROLLBACK, report.errors.single().reason)
        assertEquals("RenamedC", exactChild(root, "renamedc"))
        assertEquals(FolderRules.normalizeFolderPath(album.path), FolderRules.normalizeFolderPath(database.library().item(item.id)!!.path).substringBeforeLast('/'))
        assertEquals(FolderRules.normalizeFolderPath(album.path), database.library().allFolders().single { it.id == item.folderId }.path)
        assertTrue(root.list().orEmpty().none { it.startsWith(".seiri-rename-") })
    }

    @Test
    fun albumDeleteTrashesDirectItemsAndLeavesTheDirectory() = runBlocking {
        val album = File(root, "Vacation")
        val direct = seed(30, "photo.jpg", "stay\n", directory = album)
        val nested = seed(31, "inner.jpg", "nest\n", directory = File(album, "nested"))
        media.trashRows = listOf(
            StoredFile(direct.id, direct.path, direct.name, favorite = false, trashed = true),
        )
        val report = actions.trashFolders(listOf(album.path))
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        assertEquals(listOf(direct.id), media.lastTrashIds)
        val trashed = database.library().item(direct.id)!!
        assertTrue(trashed.isTrashed)
        assertFalse(database.library().item(nested.id)!!.isTrashed)
        assertTrue(album.isDirectory)
        assertEquals("bytes-30", File(direct.path).readText())
        assertEquals("stay\n", SidecarFiles.fileFor(direct.path).readText())
        assertTrue(File(album, "nested/inner.jpg").exists())
    }

    @Test
    fun moveOfAnUnsharedSidecarStillTakesIt() = runBlocking {
        val item = seed(40, "photo.jpg", "smile\n")
        val dest = File(root, "dest").apply { mkdirs() }
        media.scanId = 70
        val report = actions.move(item.id, dest.path)
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        assertFalse(SidecarFiles.fileFor(item.path).exists())
        assertEquals("smile\n", SidecarFiles.fileFor(File(dest, "photo.jpg").path).readText())
    }

    @Test
    fun moveCopiesASharedSidecarAndLeavesTheSibling() = runBlocking {
        val jpeg = seed(41, "shot.jpg", "smile\n")
        val png = seed(42, "shot.png", "smile\n")
        alignSidecar(jpeg.id)
        alignSidecar(png.id)
        val dest = File(root, "dest").apply { mkdirs() }
        media.scanId = 71
        val report = actions.move(jpeg.id, dest.path)
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        assertEquals("smile\n", SidecarFiles.fileFor(png.path).readText())
        assertTrue(SidecarFiles.fileFor(png.path).exists())
        assertEquals("smile\n", SidecarFiles.fileFor(File(dest, "shot.jpg").path).readText())
        assertFalse(File(jpeg.path).exists())
        val kept = database.library().item(png.id)!!
        assertEquals(
            SidecarFiles.fileFor(png.path).invariantSeparatorsPath,
            File(kept.sidecarPath!!).invariantSeparatorsPath,
        )
    }

    @Test
    fun renameCopiesASharedSidecarAndLeavesTheSibling() = runBlocking {
        val jpeg = seed(43, "shot.jpg", "smile\n")
        val png = seed(44, "shot.png", "smile\n")
        alignSidecar(jpeg.id)
        alignSidecar(png.id)
        media.scanId = jpeg.id
        val report = actions.rename(jpeg.id, "portrait")
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        assertEquals("smile\n", SidecarFiles.fileFor(png.path).readText())
        assertEquals("smile\n", SidecarFiles.fileFor(File(root, "portrait.jpg").path).readText())
        assertTrue(SidecarFiles.fileFor(png.path).exists())
        assertFalse(File(jpeg.path).exists())
    }

    @Test
    fun sharedSidecarRenameRollsBackWithoutTakingTheSiblingFile() = runBlocking {
        val jpeg = seed(45, "shot.jpg", "keep\n")
        seed(46, "shot.png", "keep\n")
        alignSidecar(jpeg.id)
        alignSidecar(46)
        val real = RoomActionIndex(database, SidecarEditor(database, FileSidecarStore))
        actions = FileActions(ThrowingRename(real), files, media)
        media.scanId = jpeg.id
        val report = actions.rename(jpeg.id, "portrait")
        assertEquals(FileActions.ROOM_ROLLBACK, report.errors.single().reason)
        assertEquals("keep\n", SidecarFiles.fileFor(jpeg.path).readText())
        assertFalse(File(root, "portrait.jpg").exists())
        assertFalse(SidecarFiles.fileFor(File(root, "portrait.jpg").path).exists())
        assertTrue(File(jpeg.path).exists())
    }

    @Test
    fun deleteKeepsASharedSidecarUntilTheLastFile() = runBlocking {
        val jpeg = seed(47, "shot.jpg", "smile\n")
        val png = seed(48, "shot.png", "smile\n")
        alignSidecar(jpeg.id)
        alignSidecar(png.id)
        val side = SidecarFiles.fileFor(jpeg.path)
        val first = actions.delete(listOf(jpeg.id))
        assertTrue(first.errors.toString(), first.errors.isEmpty())
        assertNull(database.library().item(jpeg.id))
        assertTrue(side.exists())
        assertEquals("smile\n", side.readText())
        val second = actions.delete(listOf(png.id))
        assertTrue(second.errors.toString(), second.errors.isEmpty())
        assertFalse(side.exists())
    }

    @Test
    fun deleteKeepsSidecarWhenAnUntaggedSiblingResolvesToIt() = runBlocking {
        val jpeg = seed(49, "IMG_1.HEIC", "smile\n")
        seed(50, "IMG_1.MOV", null)
        val report = actions.delete(listOf(jpeg.id))
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        val side = SidecarFiles.fileFor(jpeg.path)
        assertTrue(side.exists())
        assertEquals("smile\n", side.readText())
    }

    @Test
    fun deleteKeepsSidecarWhileATrashedSiblingOutsideTheFolderStillUsesIt() = runBlocking {
        val jpeg = seed(51, "shot.jpg", "smile\n")
        val png = seed(52, "shot.png", "smile\n")
        val trashed = File(root.parentFile, "trash-hold/.trash-storage/.trashed-9-shot.jpg")
        trashed.parentFile!!.mkdirs()
        database.library().setTrashed(jpeg.id, trashed.invariantSeparatorsPath, trashed.name, true)
        val report = actions.delete(listOf(png.id))
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        val side = SidecarFiles.fileFor(File(root, "shot.jpg").path)
        assertTrue(side.exists())
        assertEquals("smile\n", side.readText())
        assertNull(database.library().item(png.id))
        assertTrue(database.library().item(jpeg.id)!!.isTrashed)
    }

    @Test
    fun moveOfBothSharedFilesLeavesOneSidecarAtTheDestination() = runBlocking {
        val jpeg = seed(53, "shot.jpg", "smile\n")
        val png = seed(54, "shot.png", "smile\n")
        alignSidecar(jpeg.id)
        alignSidecar(png.id)
        val dest = File(root, "dest").apply { mkdirs() }
        media.scanIds = { path -> if (path.endsWith("shot.jpg")) 81L else 82L }
        val report = actions.moveAll(listOf(jpeg.id, png.id), dest.path)
        assertTrue(report.errors.toString(), report.errors.isEmpty())
        val destSide = SidecarFiles.fileFor(File(dest, "shot.jpg").path)
        assertEquals("smile\n", destSide.readText())
        assertEquals(destSide.invariantSeparatorsPath, SidecarFiles.fileFor(File(dest, "shot.png").path).invariantSeparatorsPath)
        assertFalse(SidecarFiles.fileFor(jpeg.path).exists())
        assertFalse(File(jpeg.path).exists())
        assertFalse(File(png.path).exists())
    }

    @Test
    fun sharedSidecarMoveRefusesADifferentDestinationSidecar() = runBlocking {
        val jpeg = seed(55, "shot.jpg", "smile\n")
        seed(56, "shot.png", "smile\n")
        alignSidecar(jpeg.id)
        alignSidecar(56)
        val dest = File(root, "dest").apply { mkdirs() }
        val blocking = SidecarFiles.fileFor(File(dest, "shot.jpg").path)
        blocking.parentFile!!.mkdirs()
        blocking.writeText("other\n")
        val report = actions.move(jpeg.id, dest.path)
        assertEquals(FileActions.COLLISION, report.errors.single().reason)
        assertEquals("other\n", blocking.readText())
        assertEquals("smile\n", SidecarFiles.fileFor(jpeg.path).readText())
        assertTrue(File(jpeg.path).exists())
    }

    @Test
    fun destinationTempsAreDeleted() {
        val dest = File(root, "dest").apply { mkdirs() }
        File(dest, "photo.jpg${JavaPairIo.TEMP_SUFFIX}").writeText("partial")
        File(dest, "keep.jpg").writeText("y")
        files.deleteTemps(dest.path)
        assertFalse(File(dest, "photo.jpg${JavaPairIo.TEMP_SUFFIX}").exists())
        assertEquals("y", File(dest, "keep.jpg").readText())
    }

    /** Second seed rewrites the shared .txt, so both rows must match the file that remains. */
    private suspend fun alignSidecar(id: Long) {
        val row = database.library().item(id)!!
        val side = SidecarFiles.fileFor(row.path)
        database.library().updateSidecar(
            id = id,
            sidecarPath = side.invariantSeparatorsPath,
            sidecarMtime = side.lastModified(),
            sidecarSize = side.length(),
            rating = row.rating,
            tagCount = row.tagCount,
        )
    }

    private fun usage(tagId: Long): Int {
        val cursor = database.openHelper.readableDatabase.query("SELECT usage_count FROM tags WHERE id = $tagId")
        cursor.use {
            check(it.moveToFirst())
            return it.getInt(0)
        }
    }

    private suspend fun seed(
        id: Long,
        name: String,
        sidecar: String?,
        indexedMtime: Long? = null,
        favorite: Boolean = false,
        trashed: Boolean = false,
        directory: File = root,
    ): ItemEntity {
        directory.mkdirs()
        val mediaFile = File(directory, name)
        mediaFile.writeText("bytes-$id")
        val side = sidecar?.let {
            val file = SidecarFiles.fileFor(mediaFile.path)
            file.writeText(it)
            file
        }
        val dao = database.library()
        val normalizedDir = FolderRules.normalizeFolderPath(directory.path)
        val folderId = dao.folderId(normalizedDir) ?: dao.insertFolder(
            FolderEntity(
                path = normalizedDir,
                name = directory.name,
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
            path = mediaFile.invariantSeparatorsPath,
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
            sidecarPath = side?.invariantSeparatorsPath,
            sidecarMtime = indexedMtime ?: side?.lastModified() ?: 0L,
            sidecarSize = side?.length() ?: 0L,
            rating = null,
            tagCount = 0,
            isFavorite = favorite,
            isTrashed = trashed,
        )
        dao.upsertItems(listOf(entity))
        return entity
    }

    private class FakeMedia : MediaPort {
        var scanId: Long = 1
        var scanIds: (String) -> Long = { scanId }
        var renameResult: ((Long, String) -> StoredFile?)? = null
        var trashRows: List<StoredFile> = emptyList()

        override fun tryRename(id: Long, displayName: String): StoredFile? = renameResult?.invoke(id, displayName)

        override fun scan(path: String): StoredFile = StoredFile(
            id = scanIds(path),
            path = path,
            name = File(path).name,
            favorite = false,
            trashed = false,
        )

        val snapshots: MutableMap<Long, StoredFile> = mutableMapOf()

        override fun snapshot(id: Long): StoredFile? = snapshots[id]

        override fun favorite(items: List<MediaRef>, favorite: Boolean): MediaStep = MediaStep.Applied(
            items.map { StoredFile(it.id, "", "", favorite, false) },
        )

        var lastTrashIds: List<Long> = emptyList()

        override fun trash(items: List<MediaRef>, trash: Boolean): MediaStep {
            lastTrashIds = items.map { it.id }
            return MediaStep.Applied(trashRows)
        }

        override fun delete(items: List<MediaRef>): MediaStep = MediaStep.Applied(emptyList())
    }

    /** Case-insensitive exists, and a direct case-only directory move is refused. */
    private class CaseFoldDirs(private val real: PairIo) : PairIo by real {
        override fun exists(path: String): Boolean {
            if (real.exists(path)) return true
            val file = File(path)
            val parent = file.parentFile ?: return false
            return parent.list()?.any { it.equals(file.name, ignoreCase = true) } == true
        }

        override fun sameFile(left: String, right: String): Boolean {
            if (left.equals(right, ignoreCase = true)) return exists(left)
            return real.sameFile(left, right)
        }

        override fun moveDirectory(from: String, to: String) {
            if (!from.equals(to) && from.equals(to, ignoreCase = true)) {
                throw IOException("Already exists: $to")
            }
            real.moveDirectory(from, to)
        }
    }

    private fun exactChild(parent: File, name: String): String? =
        parent.list()?.singleOrNull { it.equals(name, ignoreCase = true) }

    private class FailTxtOnce(private val real: PairIo) : PairIo {
        private var armed = true

        override fun exists(path: String) = real.exists(path)

        override fun sameFile(left: String, right: String) = real.sameFile(left, right)

        override fun sidecarStat(mediaPath: String) = real.sidecarStat(mediaPath)

        override fun rename(from: String, to: String) {
            if (armed && to.endsWith(".seiri.json")) {
                armed = false
                throw IOException("seiri.json")
            }
            real.rename(from, to)
        }

        override fun copy(from: String, to: String) {
            if (armed && to.endsWith(".seiri.json")) {
                armed = false
                throw IOException("seiri.json")
            }
            real.copy(from, to)
        }

        override fun moveDirectory(from: String, to: String) = real.moveDirectory(from, to)

        override fun deleteTemps(directory: String) = real.deleteTemps(directory)

        override fun delete(path: String) = real.delete(path)
    }

    private class ThrowingRename(private val real: ActionIndex) : ActionIndex by real {
        override suspend fun applyRename(previous: ItemEntity, stored: StoredFile, sidecar: SidecarStat): Unit =
            throw IOException("room")
    }

    private class ThrowingFolderRename(private val real: ActionIndex) : ActionIndex by real {
        override suspend fun applyFolderRename(
            folders: List<FolderEntity>,
            placements: List<FolderPlacement>,
        ): Unit = throw IOException("room")
    }
}
