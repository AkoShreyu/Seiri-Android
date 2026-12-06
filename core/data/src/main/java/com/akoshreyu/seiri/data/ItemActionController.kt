/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.content.Intent
import android.content.IntentSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class LibraryFolder(val name: String, val path: String)

sealed interface ActionPrompt {
    data class Launch(val sender: IntentSender) : ActionPrompt
    data class Share(val intent: Intent) : ActionPrompt
    data class Message(val text: String) : ActionPrompt
    data class AskRename(val id: Long, val base: String) : ActionPrompt
    data class AskAlbumRename(val path: String, val name: String) : ActionPrompt
    data class AskFolder(val copy: Boolean, val ids: List<Long>, val folders: List<LibraryFolder>) : ActionPrompt
    data class ConfirmTagOnPc(val ids: List<Long>, val albumPath: String, val albumName: String) : ActionPrompt
    data object RequestNotifications : ActionPrompt
}

/** Runs file actions off the caller's thread and reports a launch, a share, or an error list. */
class ItemActionController(
    private val repository: MediaRepository,
    private val scope: CoroutineScope,
    private val onChanged: () -> Unit = {},
) {
    private val channel = Channel<ActionPrompt>(capacity = Channel.BUFFERED)
    val prompts = channel.receiveAsFlow()

    init {
        scope.launch {
            repository.jobMessages.collect { text ->
                channel.send(ActionPrompt.Message(text))
            }
        }
    }

    fun requestRename(id: Long) {
        scope.launch {
            val base = repository.itemBaseName(id) ?: return@launch
            channel.send(ActionPrompt.AskRename(id, base))
        }
    }

    fun rename(id: Long, baseName: String) = run { repository.beginRename(id, baseName) }

    fun requestAlbumRename(path: String, name: String) {
        scope.launch { channel.send(ActionPrompt.AskAlbumRename(path, name)) }
    }

    fun renameAlbum(path: String, name: String) = run { repository.beginRenameFolder(path, name) }

    fun requestMoveFolders(paths: Collection<String>) = requestFolderRelocate(paths, copy = false)

    fun requestCopyFolders(paths: Collection<String>) = requestFolderRelocate(paths, copy = true)

    fun trashFolders(paths: Collection<String>) {
        if (paths.isEmpty()) return
        scope.launch { deliver(repository.beginTrashFolders(paths)) }
    }

    fun requestMove(ids: Collection<Long>) = askFolder(ids, copy = false)

    fun requestCopy(ids: Collection<Long>) = askFolder(ids, copy = true)

    fun requestTagOnPc(ids: Collection<Long>, albumPath: String, albumName: String) {
        val wanted = ids.toList()
        if (wanted.isEmpty()) return
        scope.launch {
            channel.send(ActionPrompt.ConfirmTagOnPc(wanted, albumPath, albumName))
        }
    }

    /** One id runs on [kotlinx.coroutines.Dispatchers.IO]. More than one is a foreground worker. */
    fun relocate(ids: List<Long>, destination: String, copy: Boolean) {
        if (ids.size <= 1) {
            val id = ids.firstOrNull() ?: return
            run { repository.relocateOne(id, destination, copy) }
        } else {
            scope.launch {
                channel.send(ActionPrompt.RequestNotifications)
                repository.enqueueRelocate(ids, destination, copy)
                onChanged()
            }
        }
    }

    private fun requestFolderRelocate(paths: Collection<String>, copy: Boolean) {
        if (paths.isEmpty()) return
        scope.launch {
            val ids = repository.itemIdsIn(paths)
            if (ids.isEmpty()) {
                channel.send(ActionPrompt.Message(FileActions.EMPTY_FOLDER))
                return@launch
            }
            channel.send(ActionPrompt.AskFolder(copy, ids, destinationsFor(ids)))
        }
    }

    private fun askFolder(ids: Collection<Long>, copy: Boolean) {
        val wanted = ids.toList()
        if (wanted.isEmpty()) return
        scope.launch {
            channel.send(ActionPrompt.AskFolder(copy, wanted, destinationsFor(wanted)))
        }
    }

    private suspend fun destinationsFor(ids: List<Long>): List<LibraryFolder> =
        foldersExceptCurrent(repository.destinationFolders(), repository.itemFolderPaths(ids))

    fun favourite(ids: Collection<Long>) = run { repository.beginFavorite(ids.toList()) }

    fun trash(ids: Collection<Long>, trashed: Boolean) = run { repository.beginTrash(ids.toList(), trashed) }

    fun delete(ids: Collection<Long>) = run { repository.beginDelete(ids.toList()) }

    fun share(ids: Collection<Long>) {
        val wanted = ids.toList()
        if (wanted.isEmpty()) return
        scope.launch {
            channel.send(ActionPrompt.Share(repository.shareIntent(wanted)))
        }
    }

    fun onLaunchFinished(ok: Boolean) = run { repository.finishPending(ok) }

    private fun run(block: suspend () -> ActionReport) {
        scope.launch { deliver(block()) }
    }

    private suspend fun deliver(report: ActionReport) {
        val launch = report.launch
        if (launch != null) channel.send(ActionPrompt.Launch(launch))
        if (report.errors.isNotEmpty()) channel.send(ActionPrompt.Message(report.text()))
        if (report.changed && launch == null) onChanged()
    }
}

fun ActionReport.text(): String = errors.joinToString("\n") { error ->
    if (error.name.isEmpty()) error.reason else "${error.name}: ${error.reason}"
}

/** Drops a folder when every selected item already lives there. A mixed selection keeps every folder. */
internal fun foldersExceptCurrent(
    folders: List<LibraryFolder>,
    itemFolderPaths: Collection<String>,
): List<LibraryFolder> {
    val homes = itemFolderPaths.map { FolderRules.normalizeFolderPath(it) }.filter { it.isNotEmpty() }.toSet()
    if (homes.size != 1) return folders
    val home = homes.single()
    return folders.filter { FolderRules.normalizeFolderPath(it.path) != home }
}
