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

sealed interface ActionPrompt {
    data class Launch(val sender: IntentSender) : ActionPrompt
    data class Share(val intent: Intent) : ActionPrompt
    data class Message(val text: String) : ActionPrompt
    data class AskRename(val id: Long, val base: String) : ActionPrompt
}

/** Runs file actions off the caller's thread and reports a launch, a share, or an error list. */
class ItemActionController(
    private val repository: MediaRepository,
    private val scope: CoroutineScope,
    private val onChanged: () -> Unit = {},
) {
    private val channel = Channel<ActionPrompt>(capacity = Channel.BUFFERED)
    val prompts = channel.receiveAsFlow()

    fun requestRename(id: Long) {
        scope.launch {
            val base = repository.itemBaseName(id) ?: return@launch
            channel.send(ActionPrompt.AskRename(id, base))
        }
    }

    fun rename(id: Long, baseName: String) = run { repository.beginRename(id, baseName) }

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
        scope.launch {
            val report = block()
            val launch = report.launch
            if (launch != null) channel.send(ActionPrompt.Launch(launch))
            if (report.errors.isNotEmpty()) channel.send(ActionPrompt.Message(report.text()))
            if (report.changed && launch == null) onChanged()
        }
    }
}

fun ActionReport.text(): String = errors.joinToString("\n") { error ->
    if (error.name.isEmpty()) error.reason else "${error.name}: ${error.reason}"
}
