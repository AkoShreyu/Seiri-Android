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
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import com.akoshreyu.seiri.bridge.db.BridgeDatabase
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
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class BridgeBackupTest {
    private lateinit var tempRoot: File
    private lateinit var context: Application
    private lateinit var indexDb: SeiriDatabase
    private lateinit var bridgeDb: BridgeDatabase
    private lateinit var preferences: UserPreferences
    private lateinit var repository: MediaRepository
    private lateinit var pcRepository: PairedPcRepository
    private lateinit var planner: BridgeJobPlanner
    private lateinit var writeBack: SidecarWriteBack
    private lateinit var api: BackupFakeApi

    private val plainCipher = object : TokenCipher {
        override fun encrypt(plainText: String) = EncryptedSecret(plainText, "iv")
        override fun decrypt(ciphertextBase64: String, ivBase64: String) = ciphertextBase64
    }

    @Before
    fun setUp() = runBlocking {
        tempRoot = Files.createTempDirectory("seiri-backup-test").toFile()
        context = ApplicationProvider.getApplicationContext()
        preferences = UserPreferences(
            PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) {
                File(tempRoot, "prefs.preferences_pb")
            },
        )
        indexDb = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java).allowMainThreadQueries().build()
        bridgeDb = Room.inMemoryDatabaseBuilder(context, BridgeDatabase::class.java).allowMainThreadQueries().build()
        repository = MediaRepository(context, preferences, indexDb)
        pcRepository = PairedPcRepository(bridgeDb.bridge(), preferences, plainCipher)
        pcRepository.savePaired(
            pairResponse = PairResponse("dev-1", "tok-1", "bridge-1", "BackupPC", BridgeProtocolRange(1, 1), "srv"),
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
        api = BackupFakeApi()
    }

    @After
    fun tearDown() {
        bridgeDb.close()
        indexDb.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun backupUploadsOriginalsResumableAfterTaggingWithoutModifyingOriginal() = runBlocking {
        val album = File(tempRoot, "Pictures/Reddit").apply { mkdirs() }
        val img = createPng(File(album, "art.png"), Color.RED)
        val origBytesBefore = img.readBytes()
        val origMtimeBefore = img.lastModified()
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))

        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Reddit",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
            backupEnabled = true,
        ) as PlanJobResult.Planned

        api.initialHeadOffset = 10L
        api.forceOriginalConflictOnce = true
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = api,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED }) as EngineOutcome.Finished
        assertEquals(BridgeJobState.COMPLETED, outcome.job.state)
        assertEquals(1, outcome.job.taggedCount)
        assertEquals(1, outcome.job.backedUpCount)
        assertEquals(BridgeCrypto.sha256Hex(img), api.lastOriginalSha256Header)
        assertArrayEquals(origBytesBefore, img.readBytes())
        assertEquals(origMtimeBefore, img.lastModified())
    }

    @Test
    fun backupSkipsCleanlyWhenDisabledOnPcAndPausesOnDiskFull() = runBlocking {
        val album = File(tempRoot, "Pictures/Reddit").apply { mkdirs() }
        val img = createPng(File(album, "one.png"), Color.BLUE)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))

        val pc = pcRepository.defaultOrFirst()!!
        val plannedDisabled = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Reddit",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
            backupEnabled = true,
        ) as PlanJobResult.Planned

        api.backupAllowed = false
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = api,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val finished = engine.run(plannedDisabled.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED }) as EngineOutcome.Finished
        assertEquals(0, finished.job.backedUpCount)
        assertEquals(BridgeBackupState.SKIPPED, bridgeDb.bridge().itemsForJob(plannedDisabled.job.localJobId).first().backupState)

        // Now test PC disk_full during backup stage pauses cleanly for retry.
        val plannedFull = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Reddit",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
            backupEnabled = true,
        ) as PlanJobResult.Planned
        api.backupAllowed = true
        api.failOriginalWithDiskFull = true
        val retryOutcome = engine.run(plannedFull.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(retryOutcome is EngineOutcome.RetryLater)
        val pausedJob = bridgeDb.bridge().getJob(plannedFull.job.localJobId)!!
        assertEquals(BridgeJobState.PAUSED, pausedJob.state)
        assertEquals("disk_full", pausedJob.waitingFor)
    }

    @Test
    fun diskFullDuringBackupResumesOnNextRun() = runBlocking {
        val album = File(tempRoot, "Pictures/Reddit").apply { mkdirs() }
        val img = createPng(File(album, "hold.png"), Color.MAGENTA)
        LibraryIndexer(indexDb, FileSidecarStore).index(listOf(scanned(1, img)), FolderSync(emptySet(), emptyList()))
        val pc = pcRepository.defaultOrFirst()!!
        val planned = planner.planJob(
            items = listOf(media(1, img)),
            pc = pc,
            albumPath = album.absolutePath,
            albumName = "Reddit",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
            backupEnabled = true,
        ) as PlanJobResult.Planned

        api.failOriginalWithDiskFull = true
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = api,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val first = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(first is EngineOutcome.RetryLater)
        val paused = bridgeDb.bridge().getJob(planned.job.localJobId)!!
        assertEquals(BridgeJobState.PAUSED, paused.state)
        assertEquals(BridgeJobState.COMPLETED, bridgeDb.bridge().chunksForJob(planned.job.localJobId).single().state)
        assertEquals(BridgeBackupState.PENDING, bridgeDb.bridge().itemsForJob(planned.job.localJobId).single().backupState)

        api.failOriginalWithDiskFull = false
        val second = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(second is EngineOutcome.Finished)
        val finished = second as EngineOutcome.Finished
        assertEquals(BridgeJobState.COMPLETED, finished.job.state)
        assertEquals(1, finished.job.backedUpCount)
        assertEquals(BridgeBackupState.BACKED_UP, bridgeDb.bridge().itemsForJob(planned.job.localJobId).single().backupState)
    }

    @Test
    fun backupUnauthorizedSkipsItemsWithoutRevokingTheDevice() = runBlocking {
        val album = File(tempRoot, "Pictures/Reddit").apply { mkdirs() }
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
            albumName = "Reddit",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
            backupEnabled = true,
        ) as PlanJobResult.Planned

        api.originalUnauthorized = true
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = api,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Finished)
        val finished = outcome as EngineOutcome.Finished
        assertEquals(BridgeJobState.COMPLETED, finished.job.state)
        assertEquals(2, finished.job.taggedCount)
        assertEquals(0, finished.job.backedUpCount)
        assertEquals(1, api.originalPutCalls)
        val items = bridgeDb.bridge().itemsForJob(planned.job.localJobId)
        assertTrue(items.all { it.backupState == BridgeBackupState.SKIPPED })
        assertFalse(pcRepository.get(pc.bridgeId)!!.revoked)
    }

    @Test
    fun backupUnavailableSkipsRemainingBackupsWithoutFailingTheJob() = runBlocking {
        val album = File(tempRoot, "Pictures/Reddit").apply { mkdirs() }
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
            albumName = "Reddit",
            policy = BridgePolicy.MERGE,
            wifiOnly = true,
            chargingOnly = false,
            backupEnabled = true,
        ) as PlanJobResult.Planned

        api.originalBackupUnavailable = true
        val engine = BridgeJobEngine(
            context = context,
            dao = bridgeDb.bridge(),
            pcRepository = pcRepository,
            api = api,
            writeBack = writeBack,
            cacheRootProvider = { File(tempRoot, "cache") },
            pollIntervalMs = 10L,
        )
        val outcome = engine.run(planned.job.localJobId, { false }, { WorkInfo.STOP_REASON_NOT_STOPPED })
        assertTrue(outcome is EngineOutcome.Finished)
        val finished = outcome as EngineOutcome.Finished
        assertEquals(BridgeJobState.COMPLETED, finished.job.state)
        assertEquals(2, finished.job.taggedCount)
        assertEquals(0, finished.job.failedCount)
        assertEquals(0, finished.job.backedUpCount)
        assertEquals(1, api.originalPutCalls)
        val items = bridgeDb.bridge().itemsForJob(planned.job.localJobId)
        assertTrue(items.all { it.state == BridgeItemState.TAGGED })
        assertTrue(items.all { it.backupState == BridgeBackupState.SKIPPED })
        assertFalse(pcRepository.get(pc.bridgeId)!!.revoked)
    }

    @Test
    fun migration1To2PreservesV1Rows() {
        val dbFile = File(tempRoot, "v1-bridge.db")
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE bridge_pc (bridge_id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, spki_sha256 TEXT NOT NULL, last_host TEXT NOT NULL, last_port INTEGER NOT NULL, device_id TEXT NOT NULL, encrypted_token TEXT NOT NULL, token_iv TEXT NOT NULL, is_default INTEGER NOT NULL, last_seen_at INTEGER NOT NULL, revoked INTEGER NOT NULL, model_sig TEXT)",
                        )
                        db.execSQL(
                            "CREATE TABLE bridge_job (local_job_id TEXT NOT NULL PRIMARY KEY, pc_id TEXT NOT NULL, pc_name TEXT NOT NULL, album_path TEXT NOT NULL, album_name TEXT NOT NULL, policy TEXT NOT NULL, wifi_only INTEGER NOT NULL, charging_only INTEGER NOT NULL, state TEXT NOT NULL, total_items INTEGER NOT NULL, skipped_videos INTEGER NOT NULL, already_tagged_count INTEGER NOT NULL, prepared_count INTEGER NOT NULL, uploaded_count INTEGER NOT NULL, tagged_count INTEGER NOT NULL, failed_count INTEGER NOT NULL, skipped_count INTEGER NOT NULL, waiting_for TEXT, model_sig TEXT, error_message TEXT, worker_restarts INTEGER NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)",
                        )
                        db.execSQL(
                            "CREATE TABLE bridge_job_chunk (chunk_id TEXT NOT NULL PRIMARY KEY, local_job_id TEXT NOT NULL, chunk_index INTEGER NOT NULL, client_job_id TEXT NOT NULL, server_job_id TEXT, state TEXT NOT NULL, upload_chunk_bytes INTEGER NOT NULL, last_seq INTEGER NOT NULL, acked_seq INTEGER NOT NULL, waiting_for TEXT, model_sig TEXT, message TEXT)",
                        )
                        db.execSQL(
                            "CREATE TABLE bridge_job_item (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, local_job_id TEXT NOT NULL, chunk_index INTEGER NOT NULL, media_id INTEGER NOT NULL, media_path TEXT NOT NULL, mime_type TEXT NOT NULL, display_name TEXT NOT NULL, orig_bytes INTEGER NOT NULL, orig_modified_millis INTEGER NOT NULL, width INTEGER NOT NULL, height INTEGER NOT NULL, item_key TEXT, proxy_path TEXT, proxy_bytes INTEGER NOT NULL, state TEXT NOT NULL, error TEXT, error_message TEXT, retryable INTEGER NOT NULL, sidecar_existed INTEGER NOT NULL, sidecar_mtime INTEGER NOT NULL, sidecar_size INTEGER NOT NULL, result_sidecar TEXT, result_tag_count INTEGER NOT NULL, result_rating TEXT, result_model_sig TEXT, seq INTEGER NOT NULL)",
                        )
                        db.execSQL("INSERT INTO bridge_job VALUES ('j1','b1','PC','/Pictures/Art','Art','merge',1,0,'completed',1,0,0,1,1,1,0,0,NULL,NULL,NULL,0,100,200)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        val rawDb = helper.writableDatabase
        BridgeDatabase.MIGRATION_1_2.migrate(rawDb)
        rawDb.query("SELECT backup_enabled, backed_up_count FROM bridge_job WHERE local_job_id = 'j1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
            assertEquals(0, c.getInt(1))
        }
        helper.close()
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

    private class BackupFakeApi : BridgeApi {
        var backupAllowed = true
        var failOriginalWithDiskFull = false
        var originalUnauthorized = false
        var originalBackupUnavailable = false
        var originalPutCalls = 0
        var initialHeadOffset = 0L
        var forceOriginalConflictOnce = false
        var lastOriginalSha256Header: String? = null
        private val results = ArrayList<BridgeTagResult>()
        private var seq = 0

        override suspend fun fetchInfo(host: String, port: Int, spkiPinHex: String?, deviceId: String?, token: String?) =
            BridgeApiResult.Success(
                BridgeInfoResponse(
                    bridgeId = "bridge-1",
                    name = "BackupPC",
                    protocol = BridgeProtocolRange(1, 1),
                    pairingOpen = false,
                    backup = BridgeBackupInfo(allowed = backupAllowed),
                ),
            )

        override suspend fun probeAndPair(host: String, port: Int, deviceName: String, appVersion: String, sixDigitCode: String, expectedSpkiPrefixHex: String?) =
            error("unused")

        override suspend fun unpair(endpoint: BridgeEndpoint) = BridgeApiResult.Success(Unit)

        override suspend fun createJob(endpoint: BridgeEndpoint, request: CreateJobRequest): BridgeApiResult<CreateJobResponse> {
            return BridgeApiResult.Success(
                CreateJobResponse(
                    jobId = "srv-backup-1",
                    state = "uploading",
                    uploadChunkBytes = 64,
                    items = request.items.map { CreatedItemStatus(it.itemKey, "needUpload") },
                ),
            )
        }

        override suspend fun getJobStatus(endpoint: BridgeEndpoint, serverJobId: String) =
            BridgeApiResult.Success(
                JobStatusResponse(
                    jobId = serverJobId,
                    state = "completed",
                    counts = BridgeJobCounts(1, 1, 1, 0, 0),
                    lastSeq = results.size,
                ),
            )

        override suspend fun headProxyOffset(endpoint: BridgeEndpoint, serverJobId: String, itemKey: String) =
            BridgeApiResult.Success(0L)

        override suspend fun putProxy(endpoint: BridgeEndpoint, serverJobId: String, itemKey: String, offset: Long, proxyFile: File): BridgeApiResult<PutProxyResult> {
            seq++
            results += BridgeTagResult(seq, itemKey, "tagged", """{"rating":{"general":0.9},"general":{"1girl":0.8}}""", 1, "general", "m1")
            return BridgeApiResult.Success(PutProxyResult.Ok(PutChunkResponse(proxyFile.length(), complete = true)))
        }

        override suspend fun headOriginalOffset(endpoint: BridgeEndpoint, serverJobId: String, itemKey: String) =
            BridgeApiResult.Success(initialHeadOffset)

        override suspend fun putOriginalChunk(
            endpoint: BridgeEndpoint,
            serverJobId: String,
            itemKey: String,
            offset: Long,
            chunkBytes: Int,
            originalFile: File,
            originalSha256Hex: String,
        ): BridgeApiResult<PutProxyResult> {
            originalPutCalls++
            if (originalUnauthorized) {
                return BridgeApiResult.HttpError(403, "unauthorized", "Backup disabled on this PC")
            }
            if (originalBackupUnavailable) {
                return BridgeApiResult.HttpError(403, "backup_unavailable", "Backup root is not configured")
            }
            if (failOriginalWithDiskFull) {
                return BridgeApiResult.HttpError(507, "disk_full", "Not enough space on backup drive")
            }
            if (forceOriginalConflictOnce) {
                forceOriginalConflictOnce = false
                return BridgeApiResult.Success(PutProxyResult.OffsetMismatch(initialHeadOffset))
            }
            lastOriginalSha256Header = originalSha256Hex
            val next = (offset + chunkBytes).coerceAtMost(originalFile.length())
            return BridgeApiResult.Success(PutProxyResult.Ok(PutChunkResponse(next, complete = next >= originalFile.length())))
        }

        override suspend fun getResults(endpoint: BridgeEndpoint, serverJobId: String, afterSeq: Int, limit: Int) =
            BridgeApiResult.Success(ResultsResponse(results.size, true, results.filter { it.seq > afterSeq }))

        override suspend fun ackResults(endpoint: BridgeEndpoint, serverJobId: String, upToSeq: Int) = BridgeApiResult.Success(Unit)
        override suspend fun cancelJob(endpoint: BridgeEndpoint, serverJobId: String) = BridgeApiResult.Success(Unit)
        override suspend fun deleteJob(endpoint: BridgeEndpoint, serverJobId: String) = BridgeApiResult.Success(Unit)
    }
}
