/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.os.Process
import androidx.room.withTransaction
import com.akoshreyu.seiri.data.db.FolderEntity
import com.akoshreyu.seiri.data.db.ItemEntity
import com.akoshreyu.seiri.data.db.ItemFingerprint
import com.akoshreyu.seiri.data.db.ItemTagEntity
import com.akoshreyu.seiri.data.db.LibraryDao
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.data.db.TagEntity
import com.akoshreyu.seiri.tags.ParsedSidecar
import com.akoshreyu.seiri.tags.SidecarParser
import com.akoshreyu.seiri.tags.TagCategory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.yield
import java.io.IOException

class LibraryIndexer(
    private val database: SeiriDatabase,
    private val sidecars: SidecarStore,
    private val gate: suspend (suspend () -> Unit) -> Unit = { block -> block() },
) {
    suspend fun index(
        media: List<ScannedMedia>,
        sync: FolderSync,
        pruneMissing: Boolean = true,
        include: (ScannedMedia) -> Boolean = { true },
        retainMissing: (ItemFingerprint) -> Boolean = { false },
        onBadges: suspend (Map<Long, TagBadge>) -> Unit = {},
        onProgress: suspend (indexed: Int, total: Int, running: Boolean) -> Unit = { _, _, _ -> },
    ) {
        val previousPriority = Process.getThreadPriority(Process.myTid())
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        try {
            indexAtBackground(media, sync, pruneMissing, include, retainMissing, onBadges, onProgress)
        } finally {
            Process.setThreadPriority(previousPriority)
        }
    }

    private suspend fun indexAtBackground(
        media: List<ScannedMedia>,
        sync: FolderSync,
        pruneMissing: Boolean,
        include: (ScannedMedia) -> Boolean,
        retainMissing: (ItemFingerprint) -> Boolean,
        onBadges: suspend (Map<Long, TagBadge>) -> Unit,
        onProgress: suspend (Int, Int, Boolean) -> Unit,
    ) {
        val hidden = sync.hiddenPaths.map(FolderRules::normalizeFolderPath).filter { it.isNotEmpty() }.toSet()
        val visible = ArrayList<ScannedMedia>()
        val trashed = ArrayList<ScannedMedia>()
        for (item in media) {
            if (AlbumGrouping.parentFolderPath(item.path) == null) continue
            if (item.isTrashed) trashed += item
            else if (FolderRules.isPathVisible(item.path, hidden)) visible += item
        }
        val dao = database.library()
        val existing = dao.fingerprints().associateBy { it.id }
        val seen = HashSet<Long>(visible.size + trashed.size)
        val full = ArrayList<ScannedMedia>()
        val meta = ArrayList<ScannedMedia>()
        val keptTrash = ArrayList<ScannedMedia>()
        val newTrash = ArrayList<ScannedMedia>()
        val stats = HashMap<Long, SidecarStat>(visible.size + trashed.size)
        for ((index, item) in visible.withIndex()) {
            seen += item.id
            val stat = sidecars.stat(item.path)
            stats[item.id] = stat
            if (index % 32 == 31) yield()
            val fingerprint = existing[item.id]
            when {
                fingerprint == null || contentChanged(fingerprint, item, stat) -> full += item
                metadataChanged(fingerprint, item) -> meta += item
            }
        }
        for (item in trashed) {
            seen += item.id
            val fingerprint = existing[item.id]
            if (fingerprint == null) {
                // First time we see it: pair whatever sidecar is beside this path.
                stats[item.id] = sidecars.stat(item.path)
                full += item
                newTrash += item
            } else if (trashPlacementChanged(fingerprint, item)) {
                // Already indexed. The sidecar stayed in the original folder, so do not re-read it.
                keptTrash += item
            }
        }
        val removed = if (pruneMissing) {
            existing.values.filter { it.id !in seen && !retainMissing(it) }.map { it.id }
        } else {
            emptyList()
        }
        val folderIds = HashMap<String, Long>()
        gate {
            database.withTransaction {
                removed.chunked(BATCH).forEach { ids ->
                    dao.deleteItemTags(ids)
                    dao.deleteItems(ids)
                }
                meta.forEach { item -> dao.updateMeta(item) }
                keptTrash.forEach { item -> dao.updateTrashPlacement(item) }
                folderIds.putAll(ensureFolders(dao, visible + newTrash, hidden))
            }
        }
        val pendingTotal = full.size
        if (pendingTotal == 0) {
            gate {
                database.withTransaction {
                    refreshFolders(dao, sync, seen)
                    dao.recomputeUsage()
                    dao.deleteUnusedTags()
                }
            }
            onProgress(0, 0, false)
            return
        }
        var indexed = 0
        onProgress(0, pendingTotal, true)
        val tagCache = dao.tagKeys().associate { (it.name to it.category) to it.id }.toMutableMap()
        for (chunk in full.chunked(BATCH)) {
            val batch = chunk.filter(include)
            var live = emptyList<Prepared>()
            if (batch.isNotEmpty()) {
                val prepared = coroutineScope {
                    batch.map { item ->
                        async(sidecarReads) {
                            prepare(item, stats.getValue(item.id))
                        }
                    }.awaitAll()
                }
                gate {
                    live = prepared.filter { include(it.media) }
                    if (live.isNotEmpty()) {
                        database.withTransaction {
                            if (folderIds.isEmpty()) folderIds.putAll(ensureFolders(dao, visible, hidden))
                            writeBatch(dao, live, folderIds, tagCache)
                            dao.refreshFolderStats()
                        }
                    }
                }
            }
            if (live.isNotEmpty()) onBadges(badgesOf(live))
            indexed += chunk.size
            yield()
            onProgress(indexed, pendingTotal, true)
        }
        gate {
            database.withTransaction {
                refreshFolders(dao, sync, seen)
                dao.recomputeUsage()
                dao.deleteUnusedTags()
            }
        }
        onProgress(pendingTotal, pendingTotal, false)
    }

    private fun badgesOf(prepared: List<Prepared>): Map<Long, TagBadge> = prepared.associate { row ->
        row.media.id to TagBadge(
            tagCount = row.parsed?.tagCount ?: 0,
            hasSidecar = row.stat.path != null,
        )
    }

    private fun contentChanged(fingerprint: ItemFingerprint, item: ScannedMedia, stat: SidecarStat): Boolean {
        if (fingerprint.path != item.path) return true
        if (fingerprint.dateModified != item.dateModifiedMillis || fingerprint.size != item.sizeBytes) return true
        val hadSidecar = fingerprint.sidecarPath != null
        if (hadSidecar != stat.exists) return true
        if (stat.exists && (fingerprint.sidecarMtime != stat.mtimeMillis || fingerprint.sidecarSize != stat.sizeBytes)) {
            return true
        }
        return false
    }

    /** Path and media columns only. Sidecar columns and tags stay keyed by the MediaStore id. */
    private fun trashPlacementChanged(fingerprint: ItemFingerprint, item: ScannedMedia): Boolean {
        return fingerprint.path != item.path ||
            fingerprint.name != item.displayName ||
            !fingerprint.isTrashed ||
            fingerprint.isFavorite != item.isFavorite ||
            fingerprint.size != item.sizeBytes ||
            fingerprint.width != item.width ||
            fingerprint.height != item.height ||
            fingerprint.mime != item.mimeType ||
            fingerprint.duration != item.durationMillis ||
            fingerprint.dateTaken != item.dateTakenMillis ||
            fingerprint.dateModified != item.dateModifiedMillis
    }

    private fun metadataChanged(fingerprint: ItemFingerprint, item: ScannedMedia): Boolean {
        return fingerprint.isFavorite != item.isFavorite ||
            fingerprint.isTrashed != item.isTrashed ||
            fingerprint.width != item.width ||
            fingerprint.height != item.height ||
            fingerprint.mime != item.mimeType ||
            fingerprint.name != item.displayName ||
            fingerprint.duration != item.durationMillis ||
            fingerprint.dateTaken != item.dateTakenMillis
    }

    private fun prepare(item: ScannedMedia, stat: SidecarStat): Prepared {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        if (!stat.exists) return Prepared(item, stat, parsed = null)
        return try {
            Prepared(item, stat, SidecarParser.parse(sidecars.read(item.path)))
        } catch (_: IOException) {
            // Leave the sidecar stamp at zero so the next scan tries again.
            Prepared(item, stat.copy(mtimeMillis = 0L, sizeBytes = 0L), parsed = null)
        }
    }

    private suspend fun writeBatch(
        dao: LibraryDao,
        prepared: List<Prepared>,
        folderIds: Map<String, Long>,
        tagCache: MutableMap<Pair<String, String>, Long>,
    ) {
        val ids = prepared.map { it.media.id }
        dao.deleteItemTags(ids)
        val missingKeys = LinkedHashSet<Pair<String, String>>()
        val preparedTags = ArrayList<Pair<Prepared, List<TagRef>>>(prepared.size)
        for (row in prepared) {
            val refs = tagRefs(row.parsed)
            preparedTags += row to refs
            for (ref in refs) {
                val key = ref.name to ref.category
                if (key !in tagCache) missingKeys += key
            }
        }
        if (missingKeys.isNotEmpty()) {
            val missingEntities = missingKeys.map { (name, category) ->
                TagEntity(name = name, displayName = name, category = category, usageCount = 0)
            }
            missingEntities.chunked(BATCH).forEach { chunk ->
                val insertedIds = dao.insertTagsIgnore(chunk)
                for (index in chunk.indices) {
                    val entity = chunk[index]
                    val key = entity.name to entity.category
                    val rowId = insertedIds.getOrNull(index) ?: -1L
                    val resolvedId = if (rowId > 0L) rowId else dao.findTag(entity.name, entity.category)
                    if (resolvedId != null) {
                        tagCache[key] = resolvedId
                    }
                }
            }
        }
        val entities = ArrayList<ItemEntity>(prepared.size)
        val links = ArrayList<ItemTagEntity>()
        for ((row, tags) in preparedTags) {
            val parent = AlbumGrouping.parentFolderPath(row.media.path) ?: continue
            val folderId = folderIds[parent] ?: continue
            val parsed = row.parsed
            val tagCount = parsed?.tagCount ?: 0
            entities += row.media.toEntity(folderId, row.stat, parsed, tagCount)
            for (ref in tags) {
                val tagId = tagCache[ref.name to ref.category]
                    ?: tagId(dao, tagCache, ref.name, ref.category)
                links += ItemTagEntity(itemId = row.media.id, tagId = tagId)
            }
        }
        entities.chunked(UPSERT_ROWS).forEach { dao.upsertItems(it) }
        links.chunked(BATCH).forEach { dao.insertItemTags(it) }
    }

    private fun tagRefs(parsed: ParsedSidecar?): List<TagRef> {
        if (parsed == null) return emptyList()
        val refs = ArrayList<TagRef>(parsed.tagCount + 1)
        val rating = parsed.rating
        if (rating != null) refs += TagRef(rating, TagCategory.RATING)
        for (category in TagCategory.TAG_CATEGORIES) {
            for (tag in parsed.tagsFor(category)) refs += TagRef(tag.name, category)
        }
        return refs
    }

    private suspend fun tagId(
        dao: LibraryDao,
        cache: MutableMap<Pair<String, String>, Long>,
        name: String,
        category: String,
    ): Long {
        val key = name to category
        cache[key]?.let { return it }
        val existing = dao.findTag(name, category)
        if (existing != null) {
            cache[key] = existing
            return existing
        }
        val id = dao.insertTag(
            TagEntity(name = name, displayName = name, category = category, usageCount = 0),
        )
        cache[key] = id
        return id
    }

    private suspend fun ensureFolders(
        dao: LibraryDao,
        visible: List<ScannedMedia>,
        hidden: Set<String>,
    ): Map<String, Long> {
        val paths = LinkedHashSet<String>()
        for (item in visible) {
            val parent = AlbumGrouping.parentFolderPath(item.path) ?: continue
            paths += parent
        }
        paths += hidden
        val existing = dao.allFolders().associateBy { it.path }
        val ids = HashMap<String, Long>(paths.size)
        for (path in paths) {
            val previous = existing[path]
            if (previous != null) {
                ids[path] = previous.id
            } else {
                ids[path] = dao.insertFolder(emptyFolder(path, hidden))
            }
        }
        return ids
    }

    private suspend fun refreshFolders(dao: LibraryDao, sync: FolderSync, seenItemIds: Set<Long>) {
        dao.refreshFolderStats()
        val hidden = sync.hiddenPaths.map(FolderRules::normalizeFolderPath).filter { it.isNotEmpty() }.toSet()
        val pinned = sync.pinnedPaths.map(FolderRules::normalizeFolderPath).filter { it.isNotEmpty() }
        val existing = dao.allFolders().associateBy { it.path }
        val paths = LinkedHashSet<String>()
        paths += existing.keys
        paths += hidden
        val keep = ArrayList<Long>()
        for (path in paths) {
            val previous = existing[path]
            val pinIndex = pinned.indexOf(path)
            val hiddenFolder = path in hidden
            val base = previous ?: emptyFolder(path, hidden)
            val backdropItemId = base.backdropItemId?.takeIf { it in seenItemIds }
            // item_count ignores trashed rows, so trash-all looks empty. Dropping the row would
            // forget columns and backdrop; a later restore inserts a new folder with neither.
            val keepsLayout = base.columns != null || backdropItemId != null
            if (!hiddenFolder && base.itemCount <= 0 && previous != null && !keepsLayout) continue
            if (!hiddenFolder && previous == null) continue
            val entity = base.copy(
                path = path,
                name = path.substringAfterLast('/').ifEmpty { path },
                hidden = hiddenFolder,
                pinned = pinIndex >= 0 && !hiddenFolder,
                pinOrder = if (pinIndex >= 0) pinIndex else 0,
                backdropItemId = backdropItemId,
                itemCount = if (hiddenFolder) 0 else base.itemCount,
                totalSize = if (hiddenFolder) 0L else base.totalSize,
                newestItemId = if (hiddenFolder) null else base.newestItemId,
            )
            val id = if (previous == null) {
                dao.insertFolder(entity)
            } else {
                dao.updateFolder(entity)
                previous.id
            }
            keep += id
        }
        if (keep.isEmpty()) dao.deleteAllFolders() else dao.deleteFoldersExcept(keep)
    }

    private fun emptyFolder(path: String, hidden: Set<String>) = FolderEntity(
        path = path,
        name = path.substringAfterLast('/').ifEmpty { path },
        hidden = path in hidden,
        pinned = false,
        pinOrder = 0,
        backdropItemId = null,
        columns = null,
        itemCount = 0,
        totalSize = 0,
        newestItemId = null,
    )

    private suspend fun LibraryDao.updateTrashPlacement(item: ScannedMedia) {
        updateTrashPlacement(
            id = item.id,
            path = item.path,
            name = item.displayName,
            favorite = item.isFavorite,
            size = item.sizeBytes,
            width = item.width,
            height = item.height,
            mime = item.mimeType,
            type = item.mediaType(),
            dateTaken = item.dateTakenMillis,
            dateModified = item.dateModifiedMillis,
            duration = item.durationMillis,
        )
    }

    private suspend fun LibraryDao.updateMeta(item: ScannedMedia) {
        updateMeta(
            id = item.id,
            name = item.displayName,
            mime = item.mimeType,
            type = item.mediaType(),
            width = item.width,
            height = item.height,
            dateTaken = item.dateTakenMillis,
            duration = item.durationMillis,
            favorite = item.isFavorite,
            trashed = item.isTrashed,
        )
    }

    private fun ScannedMedia.toEntity(
        folderId: Long,
        stat: SidecarStat,
        parsed: ParsedSidecar?,
        tagCount: Int,
    ) = ItemEntity(
        id = id,
        path = path,
        folderId = folderId,
        name = displayName,
        mime = mimeType,
        type = mediaType(),
        size = sizeBytes,
        width = width,
        height = height,
        dateTaken = dateTakenMillis,
        dateModified = dateModifiedMillis,
        duration = durationMillis,
        sidecarPath = stat.path,
        sidecarMtime = stat.mtimeMillis,
        sidecarSize = if (stat.exists) stat.sizeBytes else 0L,
        rating = parsed?.rating,
        tagCount = tagCount,
        isFavorite = isFavorite,
        isTrashed = isTrashed,
    )

    private fun ScannedMedia.mediaType(): String = if (mimeType.startsWith("video/")) "video" else "image"

    private data class Prepared(
        val media: ScannedMedia,
        val stat: SidecarStat,
        val parsed: ParsedSidecar?,
    )

    private data class TagRef(val name: String, val category: String)

    private companion object {
        const val BATCH = 100
        const val UPSERT_ROWS = 40
        const val PARALLEL_READS = 4

        // A private pool at background priority so thumbnail decodes keep the rest of Dispatchers.IO.
        val sidecarReads: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(PARALLEL_READS)
    }
}
