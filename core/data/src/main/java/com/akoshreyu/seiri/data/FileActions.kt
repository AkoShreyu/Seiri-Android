/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.content.IntentSender
import android.os.Environment
import androidx.room.withTransaction
import com.akoshreyu.seiri.data.db.FolderEntity
import com.akoshreyu.seiri.data.db.ItemEntity
import com.akoshreyu.seiri.data.db.ItemTagEntity
import com.akoshreyu.seiri.data.db.LibraryDao
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.tags.SidecarFiles
import java.io.File
import java.io.IOException

data class FileActionError(val name: String, val reason: String)

data class ActionReport(
    val errors: List<FileActionError> = emptyList(),
    val changed: Boolean = false,
    val launch: IntentSender? = null,
    val affected: List<Long> = emptyList(),
    val movedFolders: List<Pair<String, String>> = emptyList(),
)

/** One indexed file after its folder directory has been renamed. */
data class FolderPlacement(
    val previous: ItemEntity,
    val stored: StoredFile,
    val sidecar: SidecarStat,
)

/** Room rows the engine updates. The caller holds the library write lock. */
interface ActionIndex {
    suspend fun item(id: Long): ItemEntity?

    suspend fun reloadSidecar(id: Long, mediaPath: String)

    suspend fun applyRename(previous: ItemEntity, stored: StoredFile, sidecar: SidecarStat)

    suspend fun ensureFolder(path: String): Long

    /** [copying] inserts a new row and copies tags. A move updates the row, or re-keys when the id changes. */
    suspend fun applyRelocate(
        previous: ItemEntity,
        stored: StoredFile,
        sidecar: SidecarStat,
        folderId: Long,
        copying: Boolean,
    )

    suspend fun applyFavorite(row: StoredFile)

    suspend fun applyTrashed(row: StoredFile, sidecarPath: String? = null)

    suspend fun applyDelete(id: Long)

    suspend fun itemsUnder(path: String): List<ItemEntity>

    /**
     * True when another indexed file resolves to [sidecarPath], including a trashed row whose
     * kept stamp is that file. The caller then copies instead of moving, and skips the delete.
     */
    suspend fun sidecarSharedWithOther(exceptId: Long, sidecarPath: String): Boolean

    suspend fun foldersUnder(path: String): List<FolderEntity>

    suspend fun directItemIds(path: String): List<Long>

    suspend fun applyFolderRename(folders: List<FolderEntity>, placements: List<FolderPlacement>)
}

class RoomActionIndex(
    private val database: SeiriDatabase,
    private val editor: SidecarEditor,
) : ActionIndex {
    private val dao: LibraryDao get() = database.library()

    override suspend fun item(id: Long): ItemEntity? = dao.item(id)

    override suspend fun reloadSidecar(id: Long, mediaPath: String) {
        editor.reloadFromDisk(id, mediaPath)
    }

    override suspend fun applyRename(previous: ItemEntity, stored: StoredFile, sidecar: SidecarStat) {
        val updated = previous.copy(
            id = stored.id,
            path = stored.path,
            name = stored.name,
            sidecarPath = sidecar.path,
            sidecarMtime = if (sidecar.exists) sidecar.mtimeMillis else 0L,
            sidecarSize = if (sidecar.exists) sidecar.sizeBytes else 0L,
            isFavorite = stored.favorite,
            isTrashed = stored.trashed,
        )
        database.withTransaction {
            if (stored.id == previous.id) {
                dao.updatePlaced(
                    id = updated.id,
                    path = updated.path,
                    name = updated.name,
                    sidecarPath = updated.sidecarPath,
                    sidecarMtime = updated.sidecarMtime,
                    sidecarSize = updated.sidecarSize,
                )
            } else {
                if (dao.item(stored.id) != null) {
                    throw IOException("Media id ${stored.id} is already in the library")
                }
                dao.upsertItems(listOf(updated))
                dao.moveItemTags(previous.id, stored.id)
                dao.deleteItems(listOf(previous.id))
            }
        }
    }

    override suspend fun ensureFolder(path: String): Long {
        val normalized = FolderRules.normalizeFolderPath(path)
        dao.folderId(normalized)?.let { return it }
        val name = File(normalized).name.ifEmpty { normalized }
        return dao.insertFolder(
            FolderEntity(
                path = normalized,
                name = name,
                hidden = false,
                pinned = false,
                pinOrder = 0,
                backdropItemId = null,
                columns = null,
                itemCount = 0,
                totalSize = 0L,
                newestItemId = null,
            ),
        )
    }

    override suspend fun applyRelocate(
        previous: ItemEntity,
        stored: StoredFile,
        sidecar: SidecarStat,
        folderId: Long,
        copying: Boolean,
    ) {
        val tags = if (copying) dao.itemTagIds(previous.id) else emptyList()
        val updated = previous.copy(
            id = stored.id,
            path = stored.path,
            folderId = folderId,
            name = stored.name,
            sidecarPath = sidecar.path,
            sidecarMtime = if (sidecar.exists) sidecar.mtimeMillis else 0L,
            sidecarSize = if (sidecar.exists) sidecar.sizeBytes else 0L,
            tagCount = if (copying) tags.size else previous.tagCount,
            isFavorite = if (copying) false else previous.isFavorite,
            isTrashed = if (copying) false else previous.isTrashed,
        )
        database.withTransaction {
            if (copying) {
                if (dao.item(stored.id) != null) {
                    throw IOException("Media id ${stored.id} is already in the library")
                }
                dao.upsertItems(listOf(updated))
                if (tags.isNotEmpty()) {
                    dao.insertItemTags(tags.map { ItemTagEntity(stored.id, it) })
                    dao.adjustUsage(tags, 1)
                }
            } else if (stored.id == previous.id) {
                dao.updateMoved(
                    id = updated.id,
                    path = updated.path,
                    name = updated.name,
                    folderId = folderId,
                    sidecarPath = updated.sidecarPath,
                    sidecarMtime = updated.sidecarMtime,
                    sidecarSize = updated.sidecarSize,
                )
            } else {
                if (dao.item(stored.id) != null) {
                    throw IOException("Media id ${stored.id} is already in the library")
                }
                dao.upsertItems(listOf(updated))
                dao.moveItemTags(previous.id, stored.id)
                dao.deleteItems(listOf(previous.id))
            }
        }
    }

    override suspend fun applyFavorite(row: StoredFile) {
        dao.setFavorite(row.id, row.favorite)
    }

    override suspend fun applyTrashed(row: StoredFile, sidecarPath: String?) {
        if (row.trashed) {
            dao.setTrashed(row.id, row.path, row.name, true)
            if (sidecarPath != null) dao.setSidecarPath(row.id, sidecarPath)
            return
        }
        val parent = AlbumGrouping.parentFolderPath(row.path)
        if (parent != null) {
            dao.restorePlacement(row.id, row.path, row.name, ensureFolder(parent))
        } else {
            dao.setTrashed(row.id, row.path, row.name, false)
        }
        // Only reload metadata and reconcile sidecar changes on restore.
        editor.reloadFromDisk(row.id, row.path)
    }

    override suspend fun applyDelete(id: Long) {
        database.withTransaction {
            val tags = dao.itemTagIds(id)
            dao.deleteItemTags(listOf(id))
            if (tags.isNotEmpty()) {
                dao.adjustUsage(tags, -1)
                dao.deleteTagsIfUnused(tags)
            }
            dao.deleteItems(listOf(id))
        }
    }

    override suspend fun itemsUnder(path: String): List<ItemEntity> {
        val folder = FolderRules.normalizeFolderPath(path)
        return dao.itemsUnder(FolderRules.likePrefix(folder))
    }

    override suspend fun sidecarSharedWithOther(exceptId: Long, sidecarPath: String): Boolean {
        val file = File(sidecarPath)
        val key = file.invariantSeparatorsPath
        val absolute = file.absolutePath.replace('\\', '/')
        if (dao.otherSharingSidecar(exceptId, key, absolute) != null) return true
        val parent = FileActions.parentOf(key) ?: return false
        val like = FolderRules.likePrefix(FolderRules.normalizeFolderPath(parent))
        for (other in dao.itemsUnder(like)) {
            if (other.id == exceptId) continue
            val resolved = File(
                SidecarFiles.fileFor(SidecarFiles.originalMediaPath(other.path, other.sidecarPath)).path,
            ).invariantSeparatorsPath
            if (resolved == key || resolved == absolute) return true
        }
        return false
    }

    override suspend fun foldersUnder(path: String): List<FolderEntity> {
        val folder = FolderRules.normalizeFolderPath(path)
        return dao.foldersUnder(folder, FolderRules.likePrefix(folder))
    }

    override suspend fun directItemIds(path: String): List<Long> {
        val like = FolderRules.likePrefix(FolderRules.normalizeFolderPath(path))
        return dao.directItemIds(like, "$like/%")
    }

    override suspend fun applyFolderRename(folders: List<FolderEntity>, placements: List<FolderPlacement>) {
        database.withTransaction {
            for (folder in folders) dao.updateFolder(folder)
            for (place in placements) {
                val previous = place.previous
                val stored = place.stored
                val sidecar = place.sidecar
                val updated = previous.copy(
                    id = stored.id,
                    path = stored.path,
                    name = stored.name,
                    sidecarPath = sidecar.path,
                    sidecarMtime = if (sidecar.exists) sidecar.mtimeMillis else 0L,
                    sidecarSize = if (sidecar.exists) sidecar.sizeBytes else 0L,
                    isFavorite = previous.isFavorite,
                    isTrashed = previous.isTrashed,
                )
                if (stored.id == previous.id) {
                    dao.updateMoved(
                        id = updated.id,
                        path = updated.path,
                        name = updated.name,
                        folderId = updated.folderId,
                        sidecarPath = updated.sidecarPath,
                        sidecarMtime = updated.sidecarMtime,
                        sidecarSize = updated.sidecarSize,
                    )
                } else {
                    if (dao.item(stored.id) != null) {
                        throw IOException("Media id ${stored.id} is already in the library")
                    }
                    dao.upsertItems(listOf(updated))
                    dao.moveItemTags(previous.id, stored.id)
                    dao.deleteItems(listOf(previous.id))
                }
            }
        }
    }
}

/**
 * Rename, move, copy, favourite, trash, restore, and permanent delete for one pair at a time.
 * A failure is recorded and the next id still runs. [moveAll] stops before the next id when [stop] is set.
 */
class FileActions(
    private val index: ActionIndex,
    private val files: PairIo,
    private val media: MediaPort,
) {
    suspend fun rename(id: Long, baseName: String): ActionReport {
        val item = index.item(id) ?: return missing(id)
        val clean = baseName.trim()
        if (clean.isEmpty() || clean == "." || clean == ".." || '/' in clean || '\\' in clean) {
            return ActionReport(listOf(FileActionError(item.name, EMPTY_NAME)))
        }
        val extension = extensionOf(item.name)
        val newName = if (extension.isEmpty()) clean else "$clean.$extension"
        if (newName == item.name) return ActionReport()
        val parent = parentOf(item.path) ?: return ActionReport(listOf(FileActionError(item.name, NO_FOLDER)))
        val newPath = "$parent/$newName"
        val oldSide = SidecarFiles.fileFor(item.path).path
        val newSide = SidecarFiles.fileFor(newPath).path
        if (files.exists(newPath) || (newSide != oldSide && files.exists(newSide))) {
            return ActionReport(listOf(FileActionError(item.name, COLLISION)))
        }
        val before = files.sidecarStat(item.path)
        if (!stampMatches(item, before)) {
            index.reloadSidecar(item.id, item.path)
            return ActionReport(listOf(FileActionError(item.name, OUTSIDE)), changed = true, affected = listOf(item.id))
        }
        val hadSidecar = before.exists
        val viaStore = media.tryRename(item.id, newName)
        var mediaId = item.id
        var mediaPath = item.path
        var usedStore = false
        if (viaStore != null) {
            usedStore = true
            mediaId = viaStore.id
            mediaPath = viaStore.path
        } else {
            try {
                files.rename(item.path, newPath)
            } catch (_: IOException) {
                return ActionReport(listOf(FileActionError(item.name, MEDIA_RENAME)))
            }
            val scanned = media.scan(newPath)
            if (scanned == null) {
                restoreFile(newPath, item.path)
                return ActionReport(listOf(FileActionError(item.name, MEDIA_RENAME)))
            }
            mediaId = scanned.id
            mediaPath = scanned.path
        }
        val sideTarget = SidecarFiles.fileFor(mediaPath).path
        val sideMoved = hadSidecar && oldSide != sideTarget
        // A sibling that still resolves to this sidecar keeps the original file.
        val sideShared = sideMoved && sidecarSharedWithOther(item)
        if (sideMoved) {
            try {
                if (sideShared) files.copy(oldSide, sideTarget) else files.rename(oldSide, sideTarget)
            } catch (_: IOException) {
                if (sideShared) discard(sideTarget)
                rollbackMedia(usedStore, mediaId, item, mediaPath)
                return ActionReport(listOf(FileActionError(item.name, SIDECAR_ROLLBACK)))
            }
        }
        val stored = StoredFile(
            id = mediaId,
            path = mediaPath,
            name = File(mediaPath).name,
            favorite = viaStore?.favorite ?: item.isFavorite,
            trashed = viaStore?.trashed ?: item.isTrashed,
        )
        val after = files.sidecarStat(mediaPath)
        try {
            index.applyRename(item, stored, after)
        } catch (_: Exception) {
            if (sideMoved) {
                if (sideShared) discard(sideTarget) else restoreFile(sideTarget, oldSide)
            }
            rollbackMedia(usedStore, mediaId, item, mediaPath)
            return ActionReport(listOf(FileActionError(item.name, ROOM_ROLLBACK)))
        }
        return ActionReport(changed = true, affected = listOf(item.id, mediaId).distinct())
    }

    /** Moves each id. [stop] is checked before a file starts. A half-finished pair is rolled back inside [move]. */
    suspend fun moveAll(ids: List<Long>, destination: String, stop: () -> Boolean = { false }): ActionReport =
        runEach(ids, destination, stop, ::move)

    suspend fun move(id: Long, destination: String): ActionReport = relocate(id, destination, copying = false)

    suspend fun copy(id: Long, destination: String): ActionReport = relocate(id, destination, copying = true)

    fun cleanTemps(directory: String) {
        files.deleteTemps(directory)
    }

    /**
     * Renames the album directory only after every indexed pair can move.
     * A failure puts the directory name back. Nested folders move with it.
     */
    suspend fun renameFolder(path: String, newName: String): ActionReport {
        val folder = FolderRules.normalizeFolderPath(path)
        val label = File(folder).name
        val clean = newName.trim()
        if (clean.isEmpty() || clean == "." || clean == ".." || '/' in clean || '\\' in clean) {
            return ActionReport(listOf(FileActionError(label, EMPTY_NAME)))
        }
        val parent = parentOf(folder) ?: return ActionReport(listOf(FileActionError(label, NO_FOLDER)))
        val dest = FolderRules.normalizeFolderPath("$parent/$clean")
        if (dest == folder) return ActionReport()
        val caseOnly = dest.equals(folder, ignoreCase = true)
        if (caseOnly) {
            if (files.exists(dest) && !files.sameFile(folder, dest)) {
                return ActionReport(listOf(FileActionError(clean, COLLISION)))
            }
        } else if (files.exists(dest)) {
            return ActionReport(listOf(FileActionError(clean, COLLISION)))
        }
        val items = index.itemsUnder(folder)
        val errors = ArrayList<FileActionError>()
        val reloaded = ArrayList<Long>()
        for (item in items) {
            if (item.isTrashed) {
                errors += FileActionError(item.name, TRASHED)
                continue
            }
            val before = files.sidecarStat(item.path)
            if (!stampMatches(item, before)) {
                index.reloadSidecar(item.id, item.path)
                reloaded += item.id
                errors += FileActionError(item.name, OUTSIDE)
            }
        }
        if (errors.isNotEmpty()) {
            return ActionReport(errors, changed = reloaded.isNotEmpty(), affected = reloaded)
        }
        try {
            relocateDirectory(folder, dest)
        } catch (_: IOException) {
            return ActionReport(listOf(FileActionError(clean, MEDIA_MOVE)))
        }
        val placements = ArrayList<FolderPlacement>(items.size)
        for (item in items) {
            val newPath = FolderRules.rewriteRoot(item.path, folder, dest)
            val scanned = media.scan(newPath)
            if (scanned == null) {
                restoreDirectory(dest, folder)
                return ActionReport(listOf(FileActionError(item.name, MEDIA_MOVE)))
            }
            placements += FolderPlacement(
                previous = item,
                stored = StoredFile(
                    id = scanned.id,
                    path = newPath,
                    name = File(newPath).name,
                    favorite = item.isFavorite,
                    trashed = item.isTrashed,
                ),
                sidecar = files.sidecarStat(newPath),
            )
        }
        val folders = index.foldersUnder(folder).map { row ->
            val rowPath = FolderRules.normalizeFolderPath(row.path)
            if (rowPath == folder) {
                row.copy(path = dest, name = clean)
            } else {
                row.copy(path = FolderRules.rewriteRoot(row.path, folder, dest))
            }
        }
        try {
            index.applyFolderRename(folders, placements)
        } catch (error: Exception) {
            restoreDirectory(dest, folder)
            if (error is kotlinx.coroutines.CancellationException) throw error
            return ActionReport(listOf(FileActionError(clean, ROOM_ROLLBACK)))
        }
        val affected = placements.flatMap { listOf(it.previous.id, it.stored.id) }.distinct()
        return ActionReport(changed = true, affected = affected, movedFolders = listOf(folder to dest))
    }

    /** Trashes each album's own files. Directories stay. Nested albums are separate. */
    suspend fun trashFolders(paths: Collection<String>): ActionReport {
        val ids = paths.flatMap { path -> index.directItemIds(path) }.distinct()
        if (ids.isEmpty()) {
            val label = paths.singleOrNull()
                ?.let { File(FolderRules.normalizeFolderPath(it)).name }
                .orEmpty()
            return ActionReport(listOf(FileActionError(label, EMPTY_FOLDER)))
        }
        return trash(ids, true)
    }

    private fun restoreDirectory(from: String, to: String) {
        if (from == to || !files.exists(from)) return
        try {
            relocateDirectory(from, to)
        } catch (_: IOException) {
            // The original error is the one the user sees.
        }
    }

    /**
     * A case-only rename goes through a temporary sibling. On case-insensitive storage the
     * destination already exists (it is this directory), so a direct move is refused, and a
     * direct move back would not restore the original casing either.
     */
    private fun relocateDirectory(from: String, to: String) {
        if (from == to) return
        if (!from.equals(to, ignoreCase = true)) {
            files.moveDirectory(from, to)
            return
        }
        val parent = parentOf(from) ?: throw IOException("No folder for $from")
        val temp = temporarySibling(parent)
        files.moveDirectory(from, temp)
        try {
            files.moveDirectory(temp, to)
        } catch (error: IOException) {
            try {
                files.moveDirectory(temp, from)
            } catch (_: IOException) {
                // The reported error is the failed rename. The temporary directory is where it stopped.
            }
            throw error
        }
    }

    private fun temporarySibling(parent: String): String {
        var n = 0
        while (n < 100) {
            val path = FolderRules.normalizeFolderPath("$parent/.seiri-rename-$n")
            if (!files.exists(path)) return path
            n += 1
        }
        throw IOException("No temporary name in $parent")
    }

    private suspend fun runEach(
        ids: List<Long>,
        destination: String,
        stop: () -> Boolean,
        one: suspend (Long, String) -> ActionReport,
    ): ActionReport {
        val errors = ArrayList<FileActionError>()
        val affected = ArrayList<Long>()
        var changed = false
        for (id in ids) {
            if (stop()) break
            val report = one(id, destination)
            errors += report.errors
            affected += report.affected
            changed = changed || report.changed
        }
        return ActionReport(errors, changed = changed, affected = affected.distinct())
    }

    private suspend fun relocate(id: Long, destination: String, copying: Boolean): ActionReport {
        val ready = prepare(id, destination, copying)
        if (ready is Prepared.Stop) return ready.report
        val place = (ready as Prepared.Go).place
        val item = place.item
        var mediaId = item.id
        var mediaPath = place.destPath
        var usedStore = false
        if (copying) {
            try {
                files.copy(item.path, place.destPath)
            } catch (_: IOException) {
                val reason = if (files.exists(place.destPath)) COLLISION else MEDIA_COPY
                return ActionReport(listOf(FileActionError(item.name, reason)))
            }
            val scanned = media.scan(place.destPath)
            if (scanned == null || scanned.id == item.id) {
                discard(place.destPath)
                return ActionReport(listOf(FileActionError(item.name, MEDIA_COPY)))
            }
            mediaId = scanned.id
            mediaPath = place.destPath
        } else {
            val relative = relativePathOf(place.destination)
            val viaStore = if (relative == null) null else media.tryMove(item.id, item.name, relative)
            if (viaStore != null && folderOf(viaStore.path) == place.destination && files.exists(viaStore.path)) {
                usedStore = true
                mediaId = viaStore.id
                mediaPath = viaStore.path
            } else {
                if (viaStore != null && viaStore.path != item.path) rollbackStore(viaStore, item)
                try {
                    files.rename(item.path, place.destPath)
                } catch (_: IOException) {
                    val reason = if (files.exists(place.destPath)) COLLISION else MEDIA_MOVE
                    return ActionReport(listOf(FileActionError(item.name, reason)))
                }
                val scanned = media.scan(place.destPath)
                if (scanned == null) {
                    restoreFile(place.destPath, item.path)
                    return ActionReport(listOf(FileActionError(item.name, MEDIA_MOVE)))
                }
                mediaId = scanned.id
                mediaPath = place.destPath
            }
        }
        val sideTarget = SidecarFiles.fileFor(mediaPath).path
        val sideMoved = place.hadSidecar && place.oldSide != sideTarget
        // The destination already holds this same sidecar (the other half of a pair moved first).
        val sideAlready = sideMoved && files.exists(sideTarget)
        val sideShared = sideMoved && !copying && sidecarSharedWithOther(item)
        val sideCopied = sideMoved && !sideAlready && (copying || sideShared)
        if (sideMoved && !sideAlready) {
            try {
                if (sideCopied) files.copy(place.oldSide, sideTarget) else files.rename(place.oldSide, sideTarget)
            } catch (_: IOException) {
                if (sideCopied) discard(sideTarget)
                if (copying) discard(mediaPath) else rollbackMoved(usedStore, mediaId, item, mediaPath)
                val reason = if (copying) SIDECAR_COPY else SIDECAR_ROLLBACK
                return ActionReport(listOf(FileActionError(item.name, reason)))
            }
        }
        val stored = StoredFile(
            id = mediaId,
            path = mediaPath,
            name = File(mediaPath).name,
            favorite = if (copying) false else item.isFavorite,
            trashed = item.isTrashed,
        )
        val after = files.sidecarStat(mediaPath)
        val folderId = try {
            index.ensureFolder(place.destination)
        } catch (error: Exception) {
            undoPair(copying, usedStore, mediaId, item, mediaPath, sideMoved && !sideAlready, sideCopied, sideTarget, place.oldSide)
            if (error is kotlinx.coroutines.CancellationException) throw error
            return ActionReport(listOf(FileActionError(item.name, if (copying) ROOM_COPY else ROOM_ROLLBACK)))
        }
        try {
            index.applyRelocate(item, stored, after, folderId, copying)
        } catch (error: Exception) {
            undoPair(copying, usedStore, mediaId, item, mediaPath, sideMoved && !sideAlready, sideCopied, sideTarget, place.oldSide)
            if (error is kotlinx.coroutines.CancellationException) throw error
            return ActionReport(listOf(FileActionError(item.name, if (copying) ROOM_COPY else ROOM_ROLLBACK)))
        }
        if (!copying && sideAlready && !sideShared) {
            try {
                files.delete(place.oldSide)
            } catch (_: IOException) {
                return ActionReport(
                    listOf(FileActionError(item.name, SIDECAR_LEFT)),
                    changed = true,
                    affected = listOf(item.id, mediaId).distinct(),
                )
            }
        }
        return ActionReport(changed = true, affected = listOf(item.id, mediaId).distinct())
    }

    private suspend fun prepare(id: Long, destination: String, copying: Boolean): Prepared {
        val item = index.item(id) ?: return Prepared.Stop(missing(id))
        if (item.isTrashed) return Prepared.Stop(ActionReport(listOf(FileActionError(item.name, TRASHED))))
        val destNorm = FolderRules.normalizeFolderPath(destination)
        if (destNorm.isEmpty()) return Prepared.Stop(ActionReport(listOf(FileActionError(item.name, NO_FOLDER))))
        val parent = folderOf(item.path)
            ?: return Prepared.Stop(ActionReport(listOf(FileActionError(item.name, NO_FOLDER))))
        if (parent == destNorm) return Prepared.Stop(ActionReport(listOf(FileActionError(item.name, SAME_FOLDER))))
        val destPath = "$destNorm/${item.name}"
        val oldSide = SidecarFiles.fileFor(item.path).path
        val newSide = SidecarFiles.fileFor(destPath).path
        if (files.exists(destPath) || (files.exists(newSide) && (copying || !sameSidecarFile(oldSide, newSide)))) {
            return Prepared.Stop(ActionReport(listOf(FileActionError(item.name, COLLISION))))
        }
        val before = files.sidecarStat(item.path)
        if (!stampMatches(item, before)) {
            index.reloadSidecar(item.id, item.path)
            return Prepared.Stop(
                ActionReport(listOf(FileActionError(item.name, OUTSIDE)), changed = true, affected = listOf(item.id)),
            )
        }
        return Prepared.Go(Place(item, destNorm, destPath, before.exists, oldSide))
    }

    private fun undoPair(
        copying: Boolean,
        usedStore: Boolean,
        mediaId: Long,
        item: ItemEntity,
        mediaPath: String,
        sideMoved: Boolean,
        sideCopied: Boolean,
        sideTarget: String,
        oldSide: String,
    ) {
        if (sideMoved) {
            if (copying || sideCopied) discard(sideTarget) else restoreFile(sideTarget, oldSide)
        }
        if (copying) discard(mediaPath) else rollbackMoved(usedStore, mediaId, item, mediaPath)
    }

    private fun rollbackMoved(usedStore: Boolean, mediaId: Long, item: ItemEntity, mediaPath: String) {
        if (!usedStore) {
            restoreFile(mediaPath, item.path)
            return
        }
        val current = StoredFile(mediaId, mediaPath, File(mediaPath).name, item.isFavorite, item.isTrashed)
        rollbackStore(current, item)
    }

    private fun rollbackStore(current: StoredFile, item: ItemEntity) {
        val parent = parentOf(item.path) ?: return
        val relative = relativePathOf(parent)
        val back = if (relative == null) null else media.tryMove(current.id, item.name, relative)
        if (back == null || folderOf(back.path) != FolderRules.normalizeFolderPath(parent)) {
            restoreFile(current.path, item.path)
        }
    }

    private fun discard(path: String) {
        if (!files.exists(path)) return
        try {
            files.delete(path)
        } catch (_: IOException) {
            // The reported error is the one the user sees.
        }
    }

    private fun folderOf(path: String): String? = parentOf(path)?.let(FolderRules::normalizeFolderPath)

    private data class Place(
        val item: ItemEntity,
        val destination: String,
        val destPath: String,
        val hadSidecar: Boolean,
        val oldSide: String,
    )

    private sealed interface Prepared {
        data class Go(val place: Place) : Prepared
        data class Stop(val report: ActionReport) : Prepared
    }

    suspend fun favorite(ids: List<Long>, value: Boolean): ActionReport {
        val known = knownItems(ids)
        if (known.items.isEmpty()) return ActionReport(known.errors)
        return when (val step = media.favorite(known.items, value)) {
            is MediaStep.Launch -> ActionReport(known.errors, launch = step.sender, affected = known.ids)
            is MediaStep.Failed -> ActionReport(known.errors + FileActionError("", step.message))
            is MediaStep.Applied -> writeFavorites(step.rows, known.errors, known.ids)
        }
    }

    suspend fun finishFavorite(ids: List<Long>): ActionReport {
        val rows = ArrayList<StoredFile>()
        val errors = ArrayList<FileActionError>()
        for (id in ids) {
            val row = media.snapshot(id)
            if (row == null) errors += FileActionError(id.toString(), MISSING) else rows += row
        }
        return writeFavorites(rows, errors, ids)
    }

    suspend fun trash(ids: List<Long>, trashed: Boolean): ActionReport {
        val known = knownItems(ids)
        if (known.items.isEmpty()) return ActionReport(known.errors)
        return when (val step = media.trash(known.items, trashed)) {
            is MediaStep.Launch -> ActionReport(known.errors, launch = step.sender, affected = known.ids)
            is MediaStep.Failed -> ActionReport(known.errors + FileActionError("", step.message))
            is MediaStep.Applied -> writeTrashed(step.rows, known.errors, known.ids)
        }
    }

    suspend fun finishTrash(ids: List<Long>): ActionReport {
        val rows = ArrayList<StoredFile>()
        val errors = ArrayList<FileActionError>()
        for (id in ids) {
            val row = media.snapshot(id)
            if (row == null) errors += FileActionError(id.toString(), MISSING) else rows += row
        }
        return writeTrashed(rows, errors, ids)
    }

    suspend fun delete(ids: List<Long>): ActionReport {
        val errors = ArrayList<FileActionError>()
        val allowed = ArrayList<MediaRef>()
        for (id in ids) {
            val item = index.item(id)
            if (item != null) {
                allowed += MediaRef(item.id, item.mime)
                continue
            }
            val row = media.snapshot(id)
            if (row == null) {
                errors += FileActionError(id.toString(), MISSING)
                continue
            }
            allowed += MediaRef(row.id, row.mime)
        }
        if (allowed.isEmpty()) {
            return ActionReport(errors)
        }
        val allowedIds = allowed.map { it.id }
        return when (val step = media.delete(allowed)) {
            is MediaStep.Launch -> ActionReport(errors, launch = step.sender, affected = allowedIds)
            is MediaStep.Failed -> ActionReport(errors + FileActionError("", step.message))
            is MediaStep.Applied -> removeDeleted(allowedIds, errors)
        }
    }

    suspend fun finishDelete(ids: List<Long>): ActionReport {
        val deleted = ArrayList<Long>()
        val errors = ArrayList<FileActionError>()
        for (id in ids) {
            val remaining = media.snapshot(id)
            if (remaining != null) {
                errors += FileActionError(remaining.name, DELETE_REJECTED)
            } else {
                deleted += id
            }
        }
        return removeDeleted(deleted, errors)
    }

    private suspend fun writeFavorites(
        rows: List<StoredFile>,
        errors: List<FileActionError>,
        requested: List<Long>,
    ): ActionReport {
        val found = rows.map { it.id }.toSet()
        val extra = requested.filter { it !in found }.map { FileActionError(it.toString(), MISSING) }
        for (row in rows) {
            if (index.item(row.id) == null) continue
            index.applyFavorite(row)
        }
        return ActionReport(errors + extra, changed = rows.isNotEmpty(), affected = rows.map { it.id })
    }

    private suspend fun writeTrashed(
        rows: List<StoredFile>,
        errors: List<FileActionError>,
        requested: List<Long>,
    ): ActionReport {
        val found = rows.map { it.id }.toSet()
        val extra = requested.filter { it !in found }.map { FileActionError(it.toString(), MISSING) }
        for (row in rows) {
            val item = index.item(row.id)
            if (item == null) continue
            val nextSidecar = moveSidecarForTrashState(item, row)
            index.applyTrashed(row, nextSidecar)
        }
        return ActionReport(errors + extra, changed = rows.isNotEmpty(), affected = rows.map { it.id })
    }

    private suspend fun moveSidecarForTrashState(item: ItemEntity, row: StoredFile): String? {
        if (row.trashed) {
            val sourcePath = item.sidecarPath?.takeIf { files.exists(it) }
                ?: SidecarFiles.fileFor(sidecarMediaPath(item)).path.takeIf { files.exists(it) }
                ?: return item.sidecarPath
            if (index.sidecarSharedWithOther(item.id, sourcePath)) return item.sidecarPath
            val targetPath = SidecarFiles.trashedFileFor(row.path).path
            if (files.sameFile(sourcePath, targetPath) || SidecarFiles.inTrashStorage(row.path)) return sourcePath
            if (File(sourcePath).invariantSeparatorsPath == File(targetPath).invariantSeparatorsPath) return sourcePath
            return try {
                if (files.exists(targetPath)) files.delete(targetPath)
                files.rename(sourcePath, targetPath)
                targetPath
            } catch (_: IOException) {
                sourcePath
            }
        }
        // Restoring: move any trashed sidecar back to <stem>.seiri.json beside the restored media file.
        val restoredTarget = SidecarFiles.fileFor(row.path).path
        val restoredKey = File(restoredTarget).invariantSeparatorsPath
        val candidates = listOfNotNull(
            item.sidecarPath?.takeIf { File(it).invariantSeparatorsPath != restoredKey && files.exists(it) },
            SidecarFiles.trashedFileFor(item.path).path.takeIf { File(it).invariantSeparatorsPath != restoredKey && files.exists(it) },
        ).distinctBy { File(it).invariantSeparatorsPath }
        val trashedSidecar = candidates.firstOrNull() ?: return if (files.exists(restoredTarget)) restoredTarget else null
        if (index.sidecarSharedWithOther(item.id, trashedSidecar)) return restoredTarget
        return try {
            if (!files.exists(restoredTarget)) {
                files.rename(trashedSidecar, restoredTarget)
            }
            restoredTarget
        } catch (_: IOException) {
            trashedSidecar
        }
    }

    private suspend fun removeDeleted(ids: List<Long>, errors: ArrayList<FileActionError>): ActionReport {
        for (id in ids) {
            val item = index.item(id) ?: continue
            val sidecarPaths = LinkedHashSet<String>()
            val normalStat = files.sidecarStat(sidecarMediaPath(item))
            if (normalStat.exists && normalStat.path != null) sidecarPaths += normalStat.path
            item.sidecarPath?.takeIf { it.isNotEmpty() && files.exists(it) }?.let { sidecarPaths += it }
            val trashedPath = SidecarFiles.trashedFileFor(item.path).path
            if (files.exists(trashedPath)) sidecarPaths += trashedPath
            for (path in sidecarPaths) {
                if (index.sidecarSharedWithOther(item.id, path)) continue
                try {
                    files.delete(path)
                } catch (_: IOException) {
                    errors += FileActionError(item.name, SIDECAR_LEFT)
                }
            }
            index.applyDelete(id)
        }
        return ActionReport(errors, changed = ids.isNotEmpty(), affected = ids)
    }

    private suspend fun knownItems(ids: List<Long>): Known {
        val errors = ArrayList<FileActionError>()
        val kept = ArrayList<MediaRef>()
        for (id in ids) {
            val item = index.item(id)
            if (item != null) {
                kept += MediaRef(item.id, item.mime)
                continue
            }
            val row = media.snapshot(id)
            if (row == null) errors += FileActionError(id.toString(), MISSING)
            else kept += MediaRef(row.id, row.mime)
        }
        return Known(kept, errors)
    }

    /** Sidecar stays under the original file name, including after a MediaStore trash rename. */
    private fun sidecarMediaPath(item: ItemEntity): String =
        SidecarFiles.originalMediaPath(item.path, item.sidecarPath)

    /** Another indexed file in this folder, or a trashed row, still resolves to this item's sidecar. */
    private suspend fun sidecarSharedWithOther(item: ItemEntity): Boolean =
        index.sidecarSharedWithOther(item.id, SidecarFiles.fileFor(sidecarMediaPath(item)).path)

    /** True when both paths are the same sidecar bytes, so a move can adopt the destination file. */
    private fun sameSidecarFile(left: String, right: String): Boolean {
        if (!files.exists(left) || !files.exists(right)) return false
        val source = File(left)
        val destination = File(right)
        if (!source.isFile || !destination.isFile || source.length() != destination.length()) return false
        return source.readBytes().contentEquals(destination.readBytes())
    }

    private fun stampMatches(item: ItemEntity, stat: SidecarStat): Boolean = sidecarMatchesIndex(
        indexedPath = item.sidecarPath,
        indexedMtime = item.sidecarMtime,
        indexedSize = item.sidecarSize,
        stat = stat,
    )

    private fun rollbackMedia(usedStore: Boolean, mediaId: Long, item: ItemEntity, mediaPath: String) {
        if (usedStore) {
            val back = media.tryRename(mediaId, item.name)
            if (back == null) restoreFile(mediaPath, item.path)
        } else {
            restoreFile(mediaPath, item.path)
        }
    }

    private fun restoreFile(from: String, to: String) {
        if (from == to || !files.exists(from)) return
        try {
            files.rename(from, to)
        } catch (_: IOException) {
            // The original error is the one the user sees. A failed rollback leaves the pair where it stopped.
        }
    }

    private fun missing(id: Long) = ActionReport(listOf(FileActionError(id.toString(), MISSING)))

    private data class Known(val items: List<MediaRef>, val errors: List<FileActionError>) {
        val ids: List<Long> get() = items.map { it.id }
    }

    companion object {
        const val EMPTY_NAME = "The name is empty."
        const val COLLISION = "That name is already used."
        const val OUTSIDE = "The tag file changed outside Seiri."
        const val SIDECAR_ROLLBACK = "The tag file could not be moved, so the photo was put back."
        const val ROOM_ROLLBACK = "The library could not be updated, so the files were put back."
        const val MEDIA_RENAME = "The photo could not be renamed."
        const val NO_FOLDER = "The folder for this photo is missing."
        const val MISSING = "This item is no longer in the library."
        const val DELETE_REJECTED = "The media store did not delete this item."
        const val ACTION_CANCELLED = "Action was cancelled or denied."
        const val SIDECAR_LEFT = "The photo was removed, but the tag file is still there."
        const val SAME_FOLDER = "That photo is already in this folder."
        const val TRASHED = "Trashed photos stay in Trash."
        const val MEDIA_MOVE = "The photo could not be moved."
        const val MEDIA_COPY = "The photo could not be copied."
        const val SIDECAR_COPY = "The tag file could not be copied, so the copy was removed."
        const val ROOM_COPY = "The library could not be updated, so the copy was removed."
        const val EMPTY_FOLDER = "This album has no files."

        /** `Pictures/Album/` under the primary volume, or null when the folder is not on shared storage. */
        fun relativePathOf(folder: String): String? {
            val absolute = File(folder).absolutePath.replace('\\', '/').trimEnd('/')
            val storage = Environment.getExternalStorageDirectory()?.absolutePath?.replace('\\', '/')?.trimEnd('/')
            val relative = when {
                !storage.isNullOrEmpty() && absolute.startsWith("$storage/") -> absolute.removePrefix("$storage/")
                absolute.startsWith("/storage/") -> {
                    val rest = absolute.removePrefix("/storage/")
                    val slash = rest.indexOf('/')
                    if (slash <= 0) return null
                    rest.substring(slash + 1)
                }
                else -> return null
            }
            if (relative.isEmpty()) return null
            return relative.trimEnd('/') + "/"
        }

        fun baseName(name: String): String {
            val dot = name.lastIndexOf('.')
            if (dot <= 0) return name
            return name.substring(0, dot)
        }

        fun extensionOf(name: String): String {
            val dot = name.lastIndexOf('.')
            if (dot <= 0 || dot == name.lastIndex) return ""
            return name.substring(dot + 1)
        }

        fun parentOf(path: String): String? {
            val slash = maxOf(path.lastIndexOf('/'), path.lastIndexOf('\\'))
            if (slash <= 0) return null
            return path.substring(0, slash)
        }
    }
}
