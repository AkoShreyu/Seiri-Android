/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import android.content.Context
import android.os.PowerManager
import android.os.Process
import androidx.work.WorkInfo
import com.akoshreyu.seiri.bridge.db.BridgeDao
import com.akoshreyu.seiri.bridge.db.BridgeJobChunkEntity
import com.akoshreyu.seiri.bridge.db.BridgeJobEntity
import com.akoshreyu.seiri.bridge.db.BridgeJobItemEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

sealed interface EngineOutcome {
    data class Finished(
        val job: BridgeJobEntity,
        val hadRetryableErrors: Boolean,
    ) : EngineOutcome

    data object PausedByUser : EngineOutcome
    data object CancelledByUser : EngineOutcome
    data class RetryLater(val reason: String) : EngineOutcome
    data class Failed(val message: String) : EngineOutcome
}

data class EngineNotificationProgress(
    val albumName: String,
    val phaseText: String,
    val done: Int,
    val total: Int,
    val waitingFor: String?,
)

/**
 * Idempotent, persisted state machine for a single [BridgeJobEntity].
 * Drives: prepare -> create chunk -> upload proxies (with HEAD resume & immediate delete) ->
 * poll + incremental SidecarWriteBack + ack -> cleanup.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BridgeJobEngine(
    private val context: Context,
    private val dao: BridgeDao,
    private val pcRepository: PairedPcRepository,
    private val api: BridgeApi,
    private val writeBack: SidecarWriteBack,
    private val cacheRootProvider: () -> File,
    private val onRefreshAfterConflict: suspend () -> Unit = {},
    private val onJobMessage: (String) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
    private val pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
    private val thermalChecker: () -> Int = {
        context.getSystemService(PowerManager::class.java)?.currentThermalStatus
            ?: PowerManager.THERMAL_STATUS_NONE
    },
    private val maxInlineThermalWaits: Int = 12,
    private val thermalWaitStepMs: Long = 2_500L,
    private val onResolveUpdatedEndpoint: (suspend (BridgeEndpoint) -> BridgeEndpoint?)? = null,
) {

    suspend fun run(
        localJobId: String,
        isStopped: () -> Boolean,
        stopReason: () -> Int,
        onProgress: suspend (EngineNotificationProgress) -> Unit = {},
    ): EngineOutcome {
        var anyConflict = false
        val jobCacheDir = File(cacheRootProvider(), "bridge/$localJobId")
        return try {
            val initialJob = dao.getJob(localJobId)
                ?: return EngineOutcome.Failed("Job not found")

            if (initialJob.state == BridgeJobState.CANCELLED) {
                deleteCacheDir(jobCacheDir)
                return EngineOutcome.CancelledByUser
            }
            if ((initialJob.state == BridgeJobState.COMPLETED || initialJob.state == BridgeJobState.COMPLETED_WITH_ERRORS) &&
                !hasPendingBackup(initialJob)
            ) {
                deleteCacheDir(jobCacheDir)
                return EngineOutcome.Finished(initialJob, dao.retryableItems(localJobId).isNotEmpty())
            }

            val endpoint = pcRepository.endpointFor(initialJob.pcId)
                ?: run {
                    dao.updateJobState(localJobId, BridgeJobState.FAILED, null, "PC credentials not found. Please re-pair.", clock())
                    return EngineOutcome.Failed("PC credentials not found. Please re-pair.")
                }

            val chunks = dao.chunksForJob(localJobId)
            if (chunks.isEmpty()) {
                dao.refreshJobCounts(localJobId, clock())
                val updated = dao.getJob(localJobId) ?: initialJob
                val finalState = if (updated.failedCount > 0 || updated.skippedCount > 0) {
                    BridgeJobState.COMPLETED_WITH_ERRORS
                } else {
                    BridgeJobState.COMPLETED
                }
                dao.updateJobState(localJobId, finalState, null, null, clock())
                deleteCacheDir(jobCacheDir)
                val finalJob = dao.getJob(localJobId) ?: updated
                return EngineOutcome.Finished(finalJob, dao.retryableItems(localJobId).isNotEmpty())
            }

            // Phase 1: Prepare all DECLARED items across chunks into cacheDir/bridge/<localJobId>/
            val prepareOutcome = prepareAllDeclared(
                job = initialJob,
                jobCacheDir = jobCacheDir,
                isStopped = isStopped,
                stopReason = stopReason,
                onProgress = onProgress,
            )
            if (prepareOutcome != null) return prepareOutcome

            // Phase 2: Execute each chunk sequentially against the PC Bridge.
            for (chunk in chunks) {
                if (isStopped()) return handleStop(localJobId, stopReason())
                checkUserInterrupt(localJobId, jobCacheDir)?.let { return it }

                // Tagging can finish (chunk terminal) before original backup does. A later
                // run must upload originals that are still backup_state=pending.
                if (chunk.state in BridgeJobState.TERMINAL_STATES) {
                    resumePendingBackup(
                        localJobId = localJobId,
                        chunk = chunk,
                        endpoint = endpoint,
                        jobCacheDir = jobCacheDir,
                        isStopped = isStopped,
                        stopReason = stopReason,
                        onProgress = onProgress,
                    )?.let { return it }
                    continue
                }

                val currentJob = dao.getJob(localJobId) ?: break
                val chunkOutcome = runChunk(
                    job = currentJob,
                    initialChunk = chunk,
                    endpoint = endpoint,
                    jobCacheDir = jobCacheDir,
                    isStopped = isStopped,
                    stopReason = stopReason,
                    onProgress = onProgress,
                    onConflict = { anyConflict = true },
                )
                if (chunkOutcome != null) return chunkOutcome
            }

            if (anyConflict) {
                onRefreshAfterConflict()
            }

            deleteCacheDir(jobCacheDir)
            dao.refreshJobCounts(localJobId, clock())
            val finalCheck = dao.getJob(localJobId) ?: initialJob
            if (finalCheck.state != BridgeJobState.CANCELLED && hasPendingBackup(finalCheck)) {
                dao.updateJobPhaseIfNotStopped(
                    localJobId,
                    BridgeJobState.BACKING_UP,
                    null,
                    "Backup still pending",
                    clock(),
                )
                return EngineOutcome.RetryLater("Backup still pending")
            }
            val finalState = when {
                finalCheck.state == BridgeJobState.CANCELLED -> BridgeJobState.CANCELLED
                finalCheck.failedCount > 0 || finalCheck.skippedCount > 0 -> BridgeJobState.COMPLETED_WITH_ERRORS
                else -> BridgeJobState.COMPLETED
            }
            dao.updateJobState(localJobId, finalState, null, null, clock())
            val finishedJob = dao.getJob(localJobId) ?: finalCheck
            val hasRetryable = dao.retryableItems(localJobId).isNotEmpty()
            val summaryText = buildString {
                append("${finishedJob.albumName}: ${finishedJob.taggedCount} tagged")
                if (finishedJob.backupEnabled && finishedJob.backedUpCount > 0) {
                    append(", ${finishedJob.backedUpCount} backed up")
                }
                if (finishedJob.failedCount > 0) append(", ${finishedJob.failedCount} failed")
                if (finishedJob.skippedCount > 0) append(", ${finishedJob.skippedCount} skipped")
            }
            onJobMessage(summaryText)
            EngineOutcome.Finished(finishedJob, hasRetryable)
        } catch (cancelled: CancellationException) {
            if (isStopped()) {
                return handleStop(localJobId, stopReason())
            }
            throw cancelled
        }
    }

    private suspend fun prepareAllDeclared(
        job: BridgeJobEntity,
        jobCacheDir: File,
        isStopped: () -> Boolean,
        stopReason: () -> Int,
        onProgress: suspend (EngineNotificationProgress) -> Unit,
    ): EngineOutcome? {
        val allItems = dao.itemsForJob(job.localJobId)
        val declared = allItems.filter { it.state == BridgeItemState.DECLARED }
        if (declared.isEmpty()) return null

        dao.updateJobPhaseIfNotStopped(job.localJobId, BridgeJobState.PREPARING, null, null, clock())
        val alreadyPrepared = allItems.count { it.itemKey != null }
        val total = job.totalItems.coerceAtLeast(1)
        val completed = AtomicInteger(alreadyPrepared)
        val progressGate = Mutex()
        var lastNotifiedAt = 0L

        val prepareDispatcher = Dispatchers.IO.limitedParallelism(2)
        val dbMutex = Mutex()

        for (batch in declared.chunked(8)) {
            if (isStopped()) return null
            checkUserInterrupt(job.localJobId, jobCacheDir)?.let { return it }

            // Thermal pause if device gets warm during large local PNG encoding (§8-5).
            waitForThermalCooldown(
                localJobId = job.localJobId,
                jobCacheDir = jobCacheDir,
                isStopped = isStopped,
                stopReason = stopReason,
                onProgress = onProgress,
                done = completed.get(),
                total = total,
                albumName = job.albumName,
            )?.let { return it }

            coroutineScope {
                batch.map { item ->
                    async(prepareDispatcher) {
                        if (isStopped()) return@async
                        val prevPriority = Process.getThreadPriority(Process.myTid())
                        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                        try {
                            val encoded = ProxyEncoder.encodeToCache(File(item.mediaPath), jobCacheDir)
                            dbMutex.withLock {
                                when (encoded) {
                                    is ProxyEncodeResult.Encoded -> {
                                        dao.updateItemPrepared(
                                            id = item.id,
                                            itemKey = encoded.itemKey,
                                            proxyPath = encoded.proxyFile?.absolutePath,
                                            proxyBytes = encoded.pngBytes.size.toLong(),
                                            width = encoded.width,
                                            height = encoded.height,
                                            state = BridgeItemState.PREPARED,
                                            error = null,
                                            errorMessage = null,
                                            retryable = false,
                                        )
                                    }
                                    is ProxyEncodeResult.Unsupported -> {
                                        dao.updateItemPrepared(
                                            id = item.id,
                                            itemKey = null,
                                            proxyPath = null,
                                            proxyBytes = 0L,
                                            width = item.width,
                                            height = item.height,
                                            state = BridgeItemState.SKIPPED,
                                            error = "unsupported",
                                            errorMessage = encoded.reason,
                                            retryable = false,
                                        )
                                    }
                                    is ProxyEncodeResult.DecodeFailed -> {
                                        dao.updateItemPrepared(
                                            id = item.id,
                                            itemKey = null,
                                            proxyPath = null,
                                            proxyBytes = 0L,
                                            width = item.width,
                                            height = item.height,
                                            state = BridgeItemState.FAILED,
                                            error = "decode_failed",
                                            errorMessage = encoded.reason,
                                            retryable = false,
                                        )
                                    }
                                    ProxyEncodeResult.Missing -> {
                                        dao.updateItemPrepared(
                                            id = item.id,
                                            itemKey = null,
                                            proxyPath = null,
                                            proxyBytes = 0L,
                                            width = item.width,
                                            height = item.height,
                                            state = BridgeItemState.SKIPPED,
                                            error = "media_missing",
                                            errorMessage = "Original media file missing",
                                            retryable = false,
                                        )
                                    }
                                }
                            }
                            val count = completed.incrementAndGet()
                            val now = clock()
                            progressGate.withLock {
                                if (now - lastNotifiedAt >= NOTIFY_THROTTLE_MS || count == total) {
                                    lastNotifiedAt = now
                                    dao.refreshJobCounts(job.localJobId, now)
                                    onProgress(
                                        EngineNotificationProgress(
                                            albumName = job.albumName,
                                            phaseText = "Preparing",
                                            done = count,
                                            total = total,
                                            waitingFor = null,
                                        ),
                                    )
                                }
                            }
                        } finally {
                            Process.setThreadPriority(prevPriority)
                        }
                    }
                }.awaitAll()
            }
        }
        dao.refreshJobCounts(job.localJobId, clock())
        return null
    }

    private suspend fun waitForThermalCooldown(
        localJobId: String,
        jobCacheDir: File,
        isStopped: () -> Boolean,
        stopReason: () -> Int,
        onProgress: suspend (EngineNotificationProgress) -> Unit,
        done: Int,
        total: Int,
        albumName: String,
    ): EngineOutcome? {
        var waits = 0
        while (!isStopped() && thermalChecker() >= PowerManager.THERMAL_STATUS_MODERATE && waits < maxInlineThermalWaits) {
            if (waits == 0) {
                dao.updateJobPhaseIfNotStopped(localJobId, BridgeJobState.PREPARING, "thermal", "Cooling down device…", clock())
                onProgress(EngineNotificationProgress(albumName, "Cooling down…", done, total, "thermal"))
            }
            checkUserInterrupt(localJobId, jobCacheDir)?.let { return it }
            waits++
            delay(thermalWaitStepMs)
        }
        if (isStopped()) return handleStop(localJobId, stopReason())
        checkUserInterrupt(localJobId, jobCacheDir)?.let { return it }
        if (thermalChecker() >= PowerManager.THERMAL_STATUS_MODERATE) {
            val msg = "Cooling down device — will resume automatically"
            dao.updateJobPhaseIfNotStopped(localJobId, BridgeJobState.PAUSED, "thermal", msg, clock())
            return EngineOutcome.RetryLater(msg)
        }
        if (waits > 0) {
            dao.updateJobPhaseIfNotStopped(localJobId, BridgeJobState.PREPARING, null, null, clock())
        }
        return null
    }

    private suspend fun runChunk(
        job: BridgeJobEntity,
        initialChunk: BridgeJobChunkEntity,
        endpoint: BridgeEndpoint,
        jobCacheDir: File,
        isStopped: () -> Boolean,
        stopReason: () -> Int,
        onProgress: suspend (EngineNotificationProgress) -> Unit,
        onConflict: () -> Unit,
    ): EngineOutcome? {
        var chunk = initialChunk
        val chunkItems = dao.itemsForChunk(job.localJobId, chunk.chunkIndex)
        val activeChunkItems = chunkItems.filter {
            it.state != BridgeItemState.FAILED && it.state != BridgeItemState.SKIPPED && it.state != BridgeItemState.TAGGED
        }
        if (activeChunkItems.isEmpty()) {
            resumePendingBackup(
                localJobId = job.localJobId,
                chunk = chunk,
                endpoint = endpoint,
                jobCacheDir = jobCacheDir,
                isStopped = isStopped,
                stopReason = stopReason,
                onProgress = onProgress,
                job = job,
            )?.let { return it }
            if (chunk.state !in BridgeJobState.TERMINAL_STATES) {
                dao.upsertChunk(chunk.copy(state = BridgeJobState.COMPLETED_WITH_ERRORS))
            }
            return null
        }

        // 2a. Create server job for this chunk if not already created.
        if (chunk.serverJobId == null) {
            val prepared = activeChunkItems.filter { it.itemKey != null }
            if (prepared.isEmpty()) {
                dao.upsertChunk(chunk.copy(state = BridgeJobState.COMPLETED_WITH_ERRORS))
                return null
            }
            val uniqueByKey = LinkedHashMap<String, BridgeJobItemEntity>(prepared.size)
            for (item in prepared) {
                val key = item.itemKey ?: continue
                uniqueByKey.putIfAbsent(key, item)
            }
            val createReq = CreateJobRequest(
                clientJobId = chunk.clientJobId,
                source = BridgeJobSource(
                    albumPath = BridgeJobPlanner.relativeAlbumPath(job.albumPath).ifBlank { null },
                    albumName = job.albumName.ifBlank { null },
                ),
                options = BridgeJobOptions(
                    profile = "android",
                    backup = job.backupEnabled,
                    policy = job.policy,
                ),
                items = uniqueByKey.values.map { item ->
                    val ext = File(item.mediaPath).extension.lowercase().ifEmpty { "jpg" }
                    BridgeCreateJobItem(
                        itemKey = item.itemKey!!,
                        ext = ext,
                        origName = item.displayName,
                        origBytes = item.origBytes,
                        proxyBytes = item.proxyBytes,
                        width = item.width.coerceAtLeast(1),
                        height = item.height.coerceAtLeast(1),
                    )
                },
            )
            val created = callWithBackoff(job.localJobId, endpoint, isStopped, CallScope.JOB) {
                api.createJob(endpoint, createReq)
            }
            when (created) {
                is CallOutcome.ItemFailed -> return failJob(job.localJobId, created.message)
                is CallOutcome.Ok -> {
                    val res = created.value
                    chunk = chunk.copy(
                        serverJobId = res.jobId,
                        state = res.state,
                        uploadChunkBytes = res.uploadChunkBytes.coerceAtLeast(64 * 1024),
                    )
                    dao.upsertChunk(chunk)
                    checkUserInterrupt(job.localJobId, jobCacheDir)?.let { interrupted ->
                        if (interrupted == EngineOutcome.CancelledByUser) {
                            runCatching { api.cancelJob(endpoint, res.jobId) }
                        }
                        return interrupted
                    }
                    val statusByKey = res.items.associateBy { it.itemKey }
                    for (item in prepared) {
                        val key = item.itemKey ?: continue
                        when (val s = statusByKey[key]?.state) {
                            "haveResult" -> {
                                item.proxyPath?.let { File(it).delete() }
                                dao.markItemUploaded(item.id, BridgeItemState.TAGGING)
                            }
                            "rejected" -> {
                                item.proxyPath?.let { File(it).delete() }
                                dao.updateItemState(
                                    id = item.id,
                                    state = BridgeItemState.FAILED,
                                    error = statusByKey[key]?.error ?: "rejected",
                                    errorMessage = "Rejected by PC Bridge",
                                    retryable = false,
                                )
                            }
                            else -> Unit
                        }
                    }
                    pcRepository.updateSeen(endpoint.bridgeId, endpoint.host, endpoint.port, nowMillis = clock())
                }
                is CallOutcome.Abort -> return created.outcome
            }
        }

        val serverJobId = chunk.serverJobId ?: return EngineOutcome.Failed("Missing server job ID")
        checkUserInterrupt(job.localJobId, jobCacheDir)?.let { return it }

        // 2b. Upload all PREPARED items (deduplicated per itemKey).
        dao.updateJobPhaseIfNotStopped(job.localJobId, BridgeJobState.UPLOADING, null, null, clock())
        val toUpload = dao.itemsForChunkInState(job.localJobId, chunk.chunkIndex, BridgeItemState.PREPARED)
        val groupedByKey = LinkedHashMap<String, MutableList<BridgeJobItemEntity>>()
        for (item in toUpload) {
            val key = item.itemKey ?: continue
            groupedByKey.getOrPut(key) { ArrayList(1) }.add(item)
        }

        var lastUploadNotify = 0L
        for ((itemKey, group) in groupedByKey) {
            if (isStopped()) return handleStop(job.localJobId, stopReason())
            checkUserInterrupt(job.localJobId, jobCacheDir)?.let { return it }

            val primary = group.first()
            var proxyFile = primary.proxyPath?.let(::File)
            if (proxyFile == null || !proxyFile.isFile) {
                val reencoded = ProxyEncoder.encodeToCache(File(primary.mediaPath), jobCacheDir)
                if (reencoded is ProxyEncodeResult.Encoded && reencoded.proxyFile != null) {
                    proxyFile = reencoded.proxyFile
                } else {
                    for (item in group) {
                        dao.updateItemState(item.id, BridgeItemState.FAILED, "proxy_missing", "Could not prepare proxy for upload", false)
                    }
                    continue
                }
            }

            val uploadOutcome = uploadSingleProxy(
                localJobId = job.localJobId,
                endpoint = endpoint,
                serverJobId = serverJobId,
                itemKey = itemKey,
                proxyFile = proxyFile,
                isStopped = isStopped,
            )
            when (uploadOutcome) {
                is CallOutcome.ItemFailed -> {
                    for (item in group) {
                        dao.updateItemState(
                            id = item.id,
                            state = BridgeItemState.FAILED,
                            error = uploadOutcome.code,
                            errorMessage = uploadOutcome.message,
                            retryable = uploadOutcome.retryable,
                        )
                    }
                }
                is CallOutcome.Ok -> {
                    proxyFile.delete()
                    for (item in group) {
                        dao.markItemUploaded(item.id, BridgeItemState.QUEUED)
                    }
                    val now = clock()
                    if (now - lastUploadNotify >= NOTIFY_THROTTLE_MS) {
                        lastUploadNotify = now
                        dao.refreshJobCounts(job.localJobId, now)
                        val refreshed = dao.getJob(job.localJobId) ?: job
                        onProgress(
                            EngineNotificationProgress(
                                albumName = job.albumName,
                                phaseText = "Uploading",
                                done = refreshed.uploadedCount,
                                total = refreshed.totalItems,
                                waitingFor = null,
                            ),
                        )
                    }
                }
                is CallOutcome.Abort -> return uploadOutcome.outcome
            }
        }

        // 2c. Poll status + incremental results until chunk is done.
        // Items already failed (rejected upload, incomplete proxy) must not keep the phone
        // polling a PC job that will never become terminal.
        if (!chunkItemsStillOpen(job.localJobId, chunk.chunkIndex)) {
            if (chunk.state !in BridgeJobState.TERMINAL_STATES) {
                val settled = dao.itemsForChunk(job.localJobId, chunk.chunkIndex)
                chunk = chunk.copy(state = settledChunkState(settled))
                dao.upsertChunk(chunk)
            }
        } else {
            dao.updateJobPhaseIfNotStopped(job.localJobId, BridgeJobState.RUNNING, null, null, clock())
            while (true) {
                if (isStopped()) return handleStop(job.localJobId, stopReason())
                checkUserInterrupt(job.localJobId, jobCacheDir)?.let { return it }
                val freshJob = dao.getJob(job.localJobId) ?: return EngineOutcome.Failed("Job removed")

                val statusCall = callWithBackoff(job.localJobId, endpoint, isStopped, CallScope.JOB) {
                    api.getJobStatus(endpoint, serverJobId)
                }
                val status = when (statusCall) {
                    is CallOutcome.Ok -> statusCall.value
                    is CallOutcome.Abort -> return statusCall.outcome
                    is CallOutcome.ItemFailed -> return failJob(job.localJobId, statusCall.message)
                }

                val modelSig = status.modelSig
                if (!modelSig.isNullOrBlank() && modelSig != freshJob.modelSig) {
                    dao.updateJobModelSig(job.localJobId, modelSig, clock())
                    pcRepository.updateSeen(endpoint.bridgeId, endpoint.host, endpoint.port, modelSig, clock())
                }
                dao.updateJobPhaseIfNotStopped(job.localJobId, BridgeJobState.RUNNING, status.queue.waitingFor, status.message, clock())

                // Pull all available results incrementally.
                var fetchedAnyResult = false
                do {
                    val resultsCall = callWithBackoff(job.localJobId, endpoint, isStopped, CallScope.JOB) {
                        api.getResults(endpoint, serverJobId, afterSeq = chunk.ackedSeq, limit = 500)
                    }
                    val page = when (resultsCall) {
                        is CallOutcome.Ok -> resultsCall.value
                        is CallOutcome.Abort -> return resultsCall.outcome
                        is CallOutcome.ItemFailed -> return failJob(job.localJobId, resultsCall.message)
                    }

                    if (page.results.isNotEmpty()) {
                        fetchedAnyResult = true
                        val wb = writeBack.applyResults(job.localJobId, chunk.chunkIndex, job.policy, page.results)
                        if (wb.hadConflict) onConflict()

                        val highestSeq = maxOf(chunk.ackedSeq, page.results.maxOf { it.seq })
                        if (highestSeq > chunk.ackedSeq) {
                            val ackCall = callWithBackoff(job.localJobId, endpoint, isStopped, CallScope.JOB) {
                                api.ackResults(endpoint, serverJobId, highestSeq)
                            }
                            if (ackCall is CallOutcome.Abort) return ackCall.outcome
                            if (ackCall is CallOutcome.ItemFailed) return failJob(job.localJobId, ackCall.message)
                            chunk = chunk.copy(ackedSeq = highestSeq, lastSeq = maxOf(page.lastSeq, highestSeq))
                            dao.upsertChunk(chunk)
                        }
                        dao.refreshJobCounts(job.localJobId, clock())
                    } else {
                        chunk = chunk.copy(lastSeq = maxOf(chunk.lastSeq, page.lastSeq))
                    }

                    val chunkDoneOnServer = status.state in BridgeJobState.TERMINAL_STATES || status.state == "expired"
                    val morePages = page.results.size >= 500 && page.lastSeq > chunk.ackedSeq
                    if (!morePages && chunkDoneOnServer && (page.done || page.lastSeq <= chunk.ackedSeq)) {
                        serverStopOutcome(job, chunk, status, jobCacheDir)?.let { return it }
                        chunk = chunk.copy(
                            state = status.state,
                            waitingFor = status.queue.waitingFor,
                            modelSig = status.modelSig ?: chunk.modelSig,
                            message = status.message,
                        )
                        dao.upsertChunk(chunk)
                        break
                    }
                } while (pageHasMore(fetchedAnyResult, status.lastSeq, chunk.ackedSeq))

                if (status.state in BridgeJobState.TERMINAL_STATES || status.state == "expired") {
                    serverStopOutcome(job, chunk, status, jobCacheDir)?.let { return it }
                    chunk = chunk.copy(
                        state = status.state,
                        waitingFor = null,
                        modelSig = status.modelSig ?: chunk.modelSig,
                        message = status.message,
                    )
                    dao.upsertChunk(chunk)
                    break
                }

                if (!chunkItemsStillOpen(job.localJobId, chunk.chunkIndex)) {
                    val settled = dao.itemsForChunk(job.localJobId, chunk.chunkIndex)
                    chunk = chunk.copy(
                        state = settledChunkState(settled),
                        waitingFor = null,
                        modelSig = status.modelSig ?: chunk.modelSig,
                        message = status.message,
                    )
                    dao.upsertChunk(chunk)
                    break
                }

                val delayMs = if (status.queue.waitingFor != null) 3_000L else pollIntervalMs
                delay(delayMs)
            }
        }

        val currentJob = dao.getJob(job.localJobId) ?: job
        if (currentJob.backupEnabled && chunk.state != BridgeJobState.FAILED) {
            backupChunkOriginals(
                job = currentJob,
                chunk = chunk,
                endpoint = endpoint,
                serverJobId = serverJobId,
                jobCacheDir = jobCacheDir,
                isStopped = isStopped,
                stopReason = stopReason,
                onProgress = onProgress,
            )?.let { return it }
        }
        return null
    }

    private suspend fun backupChunkOriginals(
        job: BridgeJobEntity,
        chunk: BridgeJobChunkEntity,
        endpoint: BridgeEndpoint,
        serverJobId: String,
        jobCacheDir: File,
        isStopped: () -> Boolean,
        stopReason: () -> Int,
        onProgress: suspend (EngineNotificationProgress) -> Unit,
    ): EngineOutcome? {
        val pendingItems = dao.taggedItemsNeedingBackup(job.localJobId, chunk.chunkIndex)
        if (pendingItems.isEmpty()) return null

        val infoCall = callWithBackoff(job.localJobId, endpoint, isStopped, CallScope.JOB) {
            api.fetchInfo(endpoint.host, endpoint.port, endpoint.spkiSha256Hex, endpoint.deviceId, endpoint.token)
        }
        val info = when (infoCall) {
            is CallOutcome.Ok -> infoCall.value
            is CallOutcome.Abort -> return infoCall.outcome
            is CallOutcome.ItemFailed -> return failJob(job.localJobId, infoCall.message)
        }
        if (info.backup?.allowed == false) {
            for (item in pendingItems) {
                dao.updateItemBackupState(item.id, BridgeBackupState.SKIPPED, "Backups disabled on PC")
            }
            dao.refreshJobCounts(job.localJobId, clock())
            return null
        }

        val maxOriginalBytes = info.limits?.maxOriginalBytes ?: (500L * 1024L * 1024L)
        dao.updateJobPhaseIfNotStopped(job.localJobId, BridgeJobState.BACKING_UP, null, null, clock())
        var lastBackupNotify = 0L

        for (item in pendingItems) {
            if (isStopped()) return handleStop(job.localJobId, stopReason())
            checkUserInterrupt(job.localJobId, jobCacheDir)?.let { return it }

            val itemKey = item.itemKey
            if (itemKey == null) {
                dao.updateItemBackupState(item.id, BridgeBackupState.FAILED, "Missing item key")
                continue
            }
            val origFile = File(item.mediaPath)
            if (!origFile.isFile) {
                dao.updateItemBackupState(item.id, BridgeBackupState.SKIPPED, "Original media missing")
                dao.refreshJobCounts(job.localJobId, clock())
                continue
            }
            val origSize = origFile.length()
            if (origSize > maxOriginalBytes) {
                dao.updateItemBackupState(item.id, BridgeBackupState.SKIPPED, "too_large")
                dao.refreshJobCounts(job.localJobId, clock())
                continue
            }

            val origSha = item.origSha256 ?: kotlinx.coroutines.withContext(Dispatchers.IO) {
                BridgeCrypto.sha256Hex(origFile)
            }.also { dao.updateItemOrigSha(item.id, it) }

            val headCall = callWithBackoff(job.localJobId, endpoint, isStopped, CallScope.BACKUP) {
                api.headOriginalOffset(endpoint, serverJobId, itemKey)
            }
            var offset = when (headCall) {
                is CallOutcome.Ok -> headCall.value.coerceIn(0L, origSize)
                is CallOutcome.Abort -> return headCall.outcome
                is CallOutcome.ItemFailed -> {
                    if (headCall.backupDisabled) {
                        skipRemainingBackups(pendingItems, item.id, headCall.message, job.localJobId)
                        return null
                    }
                    dao.updateItemBackupState(item.id, BridgeBackupState.FAILED, headCall.message)
                    continue
                }
            }

            var itemRejectedOrFailed = false
            var complete = offset >= origSize && origSize > 0L
            var mismatchRetries = 0
            while (!complete) {
                if (isStopped()) return handleStop(job.localJobId, stopReason())
                checkUserInterrupt(job.localJobId, jobCacheDir)?.let { return it }

                val putCall = callWithBackoff(job.localJobId, endpoint, isStopped, CallScope.BACKUP) {
                    when (
                        val res = api.putOriginalChunk(
                            endpoint = endpoint,
                            serverJobId = serverJobId,
                            itemKey = itemKey,
                            offset = offset,
                            chunkBytes = chunk.uploadChunkBytes,
                            originalFile = origFile,
                            originalSha256Hex = origSha,
                        )
                    ) {
                        is BridgeApiResult.HttpError -> {
                            if (res.code == "too_large" || res.code == "unsupported_type") {
                                BridgeApiResult.Success(PutProxyResult.Ok(PutChunkResponse(offset, complete = false)))
                                    .also { itemRejectedOrFailed = true }
                            } else {
                                res
                            }
                        }
                        else -> res
                    }
                }
                when (putCall) {
                    is CallOutcome.Abort -> return putCall.outcome
                    is CallOutcome.ItemFailed -> {
                        if (putCall.backupDisabled) {
                            skipRemainingBackups(pendingItems, item.id, putCall.message, job.localJobId)
                            return null
                        }
                        dao.updateItemBackupState(item.id, BridgeBackupState.FAILED, putCall.message)
                        itemRejectedOrFailed = true
                        break
                    }
                    is CallOutcome.Ok -> {
                        if (itemRejectedOrFailed) {
                            dao.updateItemBackupState(item.id, BridgeBackupState.SKIPPED, "Rejected by PC backup")
                            break
                        }
                        when (val putRes = putCall.value) {
                            is PutProxyResult.Ok -> {
                                if (putRes.response.complete || putRes.response.offset >= origSize) {
                                    complete = true
                                } else {
                                    offset = putRes.response.offset.coerceAtLeast(offset + 1L).coerceAtMost(origSize)
                                }
                            }
                            is PutProxyResult.OffsetMismatch -> {
                                mismatchRetries++
                                if (mismatchRetries > 4) {
                                    dao.updateItemBackupState(item.id, BridgeBackupState.FAILED, "Upload offset mismatch")
                                    itemRejectedOrFailed = true
                                    break
                                }
                                offset = putRes.currentOffset.coerceIn(0L, origSize)
                            }
                        }
                    }
                }
            }

            if (!itemRejectedOrFailed) {
                dao.updateItemBackupState(item.id, BridgeBackupState.BACKED_UP, null)
            }
            val now = clock()
            dao.refreshJobCounts(job.localJobId, now)
            if (now - lastBackupNotify >= NOTIFY_THROTTLE_MS) {
                lastBackupNotify = now
                val refreshed = dao.getJob(job.localJobId) ?: job
                onProgress(
                    EngineNotificationProgress(
                        albumName = job.albumName,
                        phaseText = "Backing up originals",
                        done = refreshed.backedUpCount,
                        total = refreshed.taggedCount.coerceAtLeast(1),
                        waitingFor = null,
                    ),
                )
            }
        }
        return null
    }

    private fun pageHasMore(fetched: Boolean, serverLastSeq: Int, ackedSeq: Int): Boolean =
        fetched && serverLastSeq > ackedSeq

    /**
     * Terminal server states that must not be stored as a normal completion.
     * Returns null for completed / completedWithErrors / expired so the caller records the chunk.
     */
    private suspend fun serverStopOutcome(
        job: BridgeJobEntity,
        chunk: BridgeJobChunkEntity,
        status: JobStatusResponse,
        jobCacheDir: File,
    ): EngineOutcome? {
        if (status.state == BridgeJobState.CANCELLED) {
            return finishCancelledByServer(job, chunk, status, jobCacheDir)
        }
        if (status.state == BridgeJobState.FAILED &&
            isModelMissingFailure(job.localJobId, chunk.chunkIndex, status)
        ) {
            return finishModelMissing(job, chunk, status, jobCacheDir)
        }
        if (status.state == BridgeJobState.FAILED) {
            dao.upsertChunk(
                chunk.copy(
                    state = status.state,
                    waitingFor = null,
                    modelSig = status.modelSig ?: chunk.modelSig,
                    message = status.message,
                ),
            )
            val errMsg = status.message ?: "PC job failed"
            dao.updateJobState(job.localJobId, BridgeJobState.FAILED, null, errMsg, clock())
            return EngineOutcome.Failed(errMsg)
        }
        return null
    }

    private suspend fun finishCancelledByServer(
        job: BridgeJobEntity,
        chunk: BridgeJobChunkEntity,
        status: JobStatusResponse,
        jobCacheDir: File,
    ): EngineOutcome {
        // One cancelled server chunk ends the local job. Mark every still-open item first
        // (later chunks are often only prepared) so a CANCELLED bail-out is not their only pass.
        val items = dao.itemsForJob(job.localJobId)
        for (item in items) {
            if (item.state == BridgeItemState.TAGGED ||
                item.state == BridgeItemState.FAILED ||
                item.state == BridgeItemState.SKIPPED
            ) {
                continue
            }
            dao.updateItemState(
                id = item.id,
                state = BridgeItemState.SKIPPED,
                error = "cancelled",
                errorMessage = "Cancelled on PC",
                retryable = false,
            )
        }
        dao.upsertChunk(
            chunk.copy(
                state = BridgeJobState.CANCELLED,
                waitingFor = null,
                modelSig = status.modelSig ?: chunk.modelSig,
                message = status.message,
            ),
        )
        for (other in dao.chunksForJob(job.localJobId)) {
            if (other.chunkIndex == chunk.chunkIndex) continue
            if (other.state in BridgeJobState.TERMINAL_STATES) continue
            dao.upsertChunk(other.copy(state = BridgeJobState.CANCELLED, waitingFor = null))
        }
        dao.refreshJobCounts(job.localJobId, clock())
        dao.updateJobState(job.localJobId, BridgeJobState.CANCELLED, null, status.message, clock())
        deleteCacheDir(jobCacheDir)
        return EngineOutcome.CancelledByUser
    }

    private suspend fun isModelMissingFailure(
        localJobId: String,
        chunkIndex: Int,
        status: JobStatusResponse,
    ): Boolean {
        if (messageCarriesCode(status.message, "model_missing")) return true
        val items = dao.itemsForChunk(localJobId, chunkIndex)
        val relevant = items.filter { it.state != BridgeItemState.SKIPPED }
        if (relevant.isEmpty()) return false
        return relevant.all { it.state == BridgeItemState.FAILED && it.error == "model_missing" }
    }

    private suspend fun finishModelMissing(
        job: BridgeJobEntity,
        chunk: BridgeJobChunkEntity,
        status: JobStatusResponse,
        jobCacheDir: File,
    ): EngineOutcome {
        // The PC job stays failed. Leave model_missing rows FAILED and retryable so Retry failed
        // can plan a new server job, and do not poll this server id again.
        val items = dao.itemsForJob(job.localJobId)
        for (item in items) {
            val failedForOtherReason = item.state == BridgeItemState.FAILED && item.error != "model_missing"
            if (item.state == BridgeItemState.TAGGED ||
                item.state == BridgeItemState.SKIPPED ||
                failedForOtherReason
            ) {
                continue
            }
            if (item.state == BridgeItemState.FAILED && item.error == "model_missing" && item.retryable) {
                continue
            }
            val keptMessage = item.errorMessage?.takeIf { item.error == "model_missing" }
            dao.updateItemState(
                id = item.id,
                state = BridgeItemState.FAILED,
                error = "model_missing",
                errorMessage = keptMessage ?: MODEL_MISSING_MESSAGE,
                retryable = true,
            )
        }
        dao.upsertChunk(
            chunk.copy(
                state = BridgeJobState.FAILED,
                waitingFor = null,
                modelSig = status.modelSig ?: chunk.modelSig,
                message = status.message,
            ),
        )
        for (other in dao.chunksForJob(job.localJobId)) {
            if (other.chunkIndex == chunk.chunkIndex) continue
            if (other.state in BridgeJobState.TERMINAL_STATES) continue
            dao.upsertChunk(
                other.copy(
                    state = BridgeJobState.FAILED,
                    waitingFor = null,
                    message = other.message ?: MODEL_MISSING_MESSAGE,
                ),
            )
        }
        dao.refreshJobCounts(job.localJobId, clock())
        dao.updateJobState(
            job.localJobId,
            BridgeJobState.COMPLETED_WITH_ERRORS,
            null,
            MODEL_MISSING_MESSAGE,
            clock(),
        )
        deleteCacheDir(jobCacheDir)
        val finished = dao.getJob(job.localJobId) ?: return EngineOutcome.Failed("Job removed")
        return EngineOutcome.Finished(finished, dao.retryableItems(job.localJobId).isNotEmpty())
    }

    private fun messageCarriesCode(message: String?, code: String): Boolean {
        if (message.isNullOrBlank()) return false
        return message.split(Regex("[^A-Za-z0-9_]+")).any { it.equals(code, ignoreCase = true) }
    }

    private suspend fun uploadSingleProxy(
        localJobId: String,
        endpoint: BridgeEndpoint,
        serverJobId: String,
        itemKey: String,
        proxyFile: File,
        isStopped: () -> Boolean,
    ): CallOutcome<Unit> {
        var offset = when (
            val head = callWithBackoff(localJobId, endpoint, isStopped, CallScope.ITEM) {
                api.headProxyOffset(endpoint, serverJobId, itemKey)
            }
        ) {
            is CallOutcome.Ok -> head.value
            is CallOutcome.Abort -> return head
            is CallOutcome.ItemFailed -> return head
        }

        var attempts = 0
        while (attempts < 4) {
            attempts++
            val put = callWithBackoff(localJobId, endpoint, isStopped, CallScope.ITEM) {
                api.putProxy(endpoint, serverJobId, itemKey, offset, proxyFile)
            }
            when (put) {
                is CallOutcome.Ok -> when (val res = put.value) {
                    is PutProxyResult.Ok -> {
                        if (res.response.complete) return CallOutcome.Ok(Unit)
                        offset = res.response.offset
                    }
                    is PutProxyResult.OffsetMismatch -> {
                        offset = res.currentOffset
                    }
                }
                is CallOutcome.Abort -> return put
                is CallOutcome.ItemFailed -> return put
            }
        }
        return CallOutcome.ItemFailed(
            code = "upload_incomplete",
            message = "Proxy upload did not complete",
            retryable = true,
        )
    }

    private enum class CallScope {
        /** Create, status, results, ack, info. Unknown errors fail the job. */
        JOB,

        /** Proxy HEAD/PUT. Item 4xx fails that item only. */
        ITEM,

        /** Original backup HEAD/PUT. 403 unauthorized or backup_unavailable skips backup and does not revoke the device. */
        BACKUP,
    }

    private sealed interface CallOutcome<out T> {
        data class Ok<T>(val value: T) : CallOutcome<T>
        data class Abort(val outcome: EngineOutcome) : CallOutcome<Nothing>
        data class ItemFailed(
            val code: String,
            val message: String,
            val retryable: Boolean,
            val backupDisabled: Boolean = false,
        ) : CallOutcome<Nothing>
    }

    private suspend fun <T> callWithBackoff(
        localJobId: String,
        endpoint: BridgeEndpoint,
        isStopped: () -> Boolean,
        scope: CallScope,
        block: suspend () -> BridgeApiResult<T>,
    ): CallOutcome<T> {
        var backoffMs = 1_500L
        val itemScoped = scope == CallScope.ITEM || scope == CallScope.BACKUP
        for (attempt in 0..2) {
            if (isStopped()) return CallOutcome.Abort(EngineOutcome.RetryLater("Stopped"))
            when (val res = block()) {
                is BridgeApiResult.Success -> return CallOutcome.Ok(res.value)
                is BridgeApiResult.PinMismatch -> {
                    pcRepository.revertAfterPinMismatch(endpoint.bridgeId, endpoint.host, endpoint.port)
                    val msg = "PC TLS certificate changed (${res.expectedShort} -> ${res.actualShort}). Re-pair this PC."
                    dao.updateJobState(localJobId, BridgeJobState.PAUSED, "pin_mismatch", msg, clock())
                    return CallOutcome.Abort(EngineOutcome.Failed(msg))
                }
                is BridgeApiResult.ProtocolIncompatible -> {
                    dao.updateJobState(localJobId, BridgeJobState.FAILED, null, res.message, clock())
                    return CallOutcome.Abort(EngineOutcome.Failed(res.message))
                }
                is BridgeApiResult.HttpError -> {
                    val backupDisabled = scope == CallScope.BACKUP &&
                        res.status == 403 &&
                        (res.code == "unauthorized" || res.code == "backup_unavailable")
                    when {
                        res.code == "device_revoked" -> {
                            pcRepository.markRevoked(endpoint.bridgeId)
                            val msg = "This PC removed this phone. Re-pair in Settings."
                            dao.updateJobState(localJobId, BridgeJobState.FAILED, null, msg, clock())
                            return CallOutcome.Abort(EngineOutcome.Failed(msg))
                        }
                        res.code == "protocol_unsupported" -> {
                            val msg = res.message.ifBlank { "PC bridge protocol is not supported." }
                            dao.updateJobState(localJobId, BridgeJobState.FAILED, null, msg, clock())
                            return CallOutcome.Abort(EngineOutcome.Failed(msg))
                        }
                        backupDisabled -> {
                            val msg = res.message.ifBlank { "Backups disabled on PC" }
                            return CallOutcome.ItemFailed(
                                code = res.code,
                                message = msg,
                                retryable = false,
                                backupDisabled = true,
                            )
                        }
                        res.status == 401 || res.code == "unauthorized" -> {
                            val msg = res.message.ifBlank { "PC rejected this phone. Re-pair in Settings." }
                            dao.updateJobState(localJobId, BridgeJobState.FAILED, null, msg, clock())
                            return CallOutcome.Abort(EngineOutcome.Failed(msg))
                        }
                        res.status == 429 || res.code == "busy" || res.code == "too_many_jobs" -> {
                            val waitMs = ((res.retryAfterSec ?: 5).coerceIn(1, 30) * 1_000L)
                            delay(waitMs)
                        }
                        res.code == "disk_full" -> {
                            val msg = "Not enough disk space on PC spool."
                            dao.updateJobState(localJobId, BridgeJobState.PAUSED, "disk_full", msg, clock())
                            return CallOutcome.Abort(EngineOutcome.RetryLater(msg))
                        }
                        res.code == "model_missing" -> {
                            dao.updateJobState(localJobId, BridgeJobState.PAUSED, "model", MODEL_MISSING_MESSAGE, clock())
                            return CallOutcome.Abort(EngineOutcome.RetryLater(MODEL_MISSING_MESSAGE))
                        }
                        res.status in 500..599 && attempt < 2 -> {
                            delay(backoffMs)
                            backoffMs = (backoffMs * 2).coerceAtMost(10_000L)
                        }
                        itemScoped -> {
                            val msg = res.message.ifBlank { "Bridge error (${res.code})" }
                            return CallOutcome.ItemFailed(
                                code = res.code.ifBlank { "http_${res.status}" },
                                message = msg,
                                retryable = itemFailureRetryable(res),
                            )
                        }
                        else -> {
                            val msg = res.message.ifBlank { "Bridge error (${res.code})" }
                            dao.updateJobState(localJobId, BridgeJobState.FAILED, null, msg, clock())
                            return CallOutcome.Abort(EngineOutcome.Failed(msg))
                        }
                    }
                }
                is BridgeApiResult.NetworkError -> {
                    if (attempt == 0) {
                        val refreshed = onResolveUpdatedEndpoint?.invoke(endpoint)
                        if (refreshed != null && (refreshed.host != endpoint.host || refreshed.port != endpoint.port)) {
                            dao.updateJobPhaseIfNotStopped(localJobId, BridgeJobState.PAUSED, "offline", "PC moved IP — retrying", clock())
                            return CallOutcome.Abort(EngineOutcome.RetryLater("PC endpoint updated"))
                        }
                    }
                    if (attempt < 2) {
                        delay(backoffMs)
                        backoffMs = (backoffMs * 2).coerceAtMost(10_000L)
                    } else {
                        val msg = "PC not reachable"
                        dao.updateJobState(localJobId, BridgeJobState.PAUSED, "offline", msg, clock())
                        return CallOutcome.Abort(EngineOutcome.RetryLater(msg))
                    }
                }
            }
        }
        dao.updateJobState(localJobId, BridgeJobState.PAUSED, "offline", "PC not reachable", clock())
        return CallOutcome.Abort(EngineOutcome.RetryLater("PC not reachable"))
    }

    private suspend fun failJob(localJobId: String, message: String): EngineOutcome.Failed {
        val msg = message.ifBlank { "PC tagging failed" }
        dao.updateJobState(localJobId, BridgeJobState.FAILED, null, msg, clock())
        return EngineOutcome.Failed(msg)
    }

    private fun itemFailureRetryable(error: BridgeApiResult.HttpError): Boolean = when (error.code) {
        "hash_mismatch", "not_found", "worker_crashed" -> true
        "unsupported_type", "too_large", "decode_failed", "cancelled", "unauthorized", "backup_unavailable" -> false
        else -> error.status == 408 || error.status == 409 || error.status == 425 || error.status in 500..599
    }

    private suspend fun chunkItemsStillOpen(localJobId: String, chunkIndex: Int): Boolean =
        dao.itemsForChunk(localJobId, chunkIndex).any { item ->
            item.state != BridgeItemState.FAILED &&
                item.state != BridgeItemState.SKIPPED &&
                item.state != BridgeItemState.TAGGED
        }

    private fun settledChunkState(items: List<BridgeJobItemEntity>): String {
        val bad = items.any { it.state == BridgeItemState.FAILED || it.state == BridgeItemState.SKIPPED }
        return if (bad) BridgeJobState.COMPLETED_WITH_ERRORS else BridgeJobState.COMPLETED
    }

    private suspend fun hasPendingBackup(job: BridgeJobEntity): Boolean {
        if (!job.backupEnabled) return false
        return dao.itemsForJob(job.localJobId).any { item ->
            item.state == BridgeItemState.TAGGED && item.backupState == BridgeBackupState.PENDING
        }
    }

    private suspend fun resumePendingBackup(
        localJobId: String,
        chunk: BridgeJobChunkEntity,
        endpoint: BridgeEndpoint,
        jobCacheDir: File,
        isStopped: () -> Boolean,
        stopReason: () -> Int,
        onProgress: suspend (EngineNotificationProgress) -> Unit,
        job: BridgeJobEntity? = null,
    ): EngineOutcome? {
        if (chunk.state == BridgeJobState.FAILED) return null
        val serverJobId = chunk.serverJobId ?: return null
        val current = job ?: dao.getJob(localJobId) ?: return null
        if (!current.backupEnabled) return null
        if (dao.taggedItemsNeedingBackup(localJobId, chunk.chunkIndex).isEmpty()) return null
        return backupChunkOriginals(
            job = current,
            chunk = chunk,
            endpoint = endpoint,
            serverJobId = serverJobId,
            jobCacheDir = jobCacheDir,
            isStopped = isStopped,
            stopReason = stopReason,
            onProgress = onProgress,
        )
    }

    private suspend fun skipRemainingBackups(
        items: List<BridgeJobItemEntity>,
        fromId: Long,
        message: String,
        localJobId: String,
    ) {
        val rest = items.dropWhile { it.id != fromId }
        val reason = message.ifBlank { "Backups disabled on PC" }
        for (item in rest) {
            dao.updateItemBackupState(item.id, BridgeBackupState.SKIPPED, reason)
        }
        dao.refreshJobCounts(localJobId, clock())
    }

    private suspend fun handleStop(localJobId: String, reason: Int): EngineOutcome {
        val current = dao.getJob(localJobId) ?: return EngineOutcome.CancelledByUser
        if (current.state == BridgeJobState.CANCELLED) return EngineOutcome.CancelledByUser
        if (current.state == BridgeJobState.PAUSED) return EngineOutcome.PausedByUser

        return when (reason) {
            WorkInfo.STOP_REASON_CANCELLED_BY_APP,
            WorkInfo.STOP_REASON_USER -> {
                dao.updateJobState(localJobId, BridgeJobState.PAUSED, null, "Paused", clock())
                EngineOutcome.PausedByUser
            }
            WorkInfo.STOP_REASON_FOREGROUND_SERVICE_TIMEOUT,
            WorkInfo.STOP_REASON_TIMEOUT,
            WorkInfo.STOP_REASON_PREEMPT,
            WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY,
            WorkInfo.STOP_REASON_CONSTRAINT_CHARGING,
            WorkInfo.STOP_REASON_CONSTRAINT_BATTERY_NOT_LOW,
            WorkInfo.STOP_REASON_CONSTRAINT_DEVICE_IDLE,
            WorkInfo.STOP_REASON_CONSTRAINT_STORAGE_NOT_LOW,
            WorkInfo.STOP_REASON_QUOTA,
            WorkInfo.STOP_REASON_BACKGROUND_RESTRICTION,
            WorkInfo.STOP_REASON_APP_STANDBY,
            WorkInfo.STOP_REASON_SYSTEM_PROCESSING,
            WorkInfo.STOP_REASON_ESTIMATED_APP_LAUNCH_TIME_CHANGED -> {
                dao.incrementWorkerRestarts(localJobId, clock())
                EngineOutcome.RetryLater("Stopped by system (reason=$reason)")
            }
            else -> {
                dao.incrementWorkerRestarts(localJobId, clock())
                EngineOutcome.RetryLater("Worker stopped (reason=$reason)")
            }
        }
    }

    private suspend fun checkUserInterrupt(localJobId: String, jobCacheDir: File): EngineOutcome? {
        val snap = dao.getJob(localJobId) ?: return EngineOutcome.Failed("Job removed")
        return when {
            snap.state == BridgeJobState.CANCELLED -> {
                deleteCacheDir(jobCacheDir)
                EngineOutcome.CancelledByUser
            }
            snap.state == BridgeJobState.PAUSED && snap.waitingFor == null -> EngineOutcome.PausedByUser
            else -> null
        }
    }

    private fun deleteCacheDir(dir: File) {
        runCatching {
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    companion object {
        private const val DEFAULT_POLL_INTERVAL_MS = 2_000L
        private const val NOTIFY_THROTTLE_MS = 600L
        private const val MODEL_MISSING_MESSAGE = "No tagging model enabled/installed on PC Seiri."
    }
}
