/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import com.akoshreyu.seiri.bridge.db.BridgeDao
import com.akoshreyu.seiri.bridge.db.BridgeJobItemEntity
import com.akoshreyu.seiri.data.FileSidecarStore
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.SidecarBatchResult
import com.akoshreyu.seiri.data.SidecarSaveResult
import com.akoshreyu.seiri.data.SidecarStat
import com.akoshreyu.seiri.data.SidecarStore
import com.akoshreyu.seiri.data.SidecarWrite
import com.akoshreyu.seiri.tags.SidecarDocument
import com.akoshreyu.seiri.tags.SidecarParser
import com.akoshreyu.seiri.tags.SidecarSerializer
import java.io.File
import java.io.IOException
import java.time.Instant

interface SidecarWriteTarget {
    suspend fun freshMediaPath(mediaId: Long): String?
    suspend fun saveSidecarsBatch(writes: List<SidecarWrite>): List<SidecarBatchResult>
}

class RepositorySidecarWriteTarget(
    private val repository: MediaRepository,
) : SidecarWriteTarget {
    override suspend fun freshMediaPath(mediaId: Long): String? =
        repository.freshItem(mediaId)?.path

    override suspend fun saveSidecarsBatch(writes: List<SidecarWrite>): List<SidecarBatchResult> =
        repository.saveSidecarsBatch(writes)
}

data class WriteBackBatchOutcome(
    val written: Int = 0,
    val failed: Int = 0,
    val skippedConflicts: Int = 0,
    val hadConflict: Boolean = false,
)

/**
 * Applies PC tagging results through [SidecarWriteTarget.saveSidecarsBatch] (which delegates to
 * `SidecarEditor.save`), enforcing merge/replace policy and snapshot conflict checks (§7.4).
 */
class SidecarWriteBack(
    private val dao: BridgeDao,
    private val target: SidecarWriteTarget,
    private val sidecars: SidecarStore = FileSidecarStore,
) {
    suspend fun applyResults(
        localJobId: String,
        chunkIndex: Int,
        policy: String,
        results: List<BridgeTagResult>,
    ): WriteBackBatchOutcome {
        if (results.isEmpty()) return WriteBackBatchOutcome()
        var written = 0
        var failed = 0
        var conflicts = 0
        var hadConflict = false

        val pendingWrites = ArrayList<PendingWrite>(results.size)

        for (result in results) {
            val matchingItems = dao.itemsByKey(localJobId, chunkIndex, result.itemKey)
            if (matchingItems.isEmpty()) continue

            if (result.status == "skipped") {
                for (item in matchingItems) {
                    if (isSettled(item.state)) continue
                    dao.updateItemResult(
                        id = item.id,
                        state = BridgeItemState.SKIPPED,
                        error = result.error ?: "skipped",
                        errorMessage = result.message ?: "Skipped on PC",
                        retryable = result.retryable == true,
                        sidecar = null,
                        tagCount = 0,
                        rating = null,
                        modelSig = result.modelSig,
                        seq = result.seq,
                    )
                }
                continue
            }

            if (result.status != "tagged") {
                for (item in matchingItems) {
                    if (isSettled(item.state)) continue
                    dao.updateItemResult(
                        id = item.id,
                        state = BridgeItemState.FAILED,
                        error = result.error ?: "failed",
                        errorMessage = result.message ?: "Tagging failed on PC",
                        retryable = result.retryable == true,
                        sidecar = null,
                        tagCount = 0,
                        rating = null,
                        modelSig = result.modelSig,
                        seq = result.seq,
                    )
                    failed++
                }
                continue
            }

            for (item in matchingItems) {
                if (isSettled(item.state)) continue
                // A missing library row is a deleted photo. Do not fall back to the job path:
                // that writes an orphan .seiri.json when the stamp is gone.
                val resolvedPath = target.freshMediaPath(item.mediaId)
                if (resolvedPath.isNullOrEmpty() || !File(resolvedPath).isFile) {
                    dao.updateItemResult(
                        id = item.id,
                        state = BridgeItemState.SKIPPED,
                        error = "media_missing",
                        errorMessage = "Original media file is no longer on device",
                        retryable = false,
                        sidecar = null,
                        tagCount = 0,
                        rating = null,
                        modelSig = result.modelSig,
                        seq = result.seq,
                    )
                    continue
                }

                val stat = sidecars.stat(resolvedPath)
                if (!matchesSnapshot(item, stat)) {
                    dao.updateItemResult(
                        id = item.id,
                        state = BridgeItemState.SKIPPED,
                        error = "conflict",
                        errorMessage = "Tag file changed externally during job",
                        retryable = true,
                        sidecar = null,
                        tagCount = 0,
                        rating = null,
                        modelSig = result.modelSig,
                        seq = result.seq,
                    )
                    conflicts++
                    hadConflict = true
                    continue
                }

                val textToWrite = try {
                    buildSidecarText(
                        mediaPath = resolvedPath,
                        existingStat = stat,
                        incomingSidecar = result.sidecar.orEmpty(),
                        modelSig = result.modelSig,
                        policy = policy,
                    )
                } catch (_: IOException) {
                    dao.updateItemResult(
                        id = item.id,
                        state = BridgeItemState.FAILED,
                        error = "read_failed",
                        errorMessage = "Could not read existing tag file for merge",
                        retryable = true,
                        sidecar = null,
                        tagCount = 0,
                        rating = null,
                        modelSig = result.modelSig,
                        seq = result.seq,
                    )
                    failed++
                    continue
                }
                if (textToWrite == null) {
                    dao.updateItemResult(
                        id = item.id,
                        state = BridgeItemState.FAILED,
                        error = "invalid_sidecar",
                        errorMessage = "PC returned an invalid .seiri.json payload",
                        retryable = true,
                        sidecar = null,
                        tagCount = 0,
                        rating = null,
                        modelSig = result.modelSig,
                        seq = result.seq,
                    )
                    failed++
                    continue
                }

                pendingWrites += PendingWrite(
                    item = item,
                    mediaPath = resolvedPath,
                    write = SidecarWrite(item.mediaId, resolvedPath, textToWrite),
                    result = result,
                )
            }
        }

        if (pendingWrites.isNotEmpty()) {
            val saveResults = target.saveSidecarsBatch(pendingWrites.map { it.write })
            val byIndex = pendingWrites.zip(saveResults)
            for ((pending, batchResult) in byIndex) {
                when (val save = batchResult.result) {
                    is SidecarSaveResult.Saved -> {
                        dao.updateItemResult(
                            id = pending.item.id,
                            state = BridgeItemState.TAGGED,
                            error = null,
                            errorMessage = null,
                            retryable = false,
                            sidecar = save.text,
                            tagCount = save.parsed.tagCount,
                            rating = save.parsed.rating,
                            modelSig = pending.result.modelSig,
                            seq = pending.result.seq,
                        )
                        written++
                    }
                    is SidecarSaveResult.Conflict -> {
                        // Re-evaluate once per §7.4-4: if the newly reloaded disk file still does not match
                        // the prepare-time snapshot, skip cleanly as conflict instead of overwriting.
                        val currentStat = sidecars.stat(pending.mediaPath)
                        if (matchesSnapshot(pending.item, currentStat)) {
                            val retryRes = target.saveSidecarsBatch(listOf(pending.write)).firstOrNull()?.result
                            if (retryRes is SidecarSaveResult.Saved) {
                                dao.updateItemResult(
                                    id = pending.item.id,
                                    state = BridgeItemState.TAGGED,
                                    error = null,
                                    errorMessage = null,
                                    retryable = false,
                                    sidecar = retryRes.text,
                                    tagCount = retryRes.parsed.tagCount,
                                    rating = retryRes.parsed.rating,
                                    modelSig = pending.result.modelSig,
                                    seq = pending.result.seq,
                                )
                                written++
                                continue
                            }
                        }
                        dao.updateItemResult(
                            id = pending.item.id,
                            state = BridgeItemState.SKIPPED,
                            error = "conflict",
                            errorMessage = "Tag file changed externally; kept existing tags",
                            retryable = true,
                            sidecar = null,
                            tagCount = 0,
                            rating = null,
                            modelSig = pending.result.modelSig,
                            seq = pending.result.seq,
                        )
                        conflicts++
                        hadConflict = true
                    }
                    SidecarSaveResult.Failed -> {
                        dao.updateItemResult(
                            id = pending.item.id,
                            state = BridgeItemState.FAILED,
                            error = "write_failed",
                            errorMessage = "Could not write tag file",
                            retryable = true,
                            sidecar = null,
                            tagCount = 0,
                            rating = null,
                            modelSig = pending.result.modelSig,
                            seq = pending.result.seq,
                        )
                        failed++
                    }
                }
            }
        }

        return WriteBackBatchOutcome(
            written = written,
            failed = failed,
            skippedConflicts = conflicts,
            hadConflict = hadConflict,
        )
    }

    /**
     * Builds the unified `<stem>.seiri.json` document to write back.
     * Under both `merge` and `replace`, existing `manual_tags` (including `manual_tags.rating`),
     * `captions`, and `transcripts` are preserved while top-level model tag maps are refreshed.
     * Returns null when the PC returned invalid non-empty non-JSON content.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun buildSidecarText(
        mediaPath: String,
        existingStat: SidecarStat,
        incomingSidecar: String,
        modelSig: String?,
        policy: String,
    ): String? {
        val incomingParsed = SidecarParser.parseOrNull(incomingSidecar) ?: return null
        val existingDoc = if (existingStat.exists) {
            SidecarParser.parse(sidecars.read(mediaPath)).document
        } else {
            SidecarDocument.EMPTY
        }
        val fallbackModelId = modelSig
            ?.substringBefore('@')
            ?.substringBefore(':')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val merged = existingDoc.applyModelTags(
            incoming = incomingParsed.document,
            fallbackModelId = fallbackModelId,
            fallbackTimestamp = Instant.now().toString(),
        )
        return SidecarSerializer.serialize(merged)
    }

    private fun matchesSnapshot(item: BridgeJobItemEntity, stat: SidecarStat): Boolean {
        if (item.sidecarExisted != stat.exists) return false
        if (!stat.exists) return true
        return item.sidecarMtime == stat.mtimeMillis && item.sidecarSize == stat.sizeBytes
    }

    private fun isSettled(state: String): Boolean =
        state == BridgeItemState.TAGGED || state == BridgeItemState.FAILED || state == BridgeItemState.SKIPPED

    private data class PendingWrite(
        val item: BridgeJobItemEntity,
        val mediaPath: String,
        val write: SidecarWrite,
        val result: BridgeTagResult,
    )
}
