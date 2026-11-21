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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeMute
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.R as UiR

@Composable
fun ViewerSettingsScreen(
    videoMuted: Boolean,
    confirmTrash: Boolean,
    viewerQuickActions: List<String>,
    onVideoMuted: (Boolean) -> Unit,
    onConfirmTrash: (Boolean) -> Unit,
    onToggleViewerQuickAction: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_viewer)) },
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
            item {
                SettingsCardGroup(title = "MEDIA PLAYBACK & SAFETY") {
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_video_muted),
                        summary = stringResource(R.string.settings_video_muted_detail),
                        checked = videoMuted,
                        onCheckedChange = onVideoMuted,
                        icon = Icons.AutoMirrored.Outlined.VolumeMute,
                    )
                    SettingsDivider()
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_confirm_trash),
                        summary = stringResource(R.string.settings_confirm_trash_detail),
                        checked = confirmTrash,
                        onCheckedChange = onConfirmTrash,
                        icon = Icons.Outlined.DeleteOutline,
                    )
                }
            }

            item {
                SettingsCardGroup(title = "TOOLBAR QUICK ACTIONS") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_viewer_quick_actions),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_viewer_quick_actions_detail),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val actions = listOf(
                                "share" to "Share",
                                "favorite" to "Favorite",
                                "delete" to "Delete",
                                "copy" to "Copy",
                            )
                            actions.forEach { (key, label) ->
                                FilterChip(
                                    selected = key in viewerQuickActions,
                                    onClick = { onToggleViewerQuickAction(key) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
