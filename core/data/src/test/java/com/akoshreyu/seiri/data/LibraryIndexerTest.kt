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
import com.akoshreyu.seiri.tags.SidecarParser
import com.akoshreyu.seiri.tags.TagCategory
import kotlinx.coroutines.runBlocking
import org.junit.After
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LibraryIndexerTest {
    private lateinit var database: SeiriDatabase
    private lateinit var store: MemorySidecars

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java).build()
        store = MemorySidecars()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun incrementalScanKeepsUntouchedSidecarsAndPreservesFolderColumns() = runBlocking {
        val indexer = LibraryIndexer(database, store)
        val first = media(1, "/storage/emulated/0/Pictures/Album/a.jpg", modified = 10, size = 100)
        val second = media(2, "/storage/emulated/0/Pictures/Album/b.jpg", modified = 20, size = 200)
        store.put(first.path, """{"rating":{"sensitive":0.9},"character":{"hatsune_miku":0.8},"general":{"1girl":0.9,"long_hair":0.8,"blue_eyes":0.7}}""", mtime = 5, size = 40)
        store.put(second.path, """{"rating":{"general":0.9},"general":{"solo":0.8}}""", mtime = 6, size = 10)
        indexer.index(listOf(first, second), FolderSync(emptySet(), listOf("/storage/emulated/0/Pictures/Album")))
        val dao = database.library()
        val folder = dao.allFolders().single { it.path == "/storage/emulated/0/Pictures/Album" }
        dao.updateFolder(folder.copy(backdropItemId = 2L, columns = 5))
        val readsAfterFirst = store.reads

        indexer.index(listOf(first, second), FolderSync(emptySet(), listOf("/storage/emulated/0/Pictures/Album")))
        assertEquals(readsAfterFirst, store.reads)
        val kept = dao.allFolders().single { it.path == "/storage/emulated/0/Pictures/Album" }
        assertEquals(2L, kept.backdropItemId)
        assertEquals(5, kept.columns)
        assertTrue(kept.pinned)
        assertEquals(0, kept.pinOrder)
        assertEquals(2, kept.itemCount)
        assertEquals(300L, kept.totalSize)

        val changed = second.copy(dateModifiedMillis = 99)
        store.put(second.path, """{"rating":{"explicit":0.99},"general":{"1girl":0.8}}""", mtime = 7, size = 12)
        indexer.index(listOf(first, changed), FolderSync(emptySet(), emptyList()))
        assertEquals(readsAfterFirst + 1, store.reads)
        val updated = itemRow(2L)
        assertEquals("explicit", updated.rating)
        assertEquals(1, updated.tagCount)
        assertEquals(setOf(1L, 2L), dao.itemIdsWithTag("1girl", TagCategory.GENERAL).toSet())
        assertTrue(dao.itemIdsWithTag("long hair", TagCategory.GENERAL).contains(1L))

        val hidden = setOf("/storage/emulated/0/Pictures/Album")
        indexer.index(listOf(first, changed), FolderSync(hidden, emptyList()))
        assertEquals(0, dao.itemCount())
        assertTrue(dao.allFolders().single { it.path == hidden.single() }.hidden)
    }

    @Test
    fun trashedDotPathKeepsTagsAndRestoreRepairsTheSidecar() = runBlocking {
        val indexer = LibraryIndexer(database, store)
        val original = "/storage/emulated/0/Pictures/Album/a.jpg"
        val item = media(1, original, modified = 10, size = 100)
        store.put(original, """{"rating":{"general":0.9},"general":{"stay":0.8}}""", mtime = 5, size = 8)
        indexer.index(listOf(item), FolderSync(emptySet(), emptyList()))
        val before = database.library().item(1)!!
        val reads = store.reads
        val trashed = item.copy(
            path = "/storage/emulated/0/.trash-storage/.trashed-9-a.jpg",
            displayName = ".trashed-9-a.jpg",
            isTrashed = true,
        )
        indexer.index(listOf(trashed), FolderSync(emptySet(), emptyList()))
        val stored = database.library().item(1)!!
        assertTrue(stored.isTrashed)
        assertEquals(trashed.path, stored.path)
        assertEquals(".trashed-9-a.jpg", stored.name)
        assertEquals(before.sidecarPath, stored.sidecarPath)
        assertEquals(before.folderId, stored.folderId)
        assertEquals(reads, store.reads)
        assertTrue(database.library().itemIdsWithTag("stay", TagCategory.GENERAL).contains(1L))
        assertTrue(database.library().allFolders().none { ".trash-storage" in it.path })

        indexer.index(listOf(item), FolderSync(emptySet(), emptyList()))
        val restored = database.library().item(1)!!
        assertFalse(restored.isTrashed)
        assertEquals(original, restored.path)
        assertEquals(before.sidecarPath, restored.sidecarPath)
        assertEquals("general", restored.rating)
        assertTrue(database.library().itemIdsWithTag("stay", TagCategory.GENERAL).contains(1L))
        assertEquals(
            "/storage/emulated/0/Pictures/Album",
            database.library().allFolders().single { it.itemCount > 0 }.path,
        )
        assertTrue(store.reads > reads)
    }

    @Test
    fun trashingTheLastItemKeepsColumnsAndBackdrop() = runBlocking {
        val indexer = LibraryIndexer(database, store)
        val original = "/storage/emulated/0/Pictures/Album/a.jpg"
        val item = media(1, original, modified = 10, size = 100)
        store.put(original, """{"rating":{"general":0.9},"general":{"stay":0.8}}""", mtime = 5, size = 8)
        indexer.index(listOf(item), FolderSync(emptySet(), emptyList()))
        val dao = database.library()
        val folder = dao.allFolders().single()
        dao.updateFolder(folder.copy(columns = 4, backdropItemId = item.id))

        val trashed = item.copy(
            path = "/storage/emulated/0/.trash-storage/.trashed-9-a.jpg",
            displayName = ".trashed-9-a.jpg",
            isTrashed = true,
        )
        indexer.index(listOf(trashed), FolderSync(emptySet(), emptyList()))
        val kept = dao.allFolders().single { it.path == folder.path }
        assertEquals(folder.id, kept.id)
        assertEquals(4, kept.columns)
        assertEquals(item.id, kept.backdropItemId)
        assertEquals(0, kept.itemCount)
        assertTrue(dao.allFolders().none { ".trash-storage" in it.path })

        indexer.index(listOf(item), FolderSync(emptySet(), emptyList()))
        val restored = dao.allFolders().single { it.path == folder.path }
        assertEquals(folder.id, restored.id)
        assertEquals(4, restored.columns)
        assertEquals(item.id, restored.backdropItemId)
        assertEquals(1, restored.itemCount)
    }

    @Test
    fun progressAndCoversUpdateOnEveryBatch() = runBlocking {
        val indexer = LibraryIndexer(database, store)
        val total = 600
        val media = ArrayList<ScannedMedia>(total)
        for (index in 0 until total) {
            val item = media(
                id = index + 1L,
                path = "/storage/emulated/0/Pictures/Twitter/img_$index.jpg",
                modified = 1_000L + index,
                size = 100,
            )
            media += item
            store.put(item.path, """{"rating":{"general":0.9},"general":{"1girl":0.8}}""", mtime = 3, size = 12)
        }
        val progress = ArrayList<Triple<Int, Int, Boolean>>()
        var coverAtFirstBatch: Long? = null
        indexer.index(media, FolderSync(emptySet(), emptyList())) { indexed, count, running ->
            progress += Triple(indexed, count, running)
            if (running && indexed in 1 until total && coverAtFirstBatch == null) {
                val folder = database.library().allFolders().first { it.itemCount > 0 }
                coverAtFirstBatch = folder.newestItemId
                assertTrue(database.library().itemCount() in 1 until total)
            }
        }
        assertEquals(0, progress.first().first)
        assertTrue(progress.first().third)
        assertTrue(progress.any { it.third && it.first in 1 until total && it.second == total })
        assertEquals(total, progress.last().first)
        assertFalse(progress.last().third)
        assertNotNull(coverAtFirstBatch)

        // Second pass with no changes emits no running progress, only final idle status.
        val unchangedProgress = ArrayList<Triple<Int, Int, Boolean>>()
        indexer.index(media, FolderSync(emptySet(), emptyList())) { indexed, count, running ->
            unchangedProgress += Triple(indexed, count, running)
        }
        assertTrue(unchangedProgress.none { it.third })
        assertEquals(listOf(Triple(0, 0, false)), unchangedProgress)

        // Adding two new items reports progress 0..2 rather than 0..602.
        val added = (0 until 2).map { offset ->
            val id = total + offset + 1L
            media(
                id = id,
                path = "/storage/emulated/0/Pictures/Twitter/new_$offset.jpg",
                modified = 2_000L + offset,
                size = 100,
            ).also { item -> store.put(item.path, """{"rating":{"general":0.9},"general":{"1girl":0.8}}""", mtime = 3, size = 12) }
        }
        val incrementalProgress = ArrayList<Triple<Int, Int, Boolean>>()
        indexer.index(media + added, FolderSync(emptySet(), emptyList())) { indexed, count, running ->
            incrementalProgress += Triple(indexed, count, running)
        }
        assertEquals(Triple(0, 2, true), incrementalProgress.first())
        assertEquals(Triple(2, 2, false), incrementalProgress.last())
    }

    @Test(timeout = 120_000)
    fun indexesTenThousandItemsAndLooksUpTagsQuickly() = runBlocking {
        val indexer = LibraryIndexer(database, store)
        val media = ArrayList<ScannedMedia>(10_000)
        for (index in 0 until 10_000) {
            val item = media(
                id = index + 1L,
                path = "/storage/emulated/0/Pictures/Batch${index % 20}/img_$index.jpg",
                modified = 1_000L + index,
                size = 1_000L + index,
            )
            media += item
            store.put(item.path, sidecarFor(index), mtime = 50L + index, size = 80L + (index % 17))
        }
        val started = System.nanoTime()
        indexer.index(media, FolderSync(emptySet(), emptyList()))
        val scanMs = (System.nanoTime() - started) / 1_000_000
        println("scan 10000 items: ${scanMs}ms, sidecar reads ${store.reads}")
        assertEquals(10_000, store.reads)
        assertEquals(10_000, database.library().itemCount())

        val sample = itemRow(1L)
        val parsed = SidecarParser.parse(sidecarFor(0))
        assertEquals(parsed.rating, sample.rating)
        assertEquals(parsed.tagCount, sample.tagCount)
        assertEquals("image", sample.type)
        assertTrue(sample.sidecarPath != null)

        val expected = (0 until 10_000).filter { index ->
            SidecarParser.parse(sidecarFor(index)).general.any { it.name == "tag 0" }
        }.map { it + 1L }.toSet()
        val lookupStarted = System.nanoTime()
        val found = database.library().itemIdsWithTag("tag 0", TagCategory.GENERAL).toSet()
        val lookupMs = (System.nanoTime() - lookupStarted) / 1_000_000
        println("tag lookup tag 0: ${lookupMs}ms, hits ${found.size}")
        assertEquals(expected, found)
        assertTrue("tag lookup took ${lookupMs}ms", lookupMs < 100)

        val names = database.library().tagKeys().map { it.name }.toSet()
        assertTrue(names.contains("sensitive"))
        assertTrue(names.contains("hatsune miku") || names.contains("char 0"))
        assertTrue("underscore tags are stored with spaces", names.contains("extra 0"))
        assertTrue(names.none { it.contains('_') })

        val rescanStarted = System.nanoTime()
        val readsBefore = store.reads
        indexer.index(media, FolderSync(emptySet(), emptyList()))
        val rescanMs = (System.nanoTime() - rescanStarted) / 1_000_000
        println("incremental rescan 10000 unchanged items: ${rescanMs}ms, new sidecar reads ${store.reads - readsBefore}")
        assertEquals(readsBefore, store.reads)
        assertTrue(rescanMs < scanMs)
    }

    private fun sidecarFor(index: Int): String {
        val rating = RATINGS[index % RATINGS.size]
        val characterPart = if (index % 3 == 0) {
            ""","character":{"char ${index % 40}":0.8,"extra_${index % 5}":0.7}"""
        } else {
            ""
        }
        val generalEntries = (0 until 10).map { offset ->
            val number = (index + offset) % 300
            val name = if (offset == 0) "tag_$number" else "tag $number"
            """"$name":0.7"""
        }.toMutableList()
        if (index % 50 == 0) generalEntries += """"blue eyes":0.6"""
        if (index == 0) generalEntries += """"hatsune_miku":0.9"""
        return """{"rating":{"$rating":0.95}$characterPart,"general":{${generalEntries.joinToString(",")}}}"""
    }

    private fun media(id: Long, path: String, modified: Long, size: Long) = ScannedMedia(
        id = id,
        path = path,
        displayName = path.substringAfterLast('/'),
        mimeType = "image/jpeg",
        sizeBytes = size,
        width = 100,
        height = 80,
        dateTakenMillis = modified,
        dateModifiedMillis = modified,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
    )

    private class MemorySidecars : SidecarStore {
        private val files = HashMap<String, Entry>()
        private val readCount = AtomicInteger()
        val reads: Int get() = readCount.get()

        fun put(mediaPath: String, text: String, mtime: Long, size: Long) {
            files[mediaPath] = Entry(text, mtime, size)
        }

        override fun stat(mediaPath: String): SidecarStat {
            val entry = files[mediaPath] ?: return SidecarStat(null, 0, 0)
            return SidecarStat(path = "${mediaPath.substringBeforeLast('.')}.seiri.json", mtimeMillis = entry.mtime, sizeBytes = entry.size)
        }

        override fun read(mediaPath: String): String {
            readCount.incrementAndGet()
            return files.getValue(mediaPath).text
        }

        override fun write(mediaPath: String, text: String): SidecarStat {
            val bytes = text.toByteArray(Charsets.UTF_8)
            files[mediaPath] = Entry(text, mtime = System.currentTimeMillis(), size = bytes.size.toLong())
            return stat(mediaPath)
        }

        override fun delete(mediaPath: String): SidecarStat {
            files.remove(mediaPath)
            return SidecarStat(null, 0, 0)
        }

        private data class Entry(val text: String, val mtime: Long, val size: Long)
    }

    private companion object {
        val RATINGS = arrayOf("general", "sensitive", "questionable", "explicit")
    }

    private data class ItemRow(val rating: String?, val tagCount: Int, val type: String, val sidecarPath: String?)

    private fun itemRow(id: Long): ItemRow =
        database.openHelper.readableDatabase
            .query("SELECT rating, tag_count, type, sidecar_path FROM items WHERE id = ?", arrayOf<Any>(id))
            .use { c ->
                check(c.moveToFirst())
                ItemRow(c.getString(0), c.getInt(1), c.getString(2), c.getString(3))
            }
}
