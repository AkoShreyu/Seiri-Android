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
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.PowerManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import com.akoshreyu.seiri.bridge.db.BridgeDatabase
import com.akoshreyu.seiri.bridge.db.BridgeJobEntity
import com.akoshreyu.seiri.data.FileSidecarStore
import com.akoshreyu.seiri.data.FolderSync
import com.akoshreyu.seiri.data.LibraryIndexer
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.ScannedMedia
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.db.SeiriDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class BridgeJobEngineTest {
    private lateinit var tempRoot: File
    private lateinit var context: Application
    private lateinit var indexDb: SeiriDatabase
    private lateinit var bridgeDb: BridgeDatabase
    private lateinit var preferences: UserPreferences
    private lateinit var repository: MediaRepository
    private lateinit var pcRepository: PairedPcRepository
    private lateinit var planner: BridgeJobPlanner
    private lateinit var writeBack: SidecarWriteBack
    private lateinit var fakeApi: FakeBridgeApi

    private val plainCipher = object : TokenCipher {
        override fun encrypt(plainText: String) = EncryptedSecret(plainText, "iv")
        override fun decrypt(ciphertextBase64: String, ivBase64: String) = ciphertextBase64
    }

    @Before
    fun setUp() = runBlocking {
        tempRoot = Files.createTempDirectory("seiri-engine-test").toFile()
        context = ApplicationProvider.getApplicationContext()
        val prefsFile = File(tempRoot, "prefs.preferences_pb")
        preferences = UserPreferences(
            PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) { prefsFile },
        )
        indexDb = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java).allowMainThreadQueries().build()
        bridgeDb = Room.inMemoryDatabaseBuilder(context, BridgeDatabase::class.java).allowMainThreadQueries().build()
        repository = MediaRepository(context, preferences, indexDb)
        pcRepository = PairedPcRepository(bridgeDb.bridge(), preferences, plainCipher)
        pcRepository.savePaired(
            pairResponse = PairResponse(
                deviceId = "dev-1",
                token = "tok-1",
                bridgeId = "bridge-1",
                bridgeName = "Test-PC",
                protocol = BridgeProtocolRange(1, 1),
                serverProof = "srv",
            ),
            spkiSha256Hex = "a".repeat(64),
            host = "192.168.1.50",
            port = 47821,
        )
        planner = BridgeJobPlanner(
            dao = bridgeDb.bridge(),
            sidecars = FileSidecarStore,
            cacheDirProvider = { File(tempRoot, "cache").apply { mkdirs() } },
            minFreeCacheBytes = 1L,
        )
        writeBack = SidecarWriteBack(bridgeDb.bridge(), RepositorySidecarWriteTarget(repository), FileSidecarStore)
        fakeApi = FakeBridgeApi()
    }

    @After
    fun tearDown() {
        bridgeDb.close()
        indexDb.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun endToEndJobHandlesNeedUploadHaveResult409ResumeAndAck() = runBlocking {
        val album = File(tempRoot, "Pictures/Art").apply { mkdirs() }
        val img1 = createPng(File(album, "one.png"), Color.RED)
        val img2 = createPng(File(album, "two.png"), Color.BLUE)
        val img3 = createPng(File(album, "three.png"), Color.GREEN)

        LibraryIndexer(indexDb, FileSidecarStore).index(
            listOf(scanned(1, img1), scanned(2, img2), scanned(3, img3)),
            FolderSync(emptySet(), emptyList()),
        )

        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img1), media(2, img2), media(3, img3)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Art",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        val key2 = (ProxyEncoder.encodeToBytes(img2) as ProxyEncodeResult.Encoded).itemKey
        val key3 = (ProxyEncoder.encodeToBytes(img3) as ProxyEncodeResult.Encoded).itemKey
        fakeApi.cachedKeys += key2
        fakeApi.rejectedKeys[key3] = "unsupported_type"
        fakeApi.forceOffsetConflictOnce = true

        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )

        val outcome = engine.run(
            localJobId = planned.job.localJobId,
            isStopped = { false },
            stopReason = { WorkInfo.STOP_REASON_NOT_STOPPED },
        ) as EngineOutcome.Finished

        assertEquals(BridgeJobState.COMPLETED_WITH_ERRORS, outcome.job.state)
        val finalItems = bridgeDb.bridge().itemsForJob(planned.job.localJobId)
        assertEquals("Unexpected taggedCount; items=$finalItems", 2, outcome.job.taggedCount)
        assertEquals(1, outcome.job.failedCount)
        assertTrue(fakeApi.ackedUpToSeq >= 2)
        assertTrue(FileSidecarStore.stat(img1.absolutePath).exists)
        assertTrue(FileSidecarStore.stat(img2.absolutePath).exists)
        assertFalse(FileSidecarStore.stat(img3.absolutePath).exists)
        // Local proxy cache cleaned after upload & finish.
        assertFalse(File(tempRoot, "cache/bridge/${planned.job.localJobId}").exists())
    }

    @Test
    fun offlineNetworkErrorPausesAndRetriesWithoutMarkingItemsFailed() = runBlocking {
        val album = File(tempRoot, "Pictures/Net").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.CYAN)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Net",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        fakeApi.failWithNetworkError = true
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.RetryLater)
        val savedJob = bridgeDb.bridge().getJob(planned.job.localJobId)!!
        assertEquals(BridgeJobState.PAUSED, savedJob.state)
        assertEquals("offline", savedJob.waitingFor)
        assertEquals(0, savedJob.failedCount)
    }

    @Test
    fun deviceRevokedMarksPcRevokedAndFailsJob() = runBlocking {
        val album = File(tempRoot, "Pictures/Rev").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.YELLOW)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Rev",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        fakeApi.failWithRevoked = true
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Failed)
        assertTrue(pcRepository.get(pc.bridgeId)!!.revoked)
    }

    @Test
    fun fgsTimeoutIncrementsRestartsAndRetriesCleanly() = runBlocking {
        val album = File(tempRoot, "Pictures/Fgs").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.MAGENTA)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Fgs",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(
            localJobId = planned.job.localJobId,
            isStopped = { true },
            stopReason = { WorkInfo.STOP_REASON_FOREGROUND_SERVICE_TIMEOUT },
        )
        assertTrue(outcome is EngineOutcome.RetryLater)
        assertEquals(1, bridgeDb.bridge().getJob(planned.job.localJobId)!!.workerRestarts)
    }

    @Test
    fun pauseMidJobReturnsPausedAndLeavesRemainingItemsClean() = runBlocking {
        val album = File(tempRoot, "Pictures/Pause").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.RED)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Pause",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        fakeApi.onCreateJob = {
            bridgeDb.bridge().updateJobState(planned.job.localJobId, BridgeJobState.PAUSED, null, "Paused", 2000L)
        }
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertEquals(EngineOutcome.PausedByUser, outcome)
        val saved = bridgeDb.bridge().getJob(planned.job.localJobId)!!
        assertEquals(BridgeJobState.PAUSED, saved.state)
        assertEquals(0, saved.failedCount)
    }

    @Test
    fun cancelMidJobCleansCacheAndReturnsCancelled() = runBlocking {
        val album = File(tempRoot, "Pictures/Cancel").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.BLUE)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Cancel",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        fakeApi.onCreateJob = {
            bridgeDb.bridge().updateJobState(planned.job.localJobId, BridgeJobState.CANCELLED, null, null, 2000L)
        }
        val cacheRoot = File(tempRoot, "cache")
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { cacheRoot },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertEquals(EngineOutcome.CancelledByUser, outcome)
        assertFalse(File(cacheRoot, "bridge/${planned.job.localJobId}").exists())
    }

    @Test
    fun sustainedThermalWarmthPausesJobForRetryWithoutFailingItems() = runBlocking {
        val album = File(tempRoot, "Pictures/Thermal").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.YELLOW)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Thermal",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
            thermalChecker = { PowerManager.THERMAL_STATUS_SEVERE },
            maxInlineThermalWaits = 2,
            thermalWaitStepMs = 5L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.RetryLater)
        val saved = bridgeDb.bridge().getJob(planned.job.localJobId)!!
        assertEquals(BridgeJobState.PAUSED, saved.state)
        assertEquals("thermal", saved.waitingFor)
        assertEquals(0, saved.failedCount)
    }

    @Test
    fun itemHttpErrorFailsThatItemAndContinuesTheJob() = runBlocking {
        val album = File(tempRoot, "Pictures/Partial").apply { mkdirs() }
        val img1 = createPng(File(album, "bad.png"), Color.RED)
        val img2 = createPng(File(album, "good.png"), Color.BLUE)
        LibraryIndexer(indexDb, FileSidecarStore).index(
            listOf(scanned(1, img1), scanned(2, img2)),
            FolderSync(emptySet(), emptyList()),
        )
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img1), media(2, img2)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Partial",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        val badKey = (ProxyEncoder.encodeToBytes(img1) as ProxyEncodeResult.Encoded).itemKey
        fakeApi.proxyErrorsByKey[badKey] = BridgeApiResult.HttpError(409, "hash_mismatch", "Proxy hash did not match")
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Finished)
        val finished = outcome as EngineOutcome.Finished
        assertEquals(BridgeJobState.COMPLETED_WITH_ERRORS, finished.job.state)
        assertEquals(1, finished.job.taggedCount)
        assertEquals(1, finished.job.failedCount)
        assertFalse(pcRepository.get(pc.bridgeId)!!.revoked)
        val items = bridgeDb.bridge().itemsForJob(planned.job.localJobId).sortedBy { it.mediaId }
        assertEquals("hash_mismatch", items[0].error)
        assertEquals(BridgeItemState.FAILED, items[0].state)
        assertTrue(items[0].retryable)
        assertNotNull(items[0].proxyPath)
        assertEquals(BridgeItemState.TAGGED, items[1].state)
        assertNull(items[1].proxyPath)
        assertTrue(FileSidecarStore.stat(img2.absolutePath).exists)
        assertFalse(FileSidecarStore.stat(img1.absolutePath).exists)
    }

    @Test
    fun sameHttpCodeOnCreateJobStillFailsTheWholeJob() = runBlocking {
        val album = File(tempRoot, "Pictures/Create").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.RED)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Create",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        fakeApi.createJobError = BridgeApiResult.HttpError(409, "hash_mismatch", "Not an item call")
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Failed)
        val saved = bridgeDb.bridge().getJob(planned.job.localJobId)!!
        assertEquals(BridgeJobState.FAILED, saved.state)
        assertEquals(BridgeItemState.PREPARED, bridgeDb.bridge().itemsForJob(planned.job.localJobId).single().state)
    }

    @Test
    fun proxyUnauthorizedIsDeviceAuthAndFailsTheJob() = runBlocking {
        val album = File(tempRoot, "Pictures/Auth").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.YELLOW)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Auth",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        val key = (ProxyEncoder.encodeToBytes(img) as ProxyEncodeResult.Encoded).itemKey
        fakeApi.proxyErrorsByKey[key] = BridgeApiResult.HttpError(401, "unauthorized", "Bad token")
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Failed)
        assertEquals(BridgeJobState.FAILED, bridgeDb.bridge().getJob(planned.job.localJobId)!!.state)
        assertFalse(pcRepository.get(pc.bridgeId)!!.revoked)
    }

    @Test
    fun incompleteProxyUploadIsNotSuccessAndDoesNotPollForever() = runBlocking {
        val album = File(tempRoot, "Pictures/Incomplete").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.GREEN)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Incomplete",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        fakeApi.incompleteProxyUploads = true
        fakeApi.statusState = "uploading"
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = fakeApi,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Finished)
        val finished = outcome as EngineOutcome.Finished
        assertEquals(BridgeJobState.COMPLETED_WITH_ERRORS, finished.job.state)
        val item = bridgeDb.bridge().itemsForJob(planned.job.localJobId).single()
        assertEquals(BridgeItemState.FAILED, item.state)
        assertEquals("upload_incomplete", item.error)
        assertTrue(item.retryable)
        assertNotNull(item.proxyPath)
        assertTrue(fakeApi.statusCalls < 3)
        assertFalse(FileSidecarStore.stat(img.absolutePath).exists)
    }

    @Test
    fun serverCancelBecomesCancelledJobAndSkipsItemsWithNoResult() = runBlocking {
        val album = File(tempRoot, "Pictures/Cancel").apply { mkdirs() }
        val img1 = createPng(File(album, "one.png"), Color.RED)
        val img2 = createPng(File(album, "two.png"), Color.BLUE)
        LibraryIndexer(indexDb, FileSidecarStore).index(
            listOf(scanned(1, img1), scanned(2, img2)),
            FolderSync(emptySet(), emptyList()),
        )
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img1), media(2, img2)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Cancel",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned

        val key1 = (ProxyEncoder.encodeToBytes(img1) as ProxyEncodeResult.Encoded).itemKey
        fakeApi.recordTaggedResult = false
        fakeApi.statusState = "cancelled"
        fakeApi.scriptedResults = listOf(
            BridgeTagResult(
                seq = 1,
                itemKey = key1,
                status = "skipped",
                error = "cancelled",
                message = "stopped",
                retryable = false,
            ),
        )
        val engine = engine()
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertEquals(EngineOutcome.CancelledByUser, outcome)
        val saved = bridgeDb.bridge().getJob(planned.job.localJobId)!!
        assertEquals(BridgeJobState.CANCELLED, saved.state)
        assertEquals(2, saved.skippedCount)
        assertEquals(0, saved.taggedCount)
        val items = bridgeDb.bridge().itemsForJob(planned.job.localJobId)
        assertEquals(2, items.size)
        assertTrue(items.all { it.state == BridgeItemState.SKIPPED && it.error == "cancelled" })
        assertTrue(items.any { it.errorMessage == "stopped" })
        assertTrue(items.any { it.errorMessage == "Cancelled on PC" })
    }

    @Test
    fun serverCancelOfOneChunkSkipsOpenItemsInLaterChunks() = runBlocking {
        val album = File(tempRoot, "Pictures/CancelChunks").apply { mkdirs() }
        val img1 = createPng(File(album, "one.png"), Color.RED)
        val img2 = createPng(File(album, "two.png"), Color.BLUE)
        LibraryIndexer(indexDb, FileSidecarStore).index(
            listOf(scanned(1, img1), scanned(2, img2)),
            FolderSync(emptySet(), emptyList()),
        )
        val pc = pcRepository.defaultOrFirst()!!
        val planned = plannerWithChunkSize(1).planJob(
            items = listOf(media(1, img1), media(2, img2)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "CancelChunks",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned
        assertEquals(2, bridgeDb.bridge().chunksForJob(planned.job.localJobId).size)

        val key1 = (ProxyEncoder.encodeToBytes(img1) as ProxyEncodeResult.Encoded).itemKey
        fakeApi.recordTaggedResult = false
        fakeApi.statusState = "cancelled"
        fakeApi.scriptedResults = listOf(
            BridgeTagResult(
                seq = 1,
                itemKey = key1,
                status = "skipped",
                error = "cancelled",
                message = "stopped",
                retryable = false,
            ),
        )
        val outcome = engine().run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertEquals(EngineOutcome.CancelledByUser, outcome)
        val saved = bridgeDb.bridge().getJob(planned.job.localJobId)!!
        assertEquals(BridgeJobState.CANCELLED, saved.state)
        assertEquals(2, saved.skippedCount)
        assertEquals(0, saved.taggedCount)
        val items = bridgeDb.bridge().itemsForJob(planned.job.localJobId)
        assertEquals(2, items.size)
        assertTrue(items.all { it.state == BridgeItemState.SKIPPED && it.error == "cancelled" && !it.retryable })
        assertEquals("stopped", items.single { it.chunkIndex == 0 }.errorMessage)
        assertEquals("Cancelled on PC", items.single { it.chunkIndex == 1 }.errorMessage)
        val chunks = bridgeDb.bridge().chunksForJob(planned.job.localJobId)
        assertTrue(chunks.all { it.state == BridgeJobState.CANCELLED })
        assertNotNull(chunks.single { it.chunkIndex == 0 }.serverJobId)
        assertNull(chunks.single { it.chunkIndex == 1 }.serverJobId)
    }

    @Test
    fun failedJobMessageModelMissingEndsWithRetryableFailures() = runBlocking {
        val planned = planTwo("ModelMsg")
        val key1 = (ProxyEncoder.encodeToBytes(File(planned.second, "one.png")) as ProxyEncodeResult.Encoded).itemKey
        fakeApi.recordTaggedResult = false
        fakeApi.statusState = "failed"
        fakeApi.statusMessage = "model_missing"
        fakeApi.scriptedResults = listOf(
            BridgeTagResult(1, key1, "failed", error = "model_missing", message = "No model", retryable = true),
        )
        val outcome = engine().run(planned.first.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Finished)
        val finished = outcome as EngineOutcome.Finished
        assertTrue(finished.hadRetryableErrors)
        assertEquals(BridgeJobState.COMPLETED_WITH_ERRORS, finished.job.state)
        assertEquals("No tagging model enabled/installed on PC Seiri.", finished.job.errorMessage)
        assertNull(finished.job.waitingFor)
        val saved = bridgeDb.bridge().getJob(planned.first.localJobId)!!
        assertEquals(BridgeJobState.COMPLETED_WITH_ERRORS, saved.state)
        assertEquals("No tagging model enabled/installed on PC Seiri.", saved.errorMessage)
        val items = bridgeDb.bridge().itemsForJob(planned.first.localJobId)
        assertEquals(2, items.size)
        assertTrue(items.all { it.state == BridgeItemState.FAILED && it.retryable && it.error == "model_missing" })
        val chunk = bridgeDb.bridge().chunksForJob(planned.first.localJobId).single()
        assertEquals(BridgeJobState.FAILED, chunk.state)
        assertNotNull(chunk.serverJobId)

        val polls = fakeApi.statusCalls
        val again = engine().run(planned.first.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(again is EngineOutcome.Finished)
        assertEquals(polls, fakeApi.statusCalls)
        assertEquals(
            "No tagging model enabled/installed on PC Seiri.",
            bridgeDb.bridge().getJob(planned.first.localJobId)!!.errorMessage,
        )

        val retry = planner.planRetryFailed(
            sourceJobId = planned.first.localJobId,
            repository = repository,
            pc = pcRepository.defaultOrFirst()!!,
            wifiOnly = true,
            chargingOnly = false,
        )
        assertTrue(retry is PlanJobResult.Planned)
        assertEquals(2, (retry as PlanJobResult.Planned).job.totalItems)
    }

    @Test
    fun modelMissingOnFirstChunkFailsLaterChunksForRetry() = runBlocking {
        val album = File(tempRoot, "Pictures/ModelChunks").apply { mkdirs() }
        val img1 = createPng(File(album, "one.png"), Color.RED)
        val img2 = createPng(File(album, "two.png"), Color.BLUE)
        LibraryIndexer(indexDb, FileSidecarStore).index(
            listOf(scanned(1, img1), scanned(2, img2)),
            FolderSync(emptySet(), emptyList()),
        )
        val pc = pcRepository.defaultOrFirst()!!
        val planned = plannerWithChunkSize(1).planJob(
            items = listOf(media(1, img1), media(2, img2)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "ModelChunks",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned
        val key1 = (ProxyEncoder.encodeToBytes(img1) as ProxyEncodeResult.Encoded).itemKey
        fakeApi.recordTaggedResult = false
        fakeApi.statusState = "failed"
        fakeApi.statusMessage = "model_missing: no enabled model"
        fakeApi.scriptedResults = listOf(
            BridgeTagResult(1, key1, "failed", error = "model_missing", message = "No model", retryable = true),
        )
        val outcome = engine().run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Finished)
        val items = bridgeDb.bridge().itemsForJob(planned.job.localJobId)
        assertEquals(2, items.size)
        assertTrue(items.all { it.state == BridgeItemState.FAILED && it.retryable && it.error == "model_missing" })
        val chunks = bridgeDb.bridge().chunksForJob(planned.job.localJobId)
        assertEquals(BridgeJobState.FAILED, chunks.single { it.chunkIndex == 0 }.state)
        assertNotNull(chunks.single { it.chunkIndex == 0 }.serverJobId)
        assertEquals(BridgeJobState.FAILED, chunks.single { it.chunkIndex == 1 }.state)
        assertNull(chunks.single { it.chunkIndex == 1 }.serverJobId)
        val polls = fakeApi.statusCalls
        engine().run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertEquals(polls, fakeApi.statusCalls)
        val retry = planner.planRetryFailed(
            sourceJobId = planned.job.localJobId,
            repository = repository,
            pc = pc,
            wifiOnly = true,
            chargingOnly = false,
        )
        assertTrue(retry is PlanJobResult.Planned)
        assertEquals(2, (retry as PlanJobResult.Planned).job.totalItems)
    }

    @Test
    fun allModelMissingResultsEndJobEvenWithoutJobMessage() = runBlocking {
        val album = File(tempRoot, "Pictures/ModelAll").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.MAGENTA)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "ModelAll",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned
        val key = (ProxyEncoder.encodeToBytes(img) as ProxyEncodeResult.Encoded).itemKey
        fakeApi.recordTaggedResult = false
        fakeApi.statusState = "failed"
        fakeApi.statusMessage = "Tagger stopped"
        fakeApi.scriptedResults = listOf(
            BridgeTagResult(1, key, "failed", error = "model_missing", message = "No model", retryable = true),
        )
        val outcome = engine().run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Finished)
        val saved = bridgeDb.bridge().getJob(planned.job.localJobId)!!
        assertEquals(BridgeJobState.COMPLETED_WITH_ERRORS, saved.state)
        assertEquals("No tagging model enabled/installed on PC Seiri.", saved.errorMessage)
        assertNull(saved.waitingFor)
        val item = bridgeDb.bridge().itemsForJob(planned.job.localJobId).single()
        assertEquals(BridgeItemState.FAILED, item.state)
        assertEquals("model_missing", item.error)
        assertTrue(item.retryable)
        val polls = fakeApi.statusCalls
        engine().run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertEquals(polls, fakeApi.statusCalls)
    }

    @Test
    fun failedJobWithoutModelMissingStillFails() = runBlocking {
        val album = File(tempRoot, "Pictures/HardFail").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.DKGRAY)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "HardFail",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned
        fakeApi.recordTaggedResult = false
        fakeApi.statusState = "failed"
        fakeApi.statusMessage = "worker_crashed"
        val outcome = engine().run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Failed)
        assertEquals(BridgeJobState.FAILED, bridgeDb.bridge().getJob(planned.job.localJobId)!!.state)
    }

    @Test
    fun pinMismatchRestoresLastPinnedHost() = runBlocking {
        val album = File(tempRoot, "Pictures/Pin").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.WHITE)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Pin",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned
        pcRepository.updateEndpoint(pc.bridgeId, "10.9.9.9", 47999)
        fakeApi.pinMismatch = true
        val outcome = engine().run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Failed)
        val savedPc = pcRepository.get(pc.bridgeId)!!
        assertEquals("192.168.1.50", savedPc.lastHost)
        assertEquals(47821, savedPc.lastPort)
        assertEquals("192.168.1.50", bridgeDb.bridge().getPc(pc.bridgeId)!!.pinnedHost)
        assertTrue(pcRepository.isRejectedDiscovery(pc.bridgeId, "10.9.9.9", 47999))
        assertEquals(BridgeJobState.PAUSED, bridgeDb.bridge().getJob(planned.job.localJobId)!!.state)
        assertEquals("pin_mismatch", bridgeDb.bridge().getJob(planned.job.localJobId)!!.waitingFor)
    }

    private fun plannerWithChunkSize(maxItemsPerChunk: Int) = BridgeJobPlanner(
        dao = bridgeDb.bridge(),
        sidecars = FileSidecarStore,
        cacheDirProvider = { File(tempRoot, "cache").apply { mkdirs() } },
        minFreeCacheBytes = 1L,
        maxItemsPerChunk = maxItemsPerChunk,
    )

    private fun engine() = BridgeJobEngine(
        context = context,
        dao = bridgeDb.bridge(),
        pcRepository = pcRepository,
        api = fakeApi,
        writeBack = writeBack,
        cacheRootProvider = { File(tempRoot, "cache") },
        pollIntervalMs = 10L,
    )

    private suspend fun planTwo(albumName: String): Pair<BridgeJobEntity, File> {
        val album = File(tempRoot, "Pictures/$albumName").apply { mkdirs() }
        val img1 = createPng(File(album, "one.png"), Color.RED)
        val img2 = createPng(File(album, "two.png"), Color.BLUE)
        LibraryIndexer(indexDb, FileSidecarStore).index(
            listOf(scanned(1, img1), scanned(2, img2)),
            FolderSync(emptySet(), emptyList()),
        )
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img1), media(2, img2)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = albumName,
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
        ) as PlanJobResult.Planned
        return planned.job to album
    }

    private fun createPng(file: File, color: Int): File {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(color)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    private fun scanned(id: Long, file: File) = ScannedMedia(
        id = id, path = file.absolutePath, displayName = file.name, mimeType = "image/png",
        sizeBytes = file.length(), width = 64, height = 64,
        dateTakenMillis = id * 1000L, dateModifiedMillis = file.lastModified(),
        durationMillis = 0L, isFavorite = false, isTrashed = false,
    )

    private fun media(id: Long, file: File) = MediaItem(
        id = id, path = file.absolutePath, displayName = file.name, mimeType = "image/png",
        dateTakenMillis = id * 1000L, dateModifiedMillis = file.lastModified(),
        durationMillis = 0L, isFavorite = false, isTrashed = false,
        contentUri = "content://media/external/file/$id", sizeBytes = file.length(),
    )

    private class FakeBridgeApi : BridgeApi {
        val cachedKeys = HashSet<String>()
        val rejectedKeys = HashMap<String, String>()
        var forceOffsetConflictOnce = false
        var failWithNetworkError = false
        var failWithRevoked = false
        var ackedUpToSeq = 0
        var onCreateJob: (suspend () -> Unit)? = null
        var createJobError: BridgeApiResult<CreateJobResponse>? = null
        val proxyErrorsByKey = HashMap<String, BridgeApiResult.HttpError>()
        var incompleteProxyUploads = false
        var statusState = "completed"
        var statusMessage: String? = null
        var statusCalls = 0
        var recordTaggedResult = true
        var scriptedResults: List<BridgeTagResult>? = null
        var pinMismatch = false

        private val uploadedKeys = HashSet<String>()
        private val jobResults = ArrayList<BridgeTagResult>()
        private var seqCounter = 0

        override suspend fun fetchInfo(host: String, port: Int, spkiPinHex: String?, deviceId: String?, token: String?) =
            BridgeApiResult.Success(BridgeInfoResponse("bridge-1", "Test-PC", BridgeProtocolRange(1, 1), false))

        override suspend fun probeAndPair(
            host: String,
            port: Int,
            deviceName: String,
            appVersion: String,
            sixDigitCode: String,
            expectedSpkiPrefixHex: String?,
        ) = error("unused")

        override suspend fun unpair(endpoint: BridgeEndpoint) = BridgeApiResult.Success(Unit)

        override suspend fun createJob(endpoint: BridgeEndpoint, request: CreateJobRequest): BridgeApiResult<CreateJobResponse> {
            if (pinMismatch) return BridgeApiResult.PinMismatch("aaaaaaaa", "bbbbbbbb")
            if (failWithNetworkError) return BridgeApiResult.NetworkError("Offline")
            if (failWithRevoked) return BridgeApiResult.HttpError(401, "device_revoked", "Revoked")
            createJobError?.let { return it }
            onCreateJob?.invoke()

            val statuses = request.items.map { item ->
                when {
                    item.itemKey in rejectedKeys -> CreatedItemStatus(item.itemKey, "rejected", rejectedKeys[item.itemKey])
                    item.itemKey in cachedKeys -> {
                        seqCounter++
                        jobResults += BridgeTagResult(seqCounter, item.itemKey, "tagged", """{"rating":{"general":0.9},"general":{"cached_tag":0.8}}""", 1, "general", "m1")
                        CreatedItemStatus(item.itemKey, "haveResult")
                    }
                    else -> CreatedItemStatus(item.itemKey, "needUpload")
                }
            }
            return BridgeApiResult.Success(CreateJobResponse("srv-job-1", "uploading", 1_048_576, statuses))
        }

        override suspend fun getJobStatus(endpoint: BridgeEndpoint, serverJobId: String): BridgeApiResult<JobStatusResponse> {
            statusCalls++
            if (statusCalls > 30) return BridgeApiResult.HttpError(500, "test_guard", "polled too many times")
            if (failWithNetworkError) return BridgeApiResult.NetworkError("Offline")
            val source = scriptedResults ?: jobResults
            return BridgeApiResult.Success(
                JobStatusResponse(
                    jobId = serverJobId,
                    state = statusState,
                    counts = BridgeJobCounts(source.size, uploadedKeys.size, source.size, 0, 0),
                    lastSeq = maxOf(seqCounter, source.maxOfOrNull { it.seq } ?: 0),
                    modelSig = "wd-eva02@1234",
                    message = statusMessage,
                ),
            )
        }

        override suspend fun headProxyOffset(endpoint: BridgeEndpoint, serverJobId: String, itemKey: String) =
            if (failWithNetworkError) BridgeApiResult.NetworkError("Offline") else BridgeApiResult.Success(0L)

        override suspend fun putProxy(
            endpoint: BridgeEndpoint,
            serverJobId: String,
            itemKey: String,
            offset: Long,
            proxyFile: File,
        ): BridgeApiResult<PutProxyResult> {
            if (failWithNetworkError) return BridgeApiResult.NetworkError("Offline")
            proxyErrorsByKey[itemKey]?.let { return it }
            if (incompleteProxyUploads) {
                return BridgeApiResult.Success(PutProxyResult.Ok(PutChunkResponse(offset, complete = false)))
            }
            if (forceOffsetConflictOnce) {
                forceOffsetConflictOnce = false
                return BridgeApiResult.Success(PutProxyResult.OffsetMismatch(0L))
            }
            uploadedKeys += itemKey
            if (recordTaggedResult) {
                seqCounter++
                jobResults += BridgeTagResult(seqCounter, itemKey, "tagged", """{"rating":{"general":0.9},"general":{"1girl":0.9,"solo":0.8}}""", 2, "general", "wd-eva02@1234")
            }
            return BridgeApiResult.Success(PutProxyResult.Ok(PutChunkResponse(proxyFile.length(), complete = true)))
        }

        override suspend fun getResults(endpoint: BridgeEndpoint, serverJobId: String, afterSeq: Int, limit: Int): BridgeApiResult<ResultsResponse> {
            if (failWithNetworkError) return BridgeApiResult.NetworkError("Offline")
            val source = scriptedResults ?: jobResults
            val filtered = source.filter { it.seq > afterSeq }.take(limit)
            val lastSeq = maxOf(seqCounter, source.maxOfOrNull { it.seq } ?: 0)
            return BridgeApiResult.Success(ResultsResponse(lastSeq = lastSeq, done = true, results = filtered))
        }

        override suspend fun ackResults(endpoint: BridgeEndpoint, serverJobId: String, upToSeq: Int): BridgeApiResult<Unit> {
            ackedUpToSeq = maxOf(ackedUpToSeq, upToSeq)
            return BridgeApiResult.Success(Unit)
        }

        override suspend fun headOriginalOffset(endpoint: BridgeEndpoint, serverJobId: String, itemKey: String) =
            BridgeApiResult.Success(0L)

        override suspend fun putOriginalChunk(
            endpoint: BridgeEndpoint,
            serverJobId: String,
            itemKey: String,
            offset: Long,
            chunkBytes: Int,
            originalFile: File,
            originalSha256Hex: String,
        ): BridgeApiResult<PutProxyResult> =
            BridgeApiResult.Success(PutProxyResult.Ok(PutChunkResponse(originalFile.length(), complete = true)))

        override suspend fun cancelJob(endpoint: BridgeEndpoint, serverJobId: String) = BridgeApiResult.Success(Unit)

        override suspend fun deleteJob(endpoint: BridgeEndpoint, serverJobId: String) = BridgeApiResult.Success(Unit)
    }
}
