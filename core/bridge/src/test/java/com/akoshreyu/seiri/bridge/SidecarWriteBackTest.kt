/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.bridge.db.BridgeDatabase
import com.akoshreyu.seiri.bridge.db.BridgeJobChunkEntity
import com.akoshreyu.seiri.bridge.db.BridgeJobEntity
import com.akoshreyu.seiri.bridge.db.BridgeJobItemEntity
import com.akoshreyu.seiri.data.FileSidecarStore
import com.akoshreyu.seiri.data.FolderSync
import com.akoshreyu.seiri.data.LibraryIndexer
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.ScannedMedia
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.tags.SidecarParser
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
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SidecarWriteBackTest {
    private lateinit var tempRoot: File
    private lateinit var indexDb: SeiriDatabase
    private lateinit var bridgeDb: BridgeDatabase
    private lateinit var repository: MediaRepository
    private lateinit var writeBack: SidecarWriteBack

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("seiri-wb-test").toFile()
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prefs = UserPreferences(context)
        indexDb = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        bridgeDb = Room.inMemoryDatabaseBuilder(context, BridgeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MediaRepository(context, prefs, indexDb)
        writeBack = SidecarWriteBack(
            dao = bridgeDb.bridge(),
            target = RepositorySidecarWriteTarget(repository),
            sidecars = FileSidecarStore,
        )
    }

    @After
    fun tearDown() {
        bridgeDb.close()
        indexDb.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun mergeAndReplacePreserveManualTagsCaptionsAndTranscriptsAndConflictSkips() = runBlocking {
        val folder = File(tempRoot, "Album").apply { mkdirs() }
        val fNew = File(folder, "new.jpg").apply { writeBytes(byteArrayOf(1)) }
        val fMerge = File(folder, "merge.jpg").apply { writeBytes(byteArrayOf(2)) }
        val fReplace = File(folder, "replace.jpg").apply { writeBytes(byteArrayOf(3)) }
        val fConflict = File(folder, "conflict.jpg").apply { writeBytes(byteArrayOf(4)) }
        val fEmpty = File(folder, "empty.jpg").apply { writeBytes(byteArrayOf(5)) }

        FileSidecarStore.write(
            fMerge.absolutePath,
            """
            {
              "rating": { "general": 0.9 },
              "general": { "old model": 0.5 },
              "manual_tags": {
                "rating": "sensitive",
                "character": ["frieren"],
                "general": ["custom note"]
              },
              "captions": {
                "florence": { "text": "Keep me", "updated_at": "2026-12-31T00:00:00Z" }
              },
              "transcripts": {
                "whisper": { "text": "Keep transcript", "lang": "en", "updated_at": "2026-12-31T00:00:00Z" }
              }
            }
            """.trimIndent() + "\n",
        )
        FileSidecarStore.write(
            fReplace.absolutePath,
            """
            {
              "rating": { "explicit": 0.99 },
              "general": { "old tag": 0.7 },
              "manual_tags": { "general": ["hand kept"] },
              "captions": { "c1": { "text": "Keep caption", "updated_at": "2026-12-31T00:00:00Z" } }
            }
            """.trimIndent() + "\n",
        )

        val scanned = listOf(
            scanned(1, fNew),
            scanned(2, fMerge),
            scanned(3, fReplace),
            scanned(4, fConflict),
            scanned(5, fEmpty),
        )
        LibraryIndexer(indexDb, FileSidecarStore).index(scanned, FolderSync(emptySet(), emptyList()))

        val jobId = "job-1"
        val mergeStat = FileSidecarStore.stat(fMerge.absolutePath)
        val replaceStat = FileSidecarStore.stat(fReplace.absolutePath)
        bridgeDb.bridge().insertFullJob(
            job = BridgeJobEntity(
                localJobId = jobId, pcId = "pc1", pcName = "PC", albumPath = folder.absolutePath, albumName = "Album",
                policy = BridgePolicy.MERGE, wifiOnly = true, chargingOnly = false,
                state = BridgeJobState.RUNNING, totalItems = 5, skippedVideos = 0, alreadyTaggedCount = 2,
                createdAt = 1L, updatedAt = 1L,
            ),
            chunks = listOf(BridgeJobChunkEntity("$jobId:0", jobId, 0, "c1", "s1", BridgeJobState.RUNNING)),
            items = listOf(
                itemEntity(jobId, 1, fNew, "key-new", existed = false, mtime = 0L, size = 0L),
                itemEntity(jobId, 2, fMerge, "key-merge", existed = true, mtime = mergeStat.mtimeMillis, size = mergeStat.sizeBytes),
                itemEntity(jobId, 3, fReplace, "key-replace", existed = true, mtime = replaceStat.mtimeMillis, size = replaceStat.sizeBytes),
                itemEntity(jobId, 4, fConflict, "key-conflict", existed = false, mtime = 0L, size = 0L),
                itemEntity(jobId, 5, fEmpty, "key-empty", existed = false, mtime = 0L, size = 0L),
            ),
        )

        // Simulate external tag edit on fConflict mid-job.
        FileSidecarStore.write(fConflict.absolutePath, """{"rating":{"general":0.9},"general":{"hand_edited":1.0}}""")

        val outcomeMerge = writeBack.applyResults(
            localJobId = jobId,
            chunkIndex = 0,
            policy = BridgePolicy.MERGE,
            results = listOf(
                BridgeTagResult(1, "key-new", "tagged", """{"rating":{"general":0.9},"general":{"1girl":0.95,"solo":0.8}}""", 2, "general", "pixai-v1@abc:g0.35"),
                BridgeTagResult(2, "key-merge", "tagged", """{"rating":{"explicit":0.95},"franchise":{"sousou no frieren":0.8},"general":{"1girl":0.9}}""", 2, "explicit", "pixai-v1@abc"),
                BridgeTagResult(3, "key-conflict", "tagged", """{"rating":{"general":0.9},"general":{"1girl":0.9}}""", 1, "general", "pixai-v1@abc"),
                BridgeTagResult(4, "key-empty", "tagged", "", 0, null, "pixai-v1@abc"),
            ),
        )
        assertEquals(3, outcomeMerge.written)
        assertEquals(1, outcomeMerge.skippedConflicts)
        assertTrue(outcomeMerge.hadConflict)

        val mergedDoc = SidecarParser.parse(FileSidecarStore.read(fMerge.absolutePath)).document
        assertTrue(mergedDoc.rating.isEmpty())
        assertEquals("sensitive", mergedDoc.effectiveRating)
        assertEquals(mapOf("sousou no frieren" to 0.8), mergedDoc.franchise)
        assertEquals(mapOf("1girl" to 0.9), mergedDoc.general)
        assertEquals(listOf("frieren"), mergedDoc.manualTags.character)
        assertEquals(listOf("custom note"), mergedDoc.manualTags.general)
        assertEquals("Keep me", mergedDoc.captions["florence"]?.text)
        assertEquals("Keep transcript", mergedDoc.transcripts["whisper"]?.text)
        assertEquals(listOf("pixai-v1"), mergedDoc.modelsUsed)
        assertTrue(!mergedDoc.lastTaggedAt.isNullOrBlank())

        val newDoc = SidecarParser.parse(FileSidecarStore.read(fNew.absolutePath)).document
        assertEquals("general", newDoc.effectiveRating)
        assertEquals(2, newDoc.effectiveTagCount)
        assertEquals(listOf("pixai-v1"), newDoc.modelsUsed)

        // Empty result deletes/leaves no file on disk instead of writing {}.
        assertFalse(FileSidecarStore.stat(fEmpty.absolutePath).exists)
        // Conflict was NOT overwritten.
        assertTrue(FileSidecarStore.read(fConflict.absolutePath).contains("hand_edited"))

        // Replace policy still preserves manual_tags and captions per user decision #2.
        val outcomeReplace = writeBack.applyResults(
            localJobId = jobId,
            chunkIndex = 0,
            policy = BridgePolicy.REPLACE,
            results = listOf(
                BridgeTagResult(5, "key-replace", "tagged", """{"rating":{"general":0.9},"general":{"replaced tag":0.85}}""", 1, "general", "m1"),
            ),
        )
        assertEquals(1, outcomeReplace.written)
        val replacedDoc = SidecarParser.parse(FileSidecarStore.read(fReplace.absolutePath)).document
        assertEquals(mapOf("replaced tag" to 0.85), replacedDoc.general)
        assertEquals(listOf("hand kept"), replacedDoc.manualTags.general)
        assertEquals("Keep caption", replacedDoc.captions["c1"]?.text)

        val badges = repository.tagBadges.value
        assertEquals(2, badges[1L]?.tagCount)
        assertEquals(false, badges[5L]?.hasSidecar)
        assertEquals(0, badges[5L]?.tagCount)
    }

    @Test
    fun deletedPhotoDoesNotGetAnOrphanSidecar() = runBlocking {
        val folder = File(tempRoot, "Gone").apply { mkdirs() }
        val photo = File(folder, "gone.jpg").apply { writeBytes(byteArrayOf(9)) }
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, photo)), FolderSync(emptySet(), emptyList()))
        val seeded = repository.freshItem(1)
        assertEquals(photo.absolutePath, seeded?.path)
        indexDb.library().deleteItems(listOf(1L))

        val jobId = "job-gone"
        bridgeDb.bridge().insertFullJob(
            job = BridgeJobEntity(
                localJobId = jobId, pcId = "pc1", pcName = "PC", albumPath = folder.absolutePath, albumName = "Gone",
                policy = BridgePolicy.REPLACE, wifiOnly = true, chargingOnly = false,
                state = BridgeJobState.RUNNING, totalItems = 1, skippedVideos = 0, alreadyTaggedCount = 0,
                createdAt = 1L, updatedAt = 1L,
            ),
            chunks = listOf(BridgeJobChunkEntity("$jobId:0", jobId, 0, "c1", "s1", BridgeJobState.RUNNING)),
            items = listOf(itemEntity(jobId, 1, photo, "key-gone", existed = false, mtime = 0L, size = 0L)),
        )
        val outcome = writeBack.applyResults(
            localJobId = jobId,
            chunkIndex = 0,
            policy = BridgePolicy.REPLACE,
            results = listOf(BridgeTagResult(1, "key-gone", "tagged", """{"rating":{"general":0.9},"general":{"solo":0.8}}""", 1, "general", "m1")),
        )
        assertEquals(0, outcome.written)
        assertFalse(FileSidecarStore.stat(photo.absolutePath).exists)
        assertFalse(File(folder, "gone.seiri.json").exists())
        val stored = bridgeDb.bridge().itemsByKey(jobId, 0, "key-gone").single()
        assertEquals(BridgeItemState.SKIPPED, stored.state)
        assertEquals("media_missing", stored.error)
        assertNull(repository.freshItem(1))
        assertNull(repository.cachedItem(1))
    }

    private fun scanned(id: Long, file: File) = ScannedMedia(
        id = id,
        path = file.absolutePath,
        displayName = file.name,
        mimeType = "image/jpeg",
        sizeBytes = file.length(),
        width = 100,
        height = 100,
        dateTakenMillis = 1_000L,
        dateModifiedMillis = file.lastModified(),
        durationMillis = 0L,
        isFavorite = false,
        isTrashed = false,
    )

    private fun itemEntity(
        jobId: String,
        mediaId: Long,
        file: File,
        key: String,
        existed: Boolean,
        mtime: Long,
        size: Long,
    ) = BridgeJobItemEntity(
        localJobId = jobId,
        chunkIndex = 0,
        mediaId = mediaId,
        mediaPath = file.absolutePath,
        mimeType = "image/jpeg",
        displayName = file.name,
        origBytes = file.length(),
        origModifiedMillis = file.lastModified(),
        width = 448,
        height = 448,
        itemKey = key,
        proxyPath = null,
        proxyBytes = 100L,
        state = BridgeItemState.TAGGING,
        sidecarExisted = existed,
        sidecarMtime = mtime,
        sidecarSize = size,
    )
}
