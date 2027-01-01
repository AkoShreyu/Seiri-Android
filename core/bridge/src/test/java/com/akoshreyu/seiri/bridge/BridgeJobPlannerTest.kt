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
import com.akoshreyu.seiri.data.FileSidecarStore
import com.akoshreyu.seiri.data.MediaItem
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class BridgeJobPlannerTest {
    private lateinit var tempRoot: File
    private lateinit var database: BridgeDatabase
    private lateinit var planner: BridgeJobPlanner

    private val testPc = PairedPc(
        bridgeId = "bridge-1",
        name = "Test-PC",
        spkiSha256 = "abcd",
        lastHost = "192.168.1.10",
        lastPort = 47821,
        deviceId = "dev-1",
        isDefault = true,
        lastSeenAt = 1_000L,
    )

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("seiri-planner-test").toFile()
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, BridgeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        planner = BridgeJobPlanner(
            dao = database.bridge(),
            sidecars = FileSidecarStore,
            cacheDirProvider = { File(tempRoot, "cache").apply { mkdirs() } },
            minFreeCacheBytes = 1L,
            maxItemsPerChunk = 3,
        )
    }

    @After
    fun tearDown() {
        database.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun dropsVideosResolvesStemCollisionsSnapshotsAndChunks() = runBlocking {
        val albumDir = File(tempRoot, "Pictures/Reddit").apply { mkdirs() }
        val otherDir = File(tempRoot, "Pictures/Other").apply { mkdirs() }

        val aJpg = File(albumDir, "same.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val aPng = File(albumDir, "same.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val bJpg = File(albumDir, "tagged.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val bTxt = File(albumDir, "tagged.seiri.json").apply { writeText("""{"rating":{"general":0.9},"general":{"solo":0.8}}""") }
        val cJpg = File(albumDir, "c.jpg").apply { writeBytes(byteArrayOf(7, 8)) }
        val dJpg = File(albumDir, "d.jpg").apply { writeBytes(byteArrayOf(9, 10)) }
        val otherSame = File(otherDir, "same.jpg").apply { writeBytes(byteArrayOf(11, 12)) }
        val video = File(albumDir, "clip.mp4").apply { writeBytes(byteArrayOf(13, 14)) }

        val items = listOf(
            media(1, aJpg, taken = 100L),
            media(2, aPng, taken = 200L), // newer -> wins same.seiri.json collision
            media(3, bJpg, taken = 300L),
            media(4, cJpg, taken = 400L),
            media(5, dJpg, taken = 500L),
            media(6, otherSame, taken = 600L), // different folder -> no collision
            media(7, video, taken = 700L, isVideo = true),
        )

        val result = planner.planJob(
            items = items,
            pc = testPc,
            albumPath = albumDir.absolutePath,
            albumName = "Reddit",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        assertEquals(1, result.job.skippedVideos)
        assertEquals(1, result.job.alreadyTaggedCount)
        assertEquals(1, result.job.skippedCount)
        assertEquals(6, result.job.totalItems)

        val chunks = database.bridge().chunksForJob(result.job.localJobId)
        assertEquals(2, chunks.size) // 5 active items / maxItemsPerChunk 3 -> chunks of 3 and 2

        val plannedItems = database.bridge().itemsForJob(result.job.localJobId)
        val winner = plannedItems.first { it.mediaId == 2L }
        assertEquals(BridgeItemState.DECLARED, winner.state)
        val loser = plannedItems.first { it.mediaId == 1L }
        assertEquals(BridgeItemState.SKIPPED, loser.state)
        assertEquals("stem_collision", loser.error)

        val taggedSnapshot = plannedItems.first { it.mediaId == 3L }
        assertTrue(taggedSnapshot.sidecarExisted)
        assertEquals(bTxt.length(), taggedSnapshot.sidecarSize)
    }

    @Test
    fun rejectsWhenCacheFreeSpaceTooLow() = runBlocking {
        val strictPlanner = BridgeJobPlanner(
            dao = database.bridge(),
            sidecars = FileSidecarStore,
            cacheDirProvider = { File(tempRoot, "cache").apply { mkdirs() } },
            minFreeCacheBytes = Long.MAX_VALUE,
        )
        val img = File(tempRoot, "a.jpg").apply { writeBytes(byteArrayOf(1)) }
        val res = strictPlanner.planJob(
            items = listOf(media(1, img, 100L)),
            pc = testPc,
            albumPath = tempRoot.absolutePath,
            albumName = "Temp",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        )
        assertTrue(res is PlanJobResult.Rejected)
    }

    private fun media(id: Long, file: File, taken: Long, isVideo: Boolean = false) = MediaItem(
        id = id,
        path = file.absolutePath,
        displayName = file.name,
        mimeType = if (isVideo) "video/mp4" else "image/jpeg",
        dateTakenMillis = taken,
        dateModifiedMillis = taken,
        durationMillis = if (isVideo) 5000L else 0L,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/$id",
        sizeBytes = file.length(),
    )
}
