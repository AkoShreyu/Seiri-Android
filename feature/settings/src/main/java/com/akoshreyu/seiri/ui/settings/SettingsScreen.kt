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

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.R as UiR
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val preferences: UserPreferences) : ViewModel() {
    val showUntaggedCounts: StateFlow<Boolean> = preferences.showUntaggedCounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val confirmTrash: StateFlow<Boolean> = preferences.confirmTrash
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val hiddenShortcuts: StateFlow<Set<String>> = preferences.hiddenShortcuts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setShowUntaggedCounts(show: Boolean) {
        viewModelScope.launch { preferences.setShowUntaggedCounts(show) }
    }

    fun setConfirmTrash(confirm: Boolean) {
        viewModelScope.launch { preferences.setConfirmTrash(confirm) }
    }

    fun setShortcutHidden(key: String, hidden: Boolean) {
        viewModelScope.launch { preferences.setShortcutHidden(key, hidden) }
    }

    companion object {
        fun factory(preferences: UserPreferences): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(preferences) }
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val graph = LocalSeiriGraph.current
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(graph.preferences))
    val showUntagged by viewModel.showUntaggedCounts.collectAsStateWithLifecycle()
    val confirmTrash by viewModel.confirmTrash.collectAsStateWithLifecycle()
    val hiddenShortcuts by viewModel.hiddenShortcuts.collectAsStateWithLifecycle()
    SettingsContent(
        showUntaggedCounts = showUntagged,
        confirmTrash = confirmTrash,
        hiddenShortcuts = hiddenShortcuts,
        onShowUntaggedCounts = viewModel::setShowUntaggedCounts,
        onConfirmTrash = viewModel::setConfirmTrash,
        onShortcutHidden = viewModel::setShortcutHidden,
        onBack = onBack,
    )
}

@Composable
fun SettingsContent(
    showUntaggedCounts: Boolean,
    confirmTrash: Boolean,
    hiddenShortcuts: Set<String>,
    onShowUntaggedCounts: (Boolean) -> Unit,
    onConfirmTrash: (Boolean) -> Unit,
    onShortcutHidden: (String, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(Modifier.fillMaxSize().padding(innerPadding)) {
            item { SettingsSection(stringResource(R.string.settings_section_library)) }
            item {
                SettingsSwitch(
                    title = stringResource(R.string.settings_untagged),
                    supporting = stringResource(R.string.settings_untagged_detail),
                    checked = showUntaggedCounts,
                    onCheckedChange = onShowUntaggedCounts,
                )
            }
            item {
                SettingsSwitch(
                    title = stringResource(R.string.settings_confirm_trash),
                    supporting = stringResource(R.string.settings_confirm_trash_detail),
                    checked = confirmTrash,
                    onCheckedChange = onConfirmTrash,
                )
            }
            item { SettingsSection(stringResource(R.string.settings_section_shortcuts)) }
            item {
                ShortcutSwitch(AlbumSources.ALL, UiR.string.shortcut_all, hiddenShortcuts, onShortcutHidden)
            }
            item {
                ShortcutSwitch(AlbumSources.FAVORITES, UiR.string.shortcut_favorites, hiddenShortcuts, onShortcutHidden)
            }
            item {
                ShortcutSwitch(AlbumSources.TRASH, UiR.string.shortcut_trash, hiddenShortcuts, onShortcutHidden)
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SettingsSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    supporting: String? = null,
) {
    val detail: (@Composable () -> Unit)? = if (supporting == null) null else {
        { Text(supporting) }
    }
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = detail,
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        },
    )
}

@Composable
private fun ShortcutSwitch(
    key: String,
    @StringRes label: Int,
    hiddenShortcuts: Set<String>,
    onShortcutHidden: (String, Boolean) -> Unit,
) {
    SettingsSwitch(
        title = stringResource(label),
        checked = key !in hiddenShortcuts,
        onCheckedChange = { shown -> onShortcutHidden(key, !shown) },
    )
}
