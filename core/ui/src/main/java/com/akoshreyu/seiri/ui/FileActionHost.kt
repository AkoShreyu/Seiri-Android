/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.akoshreyu.seiri.data.ActionPrompt
import kotlinx.coroutines.flow.Flow

@Composable
fun FileActionHost(
    prompts: Flow<ActionPrompt>,
    snackbarHostState: SnackbarHostState,
    onLaunchFinished: (Boolean) -> Unit,
    onRename: (id: Long, baseName: String) -> Unit,
) {
    val context = LocalContext.current
    var rename by remember { mutableStateOf<ActionPrompt.AskRename?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        onLaunchFinished(result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(prompts) {
        prompts.collect { prompt ->
            when (prompt) {
                is ActionPrompt.Launch -> launcher.launch(IntentSenderRequest.Builder(prompt.sender).build())
                is ActionPrompt.Share -> launchIntent(context, prompt.intent)
                is ActionPrompt.Message -> snackbarHostState.showSnackbar(prompt.text)
                is ActionPrompt.AskRename -> rename = prompt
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
