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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
    val themePalette: StateFlow<String> = preferences.themePalette
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "system")

    val gridSpacingDp: StateFlow<Int> = preferences.gridSpacingDp
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 3)

    val showUntaggedCounts: StateFlow<Boolean> = preferences.showUntaggedCounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val showTagCountBadges: StateFlow<Boolean> = preferences.showTagCountBadges
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val videoMuted: StateFlow<Boolean> = preferences.videoMuted
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val confirmTrash: StateFlow<Boolean> = preferences.confirmTrash
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val hiddenShortcuts: StateFlow<Set<String>> = preferences.hiddenShortcuts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setThemePalette(palette: String) {
        viewModelScope.launch { preferences.setThemePalette(palette) }
    }

    fun setGridSpacingDp(dp: Int) {
        viewModelScope.launch { preferences.setGridSpacingDp(dp) }
    }

    fun setShowUntaggedCounts(show: Boolean) {
        viewModelScope.launch { preferences.setShowUntaggedCounts(show) }
    }

    fun setShowTagCountBadges(show: Boolean) {
        viewModelScope.launch { preferences.setShowTagCountBadges(show) }
    }

    fun setVideoMuted(muted: Boolean) {
        viewModelScope.launch { preferences.setVideoMuted(muted) }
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
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenHiddenFolders: () -> Unit = {},
) {
    val graph = LocalSeiriGraph.current
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(graph.preferences))
    val palette by viewModel.themePalette.collectAsStateWithLifecycle()
    val gridSpacing by viewModel.gridSpacingDp.collectAsStateWithLifecycle()
    val showUntagged by viewModel.showUntaggedCounts.collectAsStateWithLifecycle()
    val showTagCountBadges by viewModel.showTagCountBadges.collectAsStateWithLifecycle()
    val videoMuted by viewModel.videoMuted.collectAsStateWithLifecycle()
    val confirmTrash by viewModel.confirmTrash.collectAsStateWithLifecycle()
    val hiddenShortcuts by viewModel.hiddenShortcuts.collectAsStateWithLifecycle()
    SettingsContent(
        palette = palette,
        gridSpacingDp = gridSpacing,
        showUntaggedCounts = showUntagged,
        showTagCountBadges = showTagCountBadges,
        videoMuted = videoMuted,
        confirmTrash = confirmTrash,
        hiddenShortcuts = hiddenShortcuts,
        onThemePalette = viewModel::setThemePalette,
        onGridSpacingDp = viewModel::setGridSpacingDp,
        onShowUntaggedCounts = viewModel::setShowUntaggedCounts,
        onShowTagCountBadges = viewModel::setShowTagCountBadges,
        onVideoMuted = viewModel::setVideoMuted,
        onConfirmTrash = viewModel::setConfirmTrash,
        onShortcutHidden = viewModel::setShortcutHidden,
        onOpenHiddenFolders = onOpenHiddenFolders,
        onBack = onBack,
    )
}

@Composable
fun SettingsContent(
    palette: String,
    gridSpacingDp: Int,
    showUntaggedCounts: Boolean,
    showTagCountBadges: Boolean,
    videoMuted: Boolean,
    confirmTrash: Boolean,
    hiddenShortcuts: Set<String>,
    onThemePalette: (String) -> Unit,
    onGridSpacingDp: (Int) -> Unit,
    onShowUntaggedCounts: (Boolean) -> Unit,
    onShowTagCountBadges: (Boolean) -> Unit,
    onVideoMuted: (Boolean) -> Unit,
    onConfirmTrash: (Boolean) -> Unit,
    onShortcutHidden: (String, Boolean) -> Unit,
    onOpenHiddenFolders: () -> Unit,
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
            item { SettingsSection(stringResource(R.string.settings_section_appearance)) }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_theme_palette),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val palettes = listOf(
                            "system" to "System Monet",
                            "expressive" to "Expressive",
                            "ocean" to "Ocean",
                            "forest" to "Forest",
                            "blossom" to "Blossom",
                            "monochrome" to "Monochrome",
                        )
                        palettes.forEach { (key, label) ->
                            FilterChip(
                                selected = palette == key,
                                onClick = { onThemePalette(key) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_grid_spacing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val spacings = listOf(
                            1 to "Tight (1dp)",
                            3 to "Default (3dp)",
                            6 to "Comfortable (6dp)",
                            10 to "Spacious (10dp)",
                        )
                        spacings.forEach { (dp, label) ->
                            FilterChip(
                                selected = gridSpacingDp == dp,
                                onClick = { onGridSpacingDp(dp) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            item { SettingsSection(stringResource(R.string.settings_section_photos)) }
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
                    title = stringResource(R.string.settings_tag_count_badges),
                    supporting = stringResource(R.string.settings_tag_count_badges_detail),
                    checked = showTagCountBadges,
                    onCheckedChange = onShowTagCountBadges,
                )
            }

            item { SettingsSection(stringResource(R.string.settings_section_collections)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_hidden_folders)) },
                    supportingContent = { Text(stringResource(R.string.settings_hidden_folders_detail)) },
                    trailingContent = {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    modifier = Modifier.clickable(onClick = onOpenHiddenFolders),
                )
            }
            item {
                ShortcutSwitch(AlbumSources.ALL, UiR.string.shortcut_all, hiddenShortcuts, onShortcutHidden)
            }
            item {
                ShortcutSwitch(AlbumSources.FAVORITES, UiR.string.shortcut_favorites, hiddenShortcuts, onShortcutHidden)
            }
            item {
                ShortcutSwitch(AlbumSources.TRASH, UiR.string.shortcut_trash, hiddenShortcuts, onShortcutHidden)
            }

            item { SettingsSection(stringResource(R.string.settings_section_viewer)) }
            item {
                SettingsSwitch(
                    title = stringResource(R.string.settings_video_muted),
                    supporting = stringResource(R.string.settings_video_muted_detail),
                    checked = videoMuted,
                    onCheckedChange = onVideoMuted,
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
