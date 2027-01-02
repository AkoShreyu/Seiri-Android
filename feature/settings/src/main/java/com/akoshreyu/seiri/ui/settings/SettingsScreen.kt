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

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.data.AlbumSort
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.R as UiR
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val preferences: UserPreferences) : ViewModel() {
    val themePalette: StateFlow<String> = preferences.themePalette
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "system")

    val amoledBlack: StateFlow<Boolean> = preferences.amoledBlack
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val themeMode: StateFlow<String> = preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "system")

    val dynamicColor: StateFlow<Boolean> = preferences.dynamicColor
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val gridSpacingDp: StateFlow<Int> = preferences.gridSpacingDp
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences.GRID_SPACING_DEFAULT_DP)

    val gridCellDp: StateFlow<Int> = preferences.gridCellDp
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences.GRID_CELL_DEFAULT_DP)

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

    val tagGroupByCategory: StateFlow<Boolean> = preferences.tagGroupByCategory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val searchSaveHistory: StateFlow<Boolean> = preferences.searchSaveHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val videoMuted: StateFlow<Boolean> = preferences.videoMuted
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val confirmTrash: StateFlow<Boolean> = preferences.confirmTrash
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val holdToSelect: StateFlow<Boolean> = preferences.holdToSelect
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val albumSort: StateFlow<AlbumSort> = preferences.albumSort
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumSort.LastEdited)

    val viewerQuickActions: StateFlow<List<String>> = preferences.viewerQuickActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences.DEFAULT_VIEWER_QUICK_ACTIONS)

    val viewerOverflowActions: StateFlow<List<String>> = preferences.viewerOverflowActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences.DEFAULT_VIEWER_OVERFLOW_ACTIONS)

    val viewerHideTitle: StateFlow<Boolean> = preferences.viewerHideTitle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val viewerHideInfoFilename: StateFlow<Boolean> = preferences.viewerHideInfoFilename
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val viewerInfoOrder: StateFlow<List<String>> = preferences.viewerInfoOrder
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences.DEFAULT_VIEWER_INFO_ORDER)

    val viewerConfidenceStyle: StateFlow<String> = preferences.viewerConfidenceStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences.CONFIDENCE_PERCENT)

    val viewerInfoCardPosition: StateFlow<String> = preferences.viewerInfoCardPosition
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences.INFO_CARD_BOTTOM)

    val zoomedInLayout: StateFlow<String> = preferences.zoomedInLayout
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences.ZOOMED_IN_RIVER)

    val startTab: StateFlow<String> = preferences.startTab
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences.START_TAB_PHOTOS)

    val animatedImageControlsEnabled: StateFlow<Boolean> = preferences.animatedImageControlsEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setStartTab(tab: String) {
        viewModelScope.launch { preferences.setStartTab(tab) }
    }

    fun setAnimatedImageControlsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAnimatedImageControlsEnabled(enabled) }
    }

    fun setThemePalette(palette: String) {
        viewModelScope.launch { preferences.setThemePalette(palette) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { preferences.setAmoledBlack(enabled) }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColor(enabled) }
    }

    fun setGridSpacingDp(dp: Int) {
        viewModelScope.launch { preferences.setGridSpacingDp(dp) }
    }

    fun setGridCellDp(dp: Int) {
        viewModelScope.launch { preferences.setGridCellDp(dp) }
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

    fun setTagGroupByCategory(group: Boolean) {
        viewModelScope.launch { preferences.setTagGroupByCategory(group) }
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

    fun setHoldToSelect(enabled: Boolean) {
        viewModelScope.launch { preferences.setHoldToSelect(enabled) }
    }

    fun setZoomedInLayout(layout: String) {
        viewModelScope.launch { preferences.setZoomedInLayout(layout) }
    }

    fun setViewerHideTitle(hide: Boolean) {
        viewModelScope.launch { preferences.setViewerHideTitle(hide) }
    }

    fun setViewerHideInfoFilename(hide: Boolean) {
        viewModelScope.launch { preferences.setViewerHideInfoFilename(hide) }
    }

    fun setViewerConfidenceStyle(style: String) {
        viewModelScope.launch { preferences.setViewerConfidenceStyle(style) }
    }

    fun setViewerInfoCardPosition(position: String) {
        viewModelScope.launch { preferences.setViewerInfoCardPosition(position) }
    }

    fun setViewerQuickActions(actions: List<String>) {
        viewModelScope.launch { preferences.setViewerQuickActions(actions) }
    }

    fun setViewerOverflowActions(actions: List<String>) {
        viewModelScope.launch { preferences.setViewerOverflowActions(actions) }
    }

    fun resetViewerActions() {
        viewModelScope.launch { preferences.resetViewerActionsToDefault() }
    }

    fun setViewerInfoOrder(order: List<String>) {
        viewModelScope.launch { preferences.setViewerInfoOrder(order) }
    }

    fun resetViewerInfoOrder() {
        viewModelScope.launch { preferences.resetViewerInfoOrderToDefault() }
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

/**
 * Main Settings Overview Screen listing the 8 sub-menus.
 */
@Composable
fun SettingsScreen(
    onNavigateToAppearance: () -> Unit,
    onNavigateToPhotos: () -> Unit,
    onNavigateToCollections: () -> Unit,
    onNavigateToTags: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToViewer: () -> Unit,
    onNavigateToMisc: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToBridge: () -> Unit = {},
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            item {
                SettingsCardGroup(title = "CUSTOMIZATION & BEHAVIOR") {
                    SettingsNavItem(
                        title = stringResource(R.string.settings_section_appearance),
                        summary = "Theme mode, pure black, color palette, grid spacing",
                        icon = Icons.Outlined.Palette,
                        onClick = onNavigateToAppearance,
                    )
                    SettingsDivider()
                    SettingsNavItem(
                        title = stringResource(R.string.settings_section_photos),
                        summary = "Zoomed-in layout, grouping, metadata badges",
                        icon = Icons.Outlined.PhotoLibrary,
                        onClick = onNavigateToPhotos,
                    )
                    SettingsDivider()
                    SettingsNavItem(
                        title = stringResource(R.string.settings_section_collections),
                        summary = "Device album columns, pinned folders, hidden folders",
                        icon = Icons.Outlined.CollectionsBookmark,
                        onClick = onNavigateToCollections,
                    )
                    SettingsDivider()
                    SettingsNavItem(
                        title = stringResource(R.string.settings_section_tags),
                        summary = "Tag sorting, count badges, category colors",
                        icon = Icons.Outlined.Tag,
                        onClick = onNavigateToTags,
                    )
                    SettingsDivider()
                    SettingsNavItem(
                        title = stringResource(R.string.settings_section_search),
                        summary = "Search history, operators & syntax tips",
                        icon = Icons.Outlined.Search,
                        onClick = onNavigateToSearch,
                    )
                    SettingsDivider()
                    SettingsNavItem(
                        title = stringResource(R.string.settings_section_viewer),
                        summary = "Mute videos, trash confirmation, quick actions",
                        icon = Icons.Outlined.Visibility,
                        onClick = onNavigateToViewer,
                    )
                }
            }

            item {
                SettingsCardGroup(title = "SYSTEM & APP") {
                    SettingsNavItem(
                        title = stringResource(R.string.settings_section_bridge),
                        summary = stringResource(R.string.settings_section_bridge_summary),
                        icon = Icons.Outlined.Computer,
                        onClick = onNavigateToBridge,
                    )
                    SettingsDivider()
                    SettingsNavItem(
                        title = stringResource(R.string.settings_section_misc),
                        summary = "Permissions, library stats, cache & maintenance",
                        icon = Icons.Outlined.Build,
                        onClick = onNavigateToMisc,
                    )
                    SettingsDivider()
                    SettingsNavItem(
                        title = stringResource(R.string.settings_section_about),
                        summary = "Seiri Gallery • Crafted by AkoShreyu",
                        icon = Icons.Outlined.Info,
                        onClick = onNavigateToAbout,
                    )
                }
            }

            item {
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}
