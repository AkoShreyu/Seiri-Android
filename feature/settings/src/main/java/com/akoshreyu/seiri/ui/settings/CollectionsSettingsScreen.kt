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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.akoshreyu.seiri.data.AlbumSort
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.R as UiR

@Composable
fun CollectionsSettingsScreen(
    deviceAlbumsColumns: Int,
    albumSort: AlbumSort,
    onDeviceAlbumsColumns: (Int) -> Unit,
    onOpenPinEditor: () -> Unit,
    onOpenAlbumOrder: () -> Unit,
    onOpenHiddenFolders: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sortSummary = when (albumSort) {
        AlbumSort.LastEdited -> "Last edited"
        AlbumSort.Oldest -> "Oldest"
        AlbumSort.NameAsc -> "Name (A–Z)"
        AlbumSort.NameDesc -> "Name (Z–A)"
        AlbumSort.SizeDesc -> "Size (Largest)"
        AlbumSort.SizeAsc -> "Size (Smallest)"
        AlbumSort.CountDesc -> "Count (Most)"
        AlbumSort.CountAsc -> "Count (Fewest)"
        AlbumSort.Manual -> "Manual"
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_collections)) },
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
            // Device Albums layout preview cards (2 col vs 3 col)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_device_albums_columns),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        DeviceAlbumsLayoutPreviewCard(
                            columns = 2,
                            title = stringResource(R.string.settings_device_albums_2_col),
                            selected = deviceAlbumsColumns == 2,
                            onClick = { onDeviceAlbumsColumns(2) },
                            modifier = Modifier.weight(1f),
                        )
                        DeviceAlbumsLayoutPreviewCard(
                            columns = 3,
                            title = stringResource(R.string.settings_device_albums_3_col),
                            selected = deviceAlbumsColumns == 3,
                            onClick = { onDeviceAlbumsColumns(3) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Shortcuts editing, Album order, and Hidden folders
            item {
                SettingsCardGroup(title = "ORGANIZATION") {
                    SettingsNavItem(
                        title = stringResource(R.string.settings_edit_shortcuts),
                        summary = stringResource(R.string.settings_edit_shortcuts_detail),
                        icon = Icons.Outlined.PushPin,
                        onClick = onOpenPinEditor,
                    )
                    SettingsDivider()
                    SettingsNavItem(
                        title = stringResource(R.string.settings_album_order),
                        summary = sortSummary,
                        icon = Icons.AutoMirrored.Outlined.Sort,
                        onClick = onOpenAlbumOrder,
                    )
                    SettingsDivider()
                    SettingsNavItem(
                        title = stringResource(R.string.settings_hidden_folders),
                        summary = stringResource(R.string.settings_hidden_folders_detail),
                        icon = Icons.Outlined.VisibilityOff,
                        onClick = onOpenHiddenFolders,
                    )
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
