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
import com.akoshreyu.seiri.bridge.db.BridgeJobChunkEntity
import com.akoshreyu.seiri.bridge.db.BridgeJobEntity
import com.akoshreyu.seiri.bridge.db.BridgeJobItemEntity
import com.akoshreyu.seiri.data.FileSidecarStore
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.NEWEST_FIRST
import com.akoshreyu.seiri.data.SidecarStore
import com.akoshreyu.seiri.tags.SidecarFiles
import java.io.File
import java.util.UUID

sealed interface PlanJobResult {
    data class Planned(val job: BridgeJobEntity) : PlanJobResult
    data class Rejected(val message: String) : PlanJobResult
}

/**
 * Validates and plans a PC tagging job:
 * - Drops videos (counted separately).
 * - Resolves same-stem collisions inside each folder, keeping the newest item and marking others skipped(stem_collision).
 * - Checks parent folder writability and cache free space (>= 500 MB).
 * - Snapshots each sidecar's mtime/size before tagging starts.
 * - Chunks selections > [maxItemsPerChunk] (2,000) into sequential server chunks under one job.
 */
class BridgeJobPlanner(
    private val dao: BridgeDao,
    private val sidecars: SidecarStore = FileSidecarStore,
    private val cacheDirProvider: () -> File,
    private val minFreeCacheBytes: Long = DEFAULT_MIN_FREE_CACHE_BYTES,
    private val maxItemsPerChunk: Int = BridgeContract.MAX_ITEMS_PER_JOB,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun summarize(
        items: List<MediaItem>,
        albumPath: String,
        albumName: String,
    ): BridgeSelectionSummary {
        var videoCount = 0
        var alreadyTagged = 0
        var origBytes = 0L
        val imageIds = ArrayList<Long>(items.size)
        for (item in items) {
            if (item.isVideo) {
                videoCount++
                continue
            }
            imageIds += item.id
            origBytes += item.sizeBytes.coerceAtLeast(0L)
            if (item.hasSidecar || sidecars.stat(item.path).exists) {
                alreadyTagged++
            }
        }
        return BridgeSelectionSummary(
            imageIds = imageIds,
            albumPath = albumPath,
            albumName = albumName,
            skippedVideos = videoCount,
            alreadyTaggedCount = alreadyTagged,
            totalOrigBytes = origBytes,
            estimatedProxyBytes = imageIds.size.toLong() * ProxyEncoder.ESTIMATED_PROXY_BYTES_PER_IMAGE,
        )
    }

    suspend fun planJob(
        items: List<MediaItem>,
        pc: PairedPc,
        albumPath: String,
        albumName: String,
        policy: String,
        wifiOnly: Boolean,
        chargingOnly: Boolean,
        backupEnabled: Boolean = false,
    ): PlanJobResult {
        val cacheDir = cacheDirProvider()
        if (!cacheDir.isDirectory) cacheDir.mkdirs()
        if (cacheDir.usableSpace in 1 until minFreeCacheBytes) {
            return PlanJobResult.Rejected("Need at least 500 MB free cache space to prepare proxy images.")
        }

        val videos = items.count { it.isVideo }
        val images = items.filter { !it.isVideo }
        if (images.isEmpty()) {
            return PlanJobResult.Rejected("No taggable photos in selection.")
        }

        val normalizedPolicy = BridgePolicy.normalize(policy)
        val localJobId = UUID.randomUUID().toString()
        val now = clock()

        // Group by target sidecar path (<parent>/<stem>.seiri.json) to detect same-stem collisions (§8-12).
        val bySidecarPath = LinkedHashMap<String, MutableList<MediaItem>>()
        for (image in images) {
            val sidecarFile = SidecarFiles.fileFor(image.path)
            val key = sidecarFile.absolutePath
            bySidecarPath.getOrPut(key) { ArrayList(1) }.add(image)
        }

        val activeItems = ArrayList<MediaItem>(images.size)
        val preSkippedEntities = ArrayList<BridgeJobItemEntity>()

        for ((_, group) in bySidecarPath) {
            if (group.size == 1) {
                val single = group[0]
                val preSkip = checkEligibility(single)
                if (preSkip != null) {
                    preSkippedEntities += skippedEntity(localJobId, single, preSkip.first, preSkip.second)
                } else {
                    activeItems += single
                }
            } else {
                val sorted = group.sortedWith(NEWEST_FIRST)
                val winner = sorted.first()
                val winnerSkip = checkEligibility(winner)
                if (winnerSkip != null) {
                    preSkippedEntities += skippedEntity(localJobId, winner, winnerSkip.first, winnerSkip.second)
                } else {
                    activeItems += winner
                }
                for (loser in sorted.drop(1)) {
                    preSkippedEntities += skippedEntity(
                        localJobId = localJobId,
                        item = loser,
                        error = "stem_collision",
                        message = "Skipped because ${winner.displayName} shares the same .seiri.json filename",
                    )
                }
            }
        }

        val chunkLimit = maxItemsPerChunk.coerceAtLeast(1)
        val chunkedActive = activeItems.chunked(chunkLimit)
        val chunks = ArrayList<BridgeJobChunkEntity>(chunkedActive.size)
        val itemEntities = ArrayList<BridgeJobItemEntity>(images.size)

        chunkedActive.forEachIndexed { chunkIndex, chunkItems ->
            chunks += BridgeJobChunkEntity(
                chunkId = "$localJobId:$chunkIndex",
                localJobId = localJobId,
                chunkIndex = chunkIndex,
                clientJobId = UUID.randomUUID().toString(),
                state = BridgeJobState.PREPARING,
            )
            for (media in chunkItems) {
                val stat = sidecars.stat(media.path)
                itemEntities += BridgeJobItemEntity(
                    localJobId = localJobId,
                    chunkIndex = chunkIndex,
                    mediaId = media.id,
                    mediaPath = media.path,
                    mimeType = media.mimeType,
                    displayName = media.displayName,
                    origBytes = media.sizeBytes,
                    origModifiedMillis = media.dateModifiedMillis,
                    width = media.width,
                    height = media.height,
                    state = BridgeItemState.DECLARED,
                    sidecarExisted = stat.exists,
                    sidecarMtime = if (stat.exists) stat.mtimeMillis else 0L,
                    sidecarSize = if (stat.exists) stat.sizeBytes else 0L,
                    backupState = if (backupEnabled) BridgeBackupState.PENDING else BridgeBackupState.NONE,
                )
            }
        }
        itemEntities += preSkippedEntities

        val alreadyTagged = activeItems.count { sidecars.stat(it.path).exists }
        val initialState = if (activeItems.isEmpty()) BridgeJobState.COMPLETED_WITH_ERRORS else BridgeJobState.PREPARING
        val job = BridgeJobEntity(
            localJobId = localJobId,
            pcId = pc.bridgeId,
            pcName = pc.name,
            albumPath = albumPath,
            albumName = albumName,
            policy = normalizedPolicy,
            wifiOnly = wifiOnly,
            chargingOnly = chargingOnly,
            state = initialState,
            totalItems = itemEntities.size,
            skippedVideos = videos,
            alreadyTaggedCount = alreadyTagged,
            skippedCount = preSkippedEntities.size,
            backupEnabled = backupEnabled,
            createdAt = now,
            updatedAt = now,
        )
        dao.insertFullJob(job, chunks, itemEntities)
        return PlanJobResult.Planned(job)
    }

    suspend fun planRetryFailed(
        sourceJobId: String,
        repository: MediaRepository,
        pc: PairedPc,
        wifiOnly: Boolean,
        chargingOnly: Boolean,
    ): PlanJobResult {
        val previous = dao.getJob(sourceJobId)
            ?: return PlanJobResult.Rejected("Source job not found.")
        val retryItems = dao.retryableItems(sourceJobId)
        if (retryItems.isEmpty()) {
            return PlanJobResult.Rejected("No failed or conflicted items to retry.")
        }
        val mediaItems = repository.itemsByIds(retryItems.map { it.mediaId })
        if (mediaItems.isEmpty()) {
            return PlanJobResult.Rejected("Original media items are no longer available.")
        }
        return planJob(
            items = mediaItems,
            pc = pc,
            albumPath = previous.albumPath,
            albumName = previous.albumName,
            policy = previous.policy,
            wifiOnly = wifiOnly,
            chargingOnly = chargingOnly,
            backupEnabled = previous.backupEnabled,
        )
    }

    private fun checkEligibility(item: MediaItem): Pair<String, String>? {
        val file = File(item.path)
        if (!file.isFile) {
            return "media_missing" to "Media file is missing on device"
        }
        val parent = file.parentFile
        if (parent == null || !parent.canWrite()) {
            return "unwritable" to "Cannot write .seiri.json beside file in this folder"
        }
        return null
    }

    private fun skippedEntity(
        localJobId: String,
        item: MediaItem,
        error: String,
        message: String,
    ): BridgeJobItemEntity {
        val stat = sidecars.stat(item.path)
        return BridgeJobItemEntity(
            localJobId = localJobId,
            chunkIndex = -1,
            mediaId = item.id,
            mediaPath = item.path,
            mimeType = item.mimeType,
            displayName = item.displayName,
            origBytes = item.sizeBytes,
            origModifiedMillis = item.dateModifiedMillis,
            width = item.width,
            height = item.height,
            state = BridgeItemState.SKIPPED,
            error = error,
            errorMessage = message,
            retryable = false,
            sidecarExisted = stat.exists,
            sidecarMtime = if (stat.exists) stat.mtimeMillis else 0L,
            sidecarSize = if (stat.exists) stat.sizeBytes else 0L,
        )
    }

    companion object {
        const val DEFAULT_MIN_FREE_CACHE_BYTES = 500L * 1024L * 1024L

        fun relativeAlbumPath(albumPath: String): String {
            val normalized = albumPath.replace('\\', '/').trim().trim('/')
            if (normalized.isEmpty()) return ""
            val emulatedPrefix = "storage/emulated/"
            if (normalized.startsWith(emulatedPrefix, ignoreCase = true)) {
                val afterUser = normalized.substring(emulatedPrefix.length)
                val slash = afterUser.indexOf('/')
                if (slash >= 0) return afterUser.substring(slash + 1)
            }
            if (normalized.startsWith("storage/", ignoreCase = true)) {
                val afterStorage = normalized.substring("storage/".length)
                val slash = afterStorage.indexOf('/')
                if (slash >= 0) return afterStorage.substring(slash + 1)
            }
            return normalized
        }
    }
}
