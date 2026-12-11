/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akoshreyu.seiri.data.ActionPrompt
import com.akoshreyu.seiri.data.LibraryFolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Composable
fun FileActionHost(
    prompts: Flow<ActionPrompt>,
    snackbarHostState: SnackbarHostState,
    onLaunchFinished: (Boolean) -> Unit,
    onRename: (id: Long, baseName: String) -> Unit,
    onRelocate: (copy: Boolean, ids: List<Long>, dest: String) -> Unit = { _, _, _ -> },
    onAlbumRename: (path: String, name: String) -> Unit = { _, _ -> },
    onTagOnPcStarted: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var rename by remember { mutableStateOf<ActionPrompt.AskRename?>(null) }
    var albumRename by remember { mutableStateOf<ActionPrompt.AskAlbumRename?>(null) }
    var folder by remember { mutableStateOf<ActionPrompt.AskFolder?>(null) }
    var tagOnPc by remember { mutableStateOf<ActionPrompt.ConfirmTagOnPc?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        onLaunchFinished(result.resultCode == Activity.RESULT_OK)
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(prompts) {
        prompts.collect { prompt ->
            when (prompt) {
                is ActionPrompt.Launch -> launcher.launch(IntentSenderRequest.Builder(prompt.sender).build())
                is ActionPrompt.Share -> launchIntent(context, prompt.intent)
                is ActionPrompt.Message -> snackbarHostState.showSnackbar(prompt.text)
                is ActionPrompt.AskRename -> rename = prompt
                is ActionPrompt.AskAlbumRename -> albumRename = prompt
                is ActionPrompt.AskFolder -> folder = prompt
                is ActionPrompt.ConfirmTagOnPc -> tagOnPc = prompt
                ActionPrompt.RequestNotifications -> {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }
    val asked = rename
    if (asked != null) {
        RenameDialog(
            initial = asked.base,
            onDismiss = { rename = null },
            onConfirm = { name ->
                rename = null
                onRename(asked.id, name)
            },
        )
    }
    val album = albumRename
    if (album != null) {
        RenameDialog(
            initial = album.name,
            onDismiss = { albumRename = null },
            onConfirm = { name ->
                val request = album
                albumRename = null
                onAlbumRename(request.path, name)
            },
        )
    }
    val picking = folder
    if (picking != null) {
        val graph = LocalSeiriGraph.current
        val browse by graph.repository.browse.collectAsStateWithLifecycle()
        AlbumPickerSheet(
            albums = browse.albums,
            copy = picking.copy,
            onDismiss = { folder = null },
            onPick = { path ->
                val request = picking
                folder = null
                onRelocate(request.copy, request.ids, path)
            },
        )
    }
    val confirmTag = tagOnPc
    if (confirmTag != null) {
        ConfirmTagOnPcSheet(
            prompt = confirmTag,
            onDismiss = { tagOnPc = null },
            onStarted = onTagOnPcStarted,
            onMessage = { text ->
                scope.launch { snackbarHostState.showSnackbar(text) }
            },
        )
    }
}

@Composable
fun FolderPickerDialog(
    copy: Boolean,
    folders: List<LibraryFolder>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val duplicated = folders.groupingBy { it.name }.eachCount()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (copy) R.string.folder_picker_copy else R.string.folder_picker_move)) },
        text = {
            if (folders.isEmpty()) {
                Text(stringResource(R.string.folder_picker_empty))
            } else {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    for (folder in folders) {
                        val label = if ((duplicated[folder.name] ?: 0) > 1) {
                            "${folder.name}\n${folder.path}"
                        } else {
                            folder.name
                        }
                        TextButton(onClick = { onPick(folder.path) }, modifier = Modifier.fillMaxWidth()) {
                            Text(label, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun RenameDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text(stringResource(R.string.rename_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun DeleteConfirmDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_title)) },
        text = {
            Text(
                if (count == 1) stringResource(R.string.delete_one) else stringResource(R.string.delete_body, count),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.delete_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** Trash asks only when the setting is on. Restore never asks. */
fun trashNeedsConfirm(confirmTrash: Boolean, restoring: Boolean): Boolean = confirmTrash && !restoring

@Composable
fun TrashConfirmDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    albums: Boolean = false,
) {
    val one = if (albums) R.string.trash_album_one else R.string.trash_one
    val body = if (albums) R.string.trash_album_body else R.string.trash_body
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trash_title)) },
        text = {
            Text(if (count == 1) stringResource(one) else stringResource(body, count))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.trash_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
