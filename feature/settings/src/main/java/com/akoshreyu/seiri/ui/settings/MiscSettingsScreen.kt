/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.R as UiR
import kotlinx.coroutines.launch

@Composable
fun MiscSettingsScreen(
    foldersCount: Int,
    itemsCount: Int,
    totalSizeBytes: Long,
    onRescanMedia: () -> Unit,
    onClearCache: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val allFilesGranted = Environment.isExternalStorageManager()
    val mediaManagementGranted = MediaStore.canManageMedia(context)
    val cacheClearedMessage = stringResource(R.string.settings_misc_cache_cleared)
    val rescanStartedMessage = "Media rescan initiated in background."

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_misc)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // System Permissions
            item {
                SettingsCardGroup(title = stringResource(R.string.settings_misc_permissions)) {
                    SettingsActionItem(
                        title = stringResource(R.string.settings_misc_all_files),
                        summary = "Permission to index photos and write .seiri.json sidecar files",
                        trailingText = if (allFilesGranted) stringResource(R.string.settings_misc_granted) else stringResource(R.string.settings_misc_not_granted),
                        icon = Icons.Outlined.Storage,
                        onClick = {
                            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            runCatching { context.startActivity(intent) }
                        },
                    )
                    SettingsDivider()
                    SettingsActionItem(
                        title = stringResource(R.string.settings_misc_media_management),
                        summary = "Permission to organize and manage media without prompts",
                        trailingText = if (mediaManagementGranted) stringResource(R.string.settings_misc_granted) else stringResource(R.string.settings_misc_not_granted),
                        icon = Icons.Outlined.Security,
                        onClick = {
                            val intent = Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            runCatching { context.startActivity(intent) }
                        },
                    )
                }
            }

            // Library Statistics
            item {
                SettingsCardGroup(title = stringResource(R.string.settings_misc_library_stats)) {
                    SettingsActionItem(
                        title = stringResource(R.string.settings_misc_folders_count),
                        summary = "Active device albums and image folders",
                        trailingText = "$foldersCount",
                        icon = Icons.Outlined.Folder,
                        onClick = {},
                    )
                    SettingsDivider()
                    SettingsActionItem(
                        title = stringResource(R.string.settings_misc_files_count),
                        summary = "Total photos and videos in library (${FileSize.format(totalSizeBytes)})",
                        trailingText = "$itemsCount",
                        icon = Icons.Outlined.Image,
                        onClick = {},
                    )
                }
            }

            // Maintenance & Cache
            item {
                SettingsCardGroup(title = stringResource(R.string.settings_misc_maintenance)) {
                    SettingsActionItem(
                        title = stringResource(R.string.settings_misc_rescan),
                        summary = stringResource(R.string.settings_misc_rescan_detail),
                        icon = Icons.Outlined.Refresh,
                        onClick = {
                            onRescanMedia()
                            scope.launch {
                                snackbarHostState.showSnackbar(rescanStartedMessage)
                            }
                        },
                    )
                    SettingsDivider()
                    SettingsActionItem(
                        title = stringResource(R.string.settings_misc_clear_cache),
                        summary = stringResource(R.string.settings_misc_clear_cache_detail),
                        icon = Icons.Outlined.CleaningServices,
                        onClick = {
                            onClearCache()
                            scope.launch {
                                snackbarHostState.showSnackbar(cacheClearedMessage)
                            }
                        },
                    )
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
