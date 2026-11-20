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

    val deviceAlbumsColumns: StateFlow<Int> = preferences.deviceAlbumsColumns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 2)

    val albumGrouping: StateFlow<String> = preferences.albumGrouping
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "day")

    val showUntaggedCounts: StateFlow<Boolean> = preferences.showUntaggedCounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val showTagCountBadges: StateFlow<Boolean> = preferences.showTagCountBadges
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val tagDefaultSort: StateFlow<String> = preferences.tagDefaultSort
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "count")

    val tagShowCounts: StateFlow<Boolean> = preferences.tagShowCounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val searchSaveHistory: StateFlow<Boolean> = preferences.searchSaveHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val videoMuted: StateFlow<Boolean> = preferences.videoMuted
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val confirmTrash: StateFlow<Boolean> = preferences.confirmTrash
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val hiddenShortcuts: StateFlow<Set<String>> = preferences.hiddenShortcuts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val viewerQuickActions: StateFlow<List<String>> = preferences.viewerQuickActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), listOf("share", "favorite", "delete", "copy"))

    val zoomedInLayout: StateFlow<String> = preferences.zoomedInLayout
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences.ZOOMED_IN_RIVER)

    fun setThemePalette(palette: String) {
        viewModelScope.launch { preferences.setThemePalette(palette) }
    }

    fun setGridSpacingDp(dp: Int) {
        viewModelScope.launch { preferences.setGridSpacingDp(dp) }
    }

    fun setDeviceAlbumsColumns(columns: Int) {
        viewModelScope.launch { preferences.setDeviceAlbumsColumns(columns) }
    }

    fun setAlbumGrouping(grouping: String) {
        viewModelScope.launch { preferences.setAlbumGrouping(grouping) }
    }

    fun setShowUntaggedCounts(show: Boolean) {
        viewModelScope.launch { preferences.setShowUntaggedCounts(show) }
    }

    fun setShowTagCountBadges(show: Boolean) {
        viewModelScope.launch { preferences.setShowTagCountBadges(show) }
    }

    fun setTagDefaultSort(sort: String) {
        viewModelScope.launch { preferences.setTagDefaultSort(sort) }
    }

    fun setTagShowCounts(show: Boolean) {
        viewModelScope.launch { preferences.setTagShowCounts(show) }
    }

    fun setSearchSaveHistory(save: Boolean) {
        viewModelScope.launch { preferences.setSearchSaveHistory(save) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { preferences.clearSearchHistory() }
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

    fun setZoomedInLayout(layout: String) {
        viewModelScope.launch { preferences.setZoomedInLayout(layout) }
    }

    fun toggleViewerQuickAction(action: String) {
        viewModelScope.launch {
            val current = viewerQuickActions.value.toMutableList()
            if (action in current) {
                if (current.size > 1) {
                    current.remove(action)
                    preferences.setViewerQuickActions(current)
                }
            } else {
                if (current.size < 4) {
                    current.add(action)
                    preferences.setViewerQuickActions(current)
                }
            }
        }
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
    onOpenPinEditor: () -> Unit = {},
) {
    val graph = LocalSeiriGraph.current
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(graph.preferences))
    val palette by viewModel.themePalette.collectAsStateWithLifecycle()
    val gridSpacing by viewModel.gridSpacingDp.collectAsStateWithLifecycle()
    val deviceAlbumsColumns by viewModel.deviceAlbumsColumns.collectAsStateWithLifecycle()
    val albumGrouping by viewModel.albumGrouping.collectAsStateWithLifecycle()
    val showUntagged by viewModel.showUntaggedCounts.collectAsStateWithLifecycle()
    val showTagCountBadges by viewModel.showTagCountBadges.collectAsStateWithLifecycle()
    val tagDefaultSort by viewModel.tagDefaultSort.collectAsStateWithLifecycle()
    val tagShowCounts by viewModel.tagShowCounts.collectAsStateWithLifecycle()
    val searchSaveHistory by viewModel.searchSaveHistory.collectAsStateWithLifecycle()
    val videoMuted by viewModel.videoMuted.collectAsStateWithLifecycle()
    val confirmTrash by viewModel.confirmTrash.collectAsStateWithLifecycle()
    val hiddenShortcuts by viewModel.hiddenShortcuts.collectAsStateWithLifecycle()
    val viewerQuickActions by viewModel.viewerQuickActions.collectAsStateWithLifecycle()
    val zoomedInLayout by viewModel.zoomedInLayout.collectAsStateWithLifecycle()
    SettingsContent(
        palette = palette,
        gridSpacingDp = gridSpacing,
        deviceAlbumsColumns = deviceAlbumsColumns,
        albumGrouping = albumGrouping,
        zoomedInLayout = zoomedInLayout,
        showUntaggedCounts = showUntagged,
        showTagCountBadges = showTagCountBadges,
        tagDefaultSort = tagDefaultSort,
        tagShowCounts = tagShowCounts,
        searchSaveHistory = searchSaveHistory,
        videoMuted = videoMuted,
        confirmTrash = confirmTrash,
        hiddenShortcuts = hiddenShortcuts,
        viewerQuickActions = viewerQuickActions,
        onThemePalette = viewModel::setThemePalette,
        onGridSpacingDp = viewModel::setGridSpacingDp,
        onDeviceAlbumsColumns = viewModel::setDeviceAlbumsColumns,
        onAlbumGrouping = viewModel::setAlbumGrouping,
        onZoomedInLayout = viewModel::setZoomedInLayout,
        onShowUntaggedCounts = viewModel::setShowUntaggedCounts,
        onShowTagCountBadges = viewModel::setShowTagCountBadges,
        onTagDefaultSort = viewModel::setTagDefaultSort,
        onTagShowCounts = viewModel::setTagShowCounts,
        onSearchSaveHistory = viewModel::setSearchSaveHistory,
        onClearSearchHistory = viewModel::clearSearchHistory,
        onVideoMuted = viewModel::setVideoMuted,
        onConfirmTrash = viewModel::setConfirmTrash,
        onShortcutHidden = viewModel::setShortcutHidden,
        onToggleViewerQuickAction = viewModel::toggleViewerQuickAction,
        onOpenHiddenFolders = onOpenHiddenFolders,
        onOpenPinEditor = onOpenPinEditor,
        onBack = onBack,
    )
}

@Composable
fun SettingsContent(
    palette: String,
    gridSpacingDp: Int,
    deviceAlbumsColumns: Int = 2,
    albumGrouping: String = "day",
    zoomedInLayout: String = UserPreferences.ZOOMED_IN_RIVER,
    showUntaggedCounts: Boolean = false,
    showTagCountBadges: Boolean = false,
    tagDefaultSort: String = "count",
    tagShowCounts: Boolean = true,
    searchSaveHistory: Boolean = true,
    videoMuted: Boolean = false,
    confirmTrash: Boolean = false,
    hiddenShortcuts: Set<String> = emptySet(),
    viewerQuickActions: List<String> = listOf("share", "favorite", "delete", "copy"),
    onThemePalette: (String) -> Unit = {},
    onGridSpacingDp: (Int) -> Unit = {},
    onDeviceAlbumsColumns: (Int) -> Unit = {},
    onAlbumGrouping: (String) -> Unit = {},
    onZoomedInLayout: (String) -> Unit = {},
    onShowUntaggedCounts: (Boolean) -> Unit = {},
    onShowTagCountBadges: (Boolean) -> Unit = {},
    onTagDefaultSort: (String) -> Unit = {},
    onTagShowCounts: (Boolean) -> Unit = {},
    onSearchSaveHistory: (Boolean) -> Unit = {},
    onClearSearchHistory: () -> Unit = {},
    onVideoMuted: (Boolean) -> Unit = {},
    onConfirmTrash: (Boolean) -> Unit = {},
    onShortcutHidden: (String, Boolean) -> Unit = { _, _ -> },
    onToggleViewerQuickAction: (String) -> Unit = {},
    onOpenHiddenFolders: () -> Unit = {},
    onOpenPinEditor: () -> Unit = {},
    onBack: () -> Unit = {},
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
                            0 to "None (0dp)",
                            1 to "Tight (1dp)",
                            2 to "Compact (2dp)",
                            3 to "Default (3dp)",
                            4 to "Medium (4dp)",
                            6 to "Comfortable (6dp)",
                            8 to "Spacious (8dp)",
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
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_zoomed_in_layout),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val layouts = listOf(
                            UserPreferences.ZOOMED_IN_RIVER to stringResource(R.string.settings_zoomed_in_river),
                            UserPreferences.ZOOMED_IN_MASONRY to stringResource(R.string.settings_zoomed_in_masonry),
                        )
                        layouts.forEach { (key, label) ->
                            FilterChip(
                                selected = zoomedInLayout == key,
                                onClick = { onZoomedInLayout(key) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_default_grouping),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val groupings = listOf(
                            "day" to stringResource(R.string.settings_group_days),
                            "month" to stringResource(R.string.settings_group_months),
                            "none" to stringResource(R.string.settings_group_none),
                        )
                        groupings.forEach { (key, label) ->
                            FilterChip(
                                selected = albumGrouping == key,
                                onClick = { onAlbumGrouping(key) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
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
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_device_albums_columns),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val columnOptions = listOf(
                            2 to stringResource(R.string.settings_device_albums_2_col),
                            3 to stringResource(R.string.settings_device_albums_3_col),
                        )
                        columnOptions.forEach { (cols, label) ->
                            FilterChip(
                                selected = deviceAlbumsColumns == cols,
                                onClick = { onDeviceAlbumsColumns(cols) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_edit_pins)) },
                    supportingContent = { Text(stringResource(R.string.settings_edit_pins_detail)) },
                    trailingContent = {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    modifier = Modifier.clickable(onClick = onOpenPinEditor),
                )
            }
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

            item { SettingsSection(stringResource(R.string.settings_section_tags)) }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_tags_default_sort),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val tagSorts = listOf(
                            "count" to stringResource(R.string.settings_tags_sort_count),
                            "name" to stringResource(R.string.settings_tags_sort_name),
                        )
                        tagSorts.forEach { (key, label) ->
                            FilterChip(
                                selected = tagDefaultSort == key,
                                onClick = { onTagDefaultSort(key) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
            item {
                SettingsSwitch(
                    title = stringResource(R.string.settings_tags_show_counts),
                    supporting = stringResource(R.string.settings_tags_show_counts_detail),
                    checked = tagShowCounts,
                    onCheckedChange = onTagShowCounts,
                )
            }

            item { SettingsSection(stringResource(R.string.settings_section_search)) }
            item {
                SettingsSwitch(
                    title = stringResource(R.string.settings_search_save_history),
                    supporting = stringResource(R.string.settings_search_save_history_detail),
                    checked = searchSaveHistory,
                    onCheckedChange = onSearchSaveHistory,
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_clear_search_history)) },
                    supportingContent = { Text(stringResource(R.string.settings_clear_search_history_detail)) },
                    modifier = Modifier.clickable { onClearSearchHistory() },
                )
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
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_viewer_quick_actions),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.settings_viewer_quick_actions_detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
