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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.R as UiR
import kotlinx.coroutines.launch

@Composable
fun SearchSettingsScreen(
    searchSaveHistory: Boolean,
    onSearchSaveHistory: (Boolean) -> Unit,
    onClearSearchHistory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clearedText = stringResource(R.string.settings_search_history_cleared)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_search)) },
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
                SettingsCardGroup(title = "SEARCH HISTORY") {
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_search_save_history),
                        summary = stringResource(R.string.settings_search_save_history_detail),
                        checked = searchSaveHistory,
                        onCheckedChange = onSearchSaveHistory,
                        icon = Icons.Outlined.History,
                    )
                    SettingsDivider()
                    SettingsActionItem(
                        title = stringResource(R.string.settings_clear_search_history),
                        summary = stringResource(R.string.settings_clear_search_history_detail),
                        onClick = {
                            onClearSearchHistory()
                            scope.launch {
                                snackbarHostState.showSnackbar(clearedText)
                            }
                        },
                        icon = Icons.Outlined.DeleteSweep,
                        destructive = true,
                    )
                }
            }

            item {
                SettingsCardGroup(title = "SEARCH SYNTAX TIPS") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "Danbooru Query Operators",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "• tag_name: Match items containing tag\n" +
                                "• -tag_name: Exclude items containing tag\n" +
                                "• artist:name: Filter by artist category\n" +
                                "• char:name: Filter by character category\n" +
                                "• order:newest / order:oldest / order:name\n" +
                                "• is:untagged: Show items without any sidecar tags",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 22.sp,
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
