/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.permissions

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.onboarding.R
import com.akoshreyu.seiri.ui.launchIntent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PermissionsUiState(
    val allFiles: Boolean,
    val mediaManagement: Boolean,
) {
    val ready: Boolean get() = allFiles && mediaManagement
}

class PermissionsViewModel(initial: PermissionsUiState) : ViewModel() {
    private val _state = MutableStateFlow(initial)
    val state: StateFlow<PermissionsUiState> = _state.asStateFlow()

    fun refresh(context: Context) {
        _state.value = read(context)
    }

    companion object {
        fun read(context: Context): PermissionsUiState = PermissionsUiState(
            allFiles = Environment.isExternalStorageManager(),
            mediaManagement = MediaStore.canManageMedia(context),
        )

        fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            val appContext = context.applicationContext
            initializer { PermissionsViewModel(read(appContext)) }
        }
    }
}

@Composable
fun permissionsViewModel(): PermissionsViewModel {
    val activity = LocalActivity.current
    check(activity is ComponentActivity) { "Permissions are hosted by a ComponentActivity" }
    return viewModel(
        viewModelStoreOwner = activity,
        factory = PermissionsViewModel.factory(activity.applicationContext),
    )
}

@Composable
fun PermissionsScreen(onContinue: () -> Unit) {
    val viewModel = permissionsViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val unavailable = stringResource(R.string.permission_settings_unavailable)
    PermissionsContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onGrantAllFiles = {
            if (!openAllFilesSettings(context)) {
                scope.launch { snackbarHostState.showSnackbar(unavailable) }
            }
        },
        onGrantMedia = {
            val intent = Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
            if (!launchIntent(context, intent)) {
                scope.launch { snackbarHostState.showSnackbar(unavailable) }
            }
        },
        onContinue = onContinue,
    )
}

internal fun openAllFilesSettings(context: Context): Boolean {
    val packageUri = Uri.fromParts("package", context.packageName, null)
    val specific = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
        data = packageUri
    }
    if (launchIntent(context, specific)) return true
    return launchIntent(context, Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
}

@Composable
fun PermissionsContent(
    state: PermissionsUiState,
    snackbarHostState: SnackbarHostState,
    onGrantAllFiles: () -> Unit,
    onGrantMedia: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { TopAppBar(title = { Text(stringResource(R.string.permissions_title)) }) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.permissions_intro),
                style = MaterialTheme.typography.bodyLarge,
            )
            PermissionCard(
                title = stringResource(R.string.permission_all_files),
                detail = stringResource(R.string.permission_all_files_detail),
                granted = state.allFiles,
                onGrant = onGrantAllFiles,
            )
            PermissionCard(
                title = stringResource(R.string.permission_media),
                detail = stringResource(R.string.permission_media_detail),
                granted = state.mediaManagement,
                onGrant = onGrantMedia,
            )
            if (state.ready) {
                Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.permission_continue))
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    detail: String,
    granted: Boolean,
    onGrant: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = detail, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(if (granted) R.string.permission_granted else R.string.permission_missing),
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelLarge,
            )
            Button(onClick = onGrant) {
                Text(stringResource(R.string.permission_grant))
            }
        }
    }
}
