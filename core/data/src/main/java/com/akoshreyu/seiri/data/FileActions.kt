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
import androidx.room.withTransaction
import com.akoshreyu.seiri.data.db.ItemEntity
import com.akoshreyu.seiri.data.db.LibraryDao
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.tags.SidecarFiles
import java.io.IOException

data class FileActionError(val name: String, val reason: String)

data class ActionReport(
    val errors: List<FileActionError> = emptyList(),
    val changed: Boolean = false,
    val launch: IntentSender? = null,
    val affected: List<Long> = emptyList(),
)

/** Room rows the engine updates. The caller holds the library write lock. */
interface ActionIndex {
    suspend fun item(id: Long): ItemEntity?

    suspend fun reloadSidecar(id: Long, mediaPath: String)

    suspend fun applyRename(previous: ItemEntity, stored: StoredFile, sidecar: SidecarStat)

    suspend fun applyFavorite(row: StoredFile)

    suspend fun applyTrashed(row: StoredFile)

    suspend fun applyDelete(id: Long)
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

    override suspend fun applyFavorite(row: StoredFile) {
        dao.setFavorite(row.id, row.favorite)
    }

    override suspend fun applyTrashed(row: StoredFile) {
        dao.setTrashed(row.id, row.path, row.name, row.trashed)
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
}

/**
 * Rename, favourite, trash, restore, and permanent delete for one pair at a time.
 * A failure is recorded and the next id still runs. Move and copy are not here.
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
        if (hadSidecar && oldSide != sideTarget) {
            try {
                files.rename(oldSide, sideTarget)
            } catch (_: IOException) {
                rollbackMedia(usedStore, mediaId, item, mediaPath)
                return ActionReport(listOf(FileActionError(item.name, SIDECAR_ROLLBACK)))
            }
        }
        val stored = StoredFile(
            id = mediaId,
            path = mediaPath,
            name = mediaPath.substringAfterLast('/'),
            favorite = viaStore?.favorite ?: item.isFavorite,
            trashed = viaStore?.trashed ?: item.isTrashed,
        )
        val after = files.sidecarStat(mediaPath)
        try {
            index.applyRename(item, stored, after)
        } catch (_: Exception) {
            if (hadSidecar && oldSide != sideTarget) restoreFile(sideTarget, oldSide)
            rollbackMedia(usedStore, mediaId, item, mediaPath)
            return ActionReport(listOf(FileActionError(item.name, ROOM_ROLLBACK)))
        }
        return ActionReport(changed = true, affected = listOf(item.id, mediaId).distinct())
    }

    suspend fun favorite(ids: List<Long>, value: Boolean): ActionReport {
        val known = knownIds(ids)
        if (known.ids.isEmpty()) return ActionReport(known.errors)
        return when (val step = media.favorite(known.ids, value)) {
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
        val known = knownIds(ids)
        if (known.ids.isEmpty()) return ActionReport(known.errors)
        return when (val step = media.trash(known.ids, trashed)) {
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
        val allowed = ArrayList<Long>()
        var reloaded = false
        for (id in ids) {
            val item = index.item(id)
            if (item == null) {
                errors += FileActionError(id.toString(), MISSING)
                continue
            }
            val stat = files.sidecarStat(item.path)
            if (!stampMatches(item, stat)) {
                index.reloadSidecar(item.id, item.path)
                reloaded = true
                errors += FileActionError(item.name, OUTSIDE)
                continue
            }
            allowed += id
        }
        if (allowed.isEmpty()) {
            return ActionReport(errors, changed = reloaded, affected = if (reloaded) ids else emptyList())
        }
        return when (val step = media.delete(allowed)) {
            is MediaStep.Launch -> ActionReport(errors, changed = reloaded, launch = step.sender, affected = allowed)
            is MediaStep.Failed -> ActionReport(errors + FileActionError("", step.message), changed = reloaded)
            is MediaStep.Applied -> removeDeleted(allowed, errors)
        }
    }

    suspend fun finishDelete(ids: List<Long>): ActionReport = removeDeleted(ids, ArrayList())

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
            if (index.item(row.id) == null) continue
            index.applyTrashed(row)
        }
        return ActionReport(errors + extra, changed = rows.isNotEmpty(), affected = rows.map { it.id })
    }

    private suspend fun removeDeleted(ids: List<Long>, errors: ArrayList<FileActionError>): ActionReport {
        for (id in ids) {
            val item = index.item(id) ?: continue
            val stat = files.sidecarStat(item.path)
            if (stat.exists) {
                try {
                    files.delete(stat.path!!)
                } catch (_: IOException) {
                    errors += FileActionError(item.name, SIDECAR_LEFT)
                }
            }
            index.applyDelete(id)
        }
        return ActionReport(errors, changed = true, affected = ids)
    }

    private suspend fun knownIds(ids: List<Long>): Known {
        val errors = ArrayList<FileActionError>()
        val kept = ArrayList<Long>()
        for (id in ids) {
            if (index.item(id) == null) errors += FileActionError(id.toString(), MISSING) else kept += id
        }
        return Known(kept, errors)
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

    private data class Known(val ids: List<Long>, val errors: List<FileActionError>)

    companion object {
        const val EMPTY_NAME = "The name is empty."
        const val COLLISION = "That name is already used."
        const val OUTSIDE = "The tag file changed outside Seiri."
        const val SIDECAR_ROLLBACK = "The tag file could not be moved, so the photo was put back."
        const val ROOM_ROLLBACK = "The library could not be updated, so the files were put back."
        const val MEDIA_RENAME = "The photo could not be renamed."
        const val NO_FOLDER = "The folder for this photo is missing."
        const val MISSING = "This item is no longer in the library."
        const val SIDECAR_LEFT = "The photo was removed, but the tag file is still there."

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
            val slash = path.lastIndexOf('/')
            if (slash <= 0) return null
            return path.substring(0, slash)
        }
    }
}
