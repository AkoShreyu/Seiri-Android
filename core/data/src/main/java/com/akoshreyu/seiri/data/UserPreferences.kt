/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

data class LibraryPrefs(
    val hiddenFolders: Set<String>,
    val pinnedPaths: List<String>,
)

private val Context.seiriDataStore: DataStore<Preferences> by preferencesDataStore(name = "seiri_gallery")

class UserPreferences private constructor(
    private val resolve: () -> DataStore<Preferences>,
) {
    private val dataStore: DataStore<Preferences> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { resolve() }

    constructor(dataStore: DataStore<Preferences>) : this({ dataStore })

    constructor(context: Context) : this({ context.applicationContext.seiriDataStore })

    private val json = Json { ignoreUnknownKeys = true }
    private val listSerializer = ListSerializer(String.serializer())

    val showUntaggedCounts: Flow<Boolean> by lazy {
        dataStore.data.map { it[SHOW_UNTAGGED] == true }.distinctUntilChanged()
    }

    /** Missing means hold-to-select is enabled inside media grids. */
    val holdToSelect: Flow<Boolean> by lazy {
        dataStore.data.map { it[HOLD_TO_SELECT] ?: true }.distinctUntilChanged()
    }

    val albumSort: Flow<AlbumSort> by lazy {
        dataStore.data.map { AlbumSort.fromKey(it[ALBUM_SORT]) }.distinctUntilChanged()
    }

    val albumManualOrder: Flow<List<String>> by lazy {
        dataStore.data.map { prefs ->
            val raw = prefs[ALBUM_MANUAL_ORDER]
            if (raw.isNullOrBlank()) emptyList() else {
                runCatching { json.decodeFromString(listSerializer, raw) }.getOrDefault(emptyList())
            }
        }.distinctUntilChanged()
    }

    /** Missing means trash runs immediately. */
    val confirmTrash: Flow<Boolean> by lazy {
        dataStore.data.map { it[CONFIRM_TRASH] == true }.distinctUntilChanged()
    }

    val videoMuted: Flow<Boolean> by lazy {
        dataStore.data.map { it[VIDEO_MUTED] == true }.distinctUntilChanged()
    }

    val showTagCountBadges: Flow<Boolean> by lazy {
        dataStore.data.map { it[SHOW_TAG_BADGES] ?: false }.distinctUntilChanged()
    }

    val gridSpacingDp: Flow<Int> by lazy {
        dataStore.data.map { it[GRID_SPACING_DP] ?: 3 }.distinctUntilChanged()
    }

    val deviceAlbumsColumns: Flow<Int> by lazy {
        dataStore.data.map { it[DEVICE_ALBUMS_COLUMNS] ?: 2 }.distinctUntilChanged()
    }

    val albumGrouping: Flow<String> by lazy {
        dataStore.data.map { it[ALBUM_GROUPING] ?: "day" }.distinctUntilChanged()
    }

    val tagDefaultSort: Flow<String> by lazy {
        dataStore.data.map { it[TAG_DEFAULT_SORT] ?: "count" }.distinctUntilChanged()
    }

    val tagShowCounts: Flow<Boolean> by lazy {
        dataStore.data.map { it[TAG_SHOW_COUNTS] ?: true }.distinctUntilChanged()
    }

    /** Persisted set of collapsed category keys in the Tags tab. */
    val tagCollapsedCategories: Flow<Set<String>> by lazy {
        dataStore.data.map { it[TAG_COLLAPSED_CATEGORIES].orEmpty() }.distinctUntilChanged()
    }

    val tagGroupByCategory: Flow<Boolean> by lazy {
        dataStore.data.map { it[TAG_GROUP_BY_CATEGORY] ?: true }.distinctUntilChanged()
    }

    val searchSaveHistory: Flow<Boolean> by lazy {
        dataStore.data.map { it[SEARCH_SAVE_HISTORY] ?: true }.distinctUntilChanged()
    }

    val searchHistory: Flow<List<String>> by lazy {
        dataStore.data.map { prefs ->
            val raw = prefs[SEARCH_HISTORY]
            if (raw.isNullOrBlank()) emptyList() else {
                runCatching { json.decodeFromString(listSerializer, raw) }.getOrDefault(emptyList())
            }
        }.distinctUntilChanged()
    }

    val searchPinned: Flow<List<String>> by lazy {
        dataStore.data.map { prefs ->
            val raw = prefs[SEARCH_PINNED]
            if (raw.isNullOrBlank()) emptyList() else {
                runCatching { json.decodeFromString(listSerializer, raw) }.getOrDefault(emptyList())
            }
        }.distinctUntilChanged()
    }

    val themePalette: Flow<String> by lazy {
        dataStore.data.map { it[THEME_PALETTE] ?: "system" }.distinctUntilChanged()
    }

    val amoledBlack: Flow<Boolean> by lazy {
        dataStore.data.map { it[AMOLED_BLACK] == true }.distinctUntilChanged()
    }

    val themeMode: Flow<String> by lazy {
        dataStore.data.map { it[THEME_MODE] ?: "system" }.distinctUntilChanged()
    }

    val dynamicColor: Flow<Boolean> by lazy {
        dataStore.data.map { it[DYNAMIC_COLOR] ?: true }.distinctUntilChanged()
    }

    val viewerHideTitle: Flow<Boolean> by lazy {
        dataStore.data.map { it[VIEWER_HIDE_TITLE] ?: true }.distinctUntilChanged()
    }

    val viewerQuickActions: Flow<List<String>> by lazy {
        dataStore.data.map { prefs ->
            val raw = prefs[VIEWER_ACTIONS]
            if (raw.isNullOrBlank()) {
                DEFAULT_VIEWER_QUICK_ACTIONS
            } else {
                runCatching { json.decodeFromString(listSerializer, raw) }.getOrDefault(DEFAULT_VIEWER_QUICK_ACTIONS)
            }
        }.distinctUntilChanged()
    }

    val viewerOverflowActions: Flow<List<String>> by lazy {
        dataStore.data.map { prefs ->
            val raw = prefs[VIEWER_OVERFLOW_ACTIONS]
            val base = if (raw.isNullOrBlank()) {
                DEFAULT_VIEWER_OVERFLOW_ACTIONS
            } else {
                runCatching { json.decodeFromString(listSerializer, raw) }.getOrDefault(DEFAULT_VIEWER_OVERFLOW_ACTIONS)
            }
            val jsonAdded = prefs[VIEWER_JSON_ACTIONS_ADDED] == true
            val tagPcAdded = prefs[VIEWER_TAG_PC_ACTION_ADDED] == true
            if (jsonAdded && tagPcAdded) {
                base
            } else {
                val quickRaw = prefs[VIEWER_ACTIONS]
                val quick = if (quickRaw.isNullOrBlank()) {
                    DEFAULT_VIEWER_QUICK_ACTIONS
                } else {
                    runCatching { json.decodeFromString(listSerializer, quickRaw) }.getOrDefault(DEFAULT_VIEWER_QUICK_ACTIONS)
                }
                val toAdd = buildList {
                    if (!jsonAdded) addAll(NEW_VIEWER_JSON_ACTIONS)
                    if (!tagPcAdded) add(ACTION_TAG_ON_PC)
                }
                val missing = toAdd.filter { it !in quick && it !in base }
                if (missing.isEmpty()) base else base + missing
            }
        }.distinctUntilChanged()
    }

    val viewerInfoOrder: Flow<List<String>> by lazy {
        dataStore.data.map { prefs ->
            val raw = prefs[VIEWER_INFO_ORDER]
            if (raw.isNullOrBlank()) {
                DEFAULT_VIEWER_INFO_ORDER
            } else {
                val saved = runCatching { json.decodeFromString(listSerializer, raw) }
                    .getOrDefault(DEFAULT_VIEWER_INFO_ORDER)
                val kept = saved.filter { it in DEFAULT_VIEWER_INFO_ORDER }.distinct()
                val missing = DEFAULT_VIEWER_INFO_ORDER.filter { it !in kept }
                if (missing.isEmpty()) kept else kept + missing
            }
        }.distinctUntilChanged()
    }

    val viewerConfidenceStyle: Flow<String> by lazy {
        dataStore.data.map { prefs ->
            normalizeConfidenceStyle(prefs[VIEWER_CONFIDENCE_STYLE])
        }.distinctUntilChanged()
    }

    /** Whether confidence scores are shown in the viewer drawer (`true` by default). */
    val viewerConfidenceVisible: Flow<Boolean> by lazy {
        dataStore.data.map { prefs ->
            prefs[VIEWER_CONFIDENCE_VISIBLE] ?: true
        }.distinctUntilChanged()
    }

    /** Drawer tag sort mode: [TAG_SORT_ALPHA] (default) or [TAG_SORT_CONFIDENCE]. */
    val viewerTagSort: Flow<String> by lazy {
        dataStore.data.map { prefs ->
            if (prefs[VIEWER_TAG_SORT] == TAG_SORT_CONFIDENCE) TAG_SORT_CONFIDENCE else TAG_SORT_ALPHA
        }.distinctUntilChanged()
    }

    /** Collapsible details card position in the viewer drawer: [INFO_CARD_BOTTOM] (default) or [INFO_CARD_TOP]. */
    val viewerInfoCardPosition: Flow<String> by lazy {
        dataStore.data.map { prefs ->
            if (prefs[VIEWER_INFO_CARD_POSITION] == INFO_CARD_TOP) INFO_CARD_TOP else INFO_CARD_BOTTOM
        }.distinctUntilChanged()
    }

    val viewerHideInfoFilename: Flow<Boolean> by lazy {
        dataStore.data.map { it[VIEWER_HIDE_INFO_FILENAME] == true }.distinctUntilChanged()
    }

    /** Media-cell minimum in dp. Missing means [GRID_CELL_DEFAULT_DP]. */
    val gridCellDp: Flow<Int> by lazy {
        dataStore.data
            .map { prefs ->
                (prefs[GRID_CELL_DP] ?: GRID_CELL_DEFAULT_DP).coerceIn(GRID_CELL_MIN_DP, GRID_CELL_MAX_DP)
            }
            .distinctUntilChanged()
    }

    /** Third zoom level layout style: [ZOOMED_IN_RIVER] (default) or [ZOOMED_IN_MASONRY]. */
    val zoomedInLayout: Flow<String> by lazy {
        dataStore.data.map { it[ZOOMED_IN_LAYOUT] ?: ZOOMED_IN_RIVER }.distinctUntilChanged()
    }

    val startTab: Flow<String> by lazy {
        dataStore.data.map { prefs ->
            when (prefs[START_TAB]) {
                START_TAB_COLLECTIONS, START_TAB_TAGS, START_TAB_PHOTOS -> prefs[START_TAB]!!
                else -> START_TAB_PHOTOS
            }
        }.distinctUntilChanged()
    }

    val animatedImageControlsEnabled: Flow<Boolean> by lazy {
        dataStore.data.map { it[VIEWER_ANIMATED_CONTROLS] == true }.distinctUntilChanged()
    }

    val bridgeEnabled: Flow<Boolean> by lazy {
        dataStore.data.map { it[BRIDGE_ENABLED] == true }.distinctUntilChanged()
    }

    val bridgeWifiOnly: Flow<Boolean> by lazy {
        dataStore.data.map { it[BRIDGE_WIFI_ONLY] ?: true }.distinctUntilChanged()
    }

    val bridgeChargingOnly: Flow<Boolean> by lazy {
        dataStore.data.map { it[BRIDGE_CHARGING_ONLY] == true }.distinctUntilChanged()
    }

    val bridgeDefaultPcId: Flow<String?> by lazy {
        dataStore.data.map { it[BRIDGE_DEFAULT_PC_ID] }.distinctUntilChanged()
    }

    val bridgeRetagPolicy: Flow<String> by lazy {
        dataStore.data.map { if (it[BRIDGE_RETAG_POLICY] == "replace") "replace" else "merge" }.distinctUntilChanged()
    }

    val bridgeBackupDefault: Flow<Boolean> by lazy {
        dataStore.data.map { it[BRIDGE_BACKUP_DEFAULT] == true }.distinctUntilChanged()
    }

    val bridgeBackupAlbums: Flow<Set<String>> by lazy {
        dataStore.data.map { it[BRIDGE_BACKUP_ALBUMS].orEmpty() }.distinctUntilChanged()
    }

    suspend fun setBridgeEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            if (enabled) prefs[BRIDGE_ENABLED] = true else prefs.remove(BRIDGE_ENABLED)
        }
    }

    suspend fun setBridgeWifiOnly(wifiOnly: Boolean) {
        dataStore.edit { prefs ->
            if (wifiOnly) prefs.remove(BRIDGE_WIFI_ONLY) else prefs[BRIDGE_WIFI_ONLY] = false
        }
    }

    suspend fun setBridgeChargingOnly(chargingOnly: Boolean) {
        dataStore.edit { prefs ->
            if (chargingOnly) prefs[BRIDGE_CHARGING_ONLY] = true else prefs.remove(BRIDGE_CHARGING_ONLY)
        }
    }

    suspend fun setBridgeDefaultPcId(pcId: String?) {
        dataStore.edit { prefs ->
            if (pcId.isNullOrBlank()) prefs.remove(BRIDGE_DEFAULT_PC_ID) else prefs[BRIDGE_DEFAULT_PC_ID] = pcId
        }
    }

    suspend fun setBridgeRetagPolicy(policy: String) {
        dataStore.edit { prefs ->
            if (policy == "replace") prefs[BRIDGE_RETAG_POLICY] = "replace" else prefs.remove(BRIDGE_RETAG_POLICY)
        }
    }

    suspend fun setBridgeBackupDefault(enabled: Boolean) {
        dataStore.edit { prefs ->
            if (enabled) prefs[BRIDGE_BACKUP_DEFAULT] = true else prefs.remove(BRIDGE_BACKUP_DEFAULT)
        }
    }

    suspend fun setBridgeAlbumBackup(albumPath: String, enabled: Boolean) {
        val normalized = FolderRules.normalizeFolderPath(albumPath)
        if (normalized.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[BRIDGE_BACKUP_ALBUMS].orEmpty().toMutableSet()
            if (enabled) current.add(normalized) else current.remove(normalized)
            if (current.isEmpty()) prefs.remove(BRIDGE_BACKUP_ALBUMS) else prefs[BRIDGE_BACKUP_ALBUMS] = current
        }
    }

    suspend fun isAlbumBackupEnabled(albumPath: String): Boolean {
        val normalized = FolderRules.normalizeFolderPath(albumPath)
        val prefs = dataStore.data.first()
        if (prefs[BRIDGE_BACKUP_DEFAULT] == true) return true
        return normalized.isNotEmpty() && normalized in prefs[BRIDGE_BACKUP_ALBUMS].orEmpty()
    }

    suspend fun currentStartTab(): String = startTab.first()

    suspend fun setStartTab(tab: String) {
        val normalized = when (tab) {
            START_TAB_COLLECTIONS, START_TAB_TAGS -> tab
            else -> START_TAB_PHOTOS
        }
        dataStore.edit { prefs ->
            if (normalized == START_TAB_PHOTOS) prefs.remove(START_TAB) else prefs[START_TAB] = normalized
        }
    }

    suspend fun setAnimatedImageControlsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            if (enabled) prefs[VIEWER_ANIMATED_CONTROLS] = true else prefs.remove(VIEWER_ANIMATED_CONTROLS)
        }
    }

    suspend fun setZoomedInLayout(layout: String) {
        dataStore.edit { prefs ->
            if (layout == ZOOMED_IN_RIVER) prefs.remove(ZOOMED_IN_LAYOUT) else prefs[ZOOMED_IN_LAYOUT] = layout
        }
    }

    suspend fun currentLibraryPrefs(): LibraryPrefs = dataStore.data.first().toLibraryPrefs()

    suspend fun isInitialIndexComplete(): Boolean = dataStore.data.first()[INDEX_COMPLETE] == true

    suspend fun setInitialIndexComplete(done: Boolean) {
        dataStore.edit { prefs ->
            if (done) prefs[INDEX_COMPLETE] = true else prefs.remove(INDEX_COMPLETE)
        }
    }

    suspend fun setShowUntaggedCounts(show: Boolean) {
        dataStore.edit { prefs ->
            if (show) prefs[SHOW_UNTAGGED] = true else prefs.remove(SHOW_UNTAGGED)
        }
    }

    suspend fun setHoldToSelect(enabled: Boolean) {
        dataStore.edit { prefs ->
            if (enabled) prefs.remove(HOLD_TO_SELECT) else prefs[HOLD_TO_SELECT] = false
        }
    }

    suspend fun setAlbumSort(sort: AlbumSort) {
        dataStore.edit { prefs ->
            if (sort == AlbumSort.LastEdited) prefs.remove(ALBUM_SORT) else prefs[ALBUM_SORT] = sort.key
        }
    }

    suspend fun setAlbumManualOrder(paths: List<String>) {
        val cleaned = paths.map { FolderRules.normalizeFolderPath(it) }.filter { it.isNotEmpty() }.distinct()
        dataStore.edit { prefs ->
            if (cleaned.isEmpty()) prefs.remove(ALBUM_MANUAL_ORDER)
            else prefs[ALBUM_MANUAL_ORDER] = json.encodeToString(listSerializer, cleaned)
        }
    }

    suspend fun setConfirmTrash(confirm: Boolean) {
        dataStore.edit { prefs ->
            if (confirm) prefs[CONFIRM_TRASH] = true else prefs.remove(CONFIRM_TRASH)
        }
    }

    suspend fun setVideoMuted(muted: Boolean) {
        dataStore.edit { prefs ->
            if (muted) prefs[VIDEO_MUTED] = true else prefs.remove(VIDEO_MUTED)
        }
    }

    suspend fun setShowTagCountBadges(show: Boolean) {
        dataStore.edit { prefs ->
            if (show) prefs[SHOW_TAG_BADGES] = true else prefs.remove(SHOW_TAG_BADGES)
        }
    }

    suspend fun setGridSpacingDp(dp: Int) {
        dataStore.edit { prefs ->
            if (dp == 3) prefs.remove(GRID_SPACING_DP) else prefs[GRID_SPACING_DP] = dp
        }
    }

    suspend fun setDeviceAlbumsColumns(columns: Int) {
        dataStore.edit { prefs ->
            if (columns == 2) prefs.remove(DEVICE_ALBUMS_COLUMNS) else prefs[DEVICE_ALBUMS_COLUMNS] = columns.coerceIn(2, 3)
        }
    }

    suspend fun setAlbumGrouping(grouping: String) {
        dataStore.edit { prefs ->
            if (grouping == "day") prefs.remove(ALBUM_GROUPING) else prefs[ALBUM_GROUPING] = grouping
        }
    }

    suspend fun setTagDefaultSort(sort: String) {
        dataStore.edit { prefs ->
            if (sort == "count") prefs.remove(TAG_DEFAULT_SORT) else prefs[TAG_DEFAULT_SORT] = sort
        }
    }

    suspend fun setTagShowCounts(show: Boolean) {
        dataStore.edit { prefs ->
            if (show) prefs.remove(TAG_SHOW_COUNTS) else prefs[TAG_SHOW_COUNTS] = false
        }
    }

    suspend fun setTagCategoryCollapsed(category: String, collapsed: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[TAG_COLLAPSED_CATEGORIES].orEmpty().toMutableSet()
            if (collapsed) current += category else current -= category
            if (current.isEmpty()) prefs.remove(TAG_COLLAPSED_CATEGORIES) else prefs[TAG_COLLAPSED_CATEGORIES] = current
        }
    }

    suspend fun setTagGroupByCategory(group: Boolean) {
        dataStore.edit { prefs ->
            if (group) prefs.remove(TAG_GROUP_BY_CATEGORY) else prefs[TAG_GROUP_BY_CATEGORY] = false
        }
    }

    suspend fun setSearchSaveHistory(save: Boolean) {
        dataStore.edit { prefs ->
            if (save) prefs.remove(SEARCH_SAVE_HISTORY) else prefs[SEARCH_SAVE_HISTORY] = false
        }
    }

    suspend fun addSearchHistory(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        dataStore.edit { prefs ->
            if (prefs[SEARCH_SAVE_HISTORY] == false) return@edit
            val raw = prefs[SEARCH_HISTORY]
            val current = if (raw.isNullOrBlank()) mutableListOf() else {
                runCatching { json.decodeFromString(listSerializer, raw).toMutableList() }.getOrDefault(mutableListOf())
            }
            current.remove(trimmed)
            current.add(0, trimmed)
            val trimmedList = current.take(20)
            prefs[SEARCH_HISTORY] = json.encodeToString(listSerializer, trimmedList)
        }
    }

    suspend fun clearSearchHistory() {
        dataStore.edit { prefs ->
            prefs.remove(SEARCH_HISTORY)
        }
    }

    suspend fun removeSearchHistory(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        dataStore.edit { prefs ->
            val raw = prefs[SEARCH_HISTORY] ?: return@edit
            val current = runCatching { json.decodeFromString(listSerializer, raw).toMutableList() }.getOrNull() ?: return@edit
            if (current.remove(trimmed)) {
                prefs[SEARCH_HISTORY] = json.encodeToString(listSerializer, current)
            }
        }
    }

    suspend fun pinSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        dataStore.edit { prefs ->
            val raw = prefs[SEARCH_PINNED]
            val current = if (raw.isNullOrBlank()) mutableListOf() else {
                runCatching { json.decodeFromString(listSerializer, raw).toMutableList() }.getOrDefault(mutableListOf())
            }
            current.remove(trimmed)
            current.add(0, trimmed)
            prefs[SEARCH_PINNED] = json.encodeToString(listSerializer, current.take(30))
        }
    }

    suspend fun unpinSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        dataStore.edit { prefs ->
            val raw = prefs[SEARCH_PINNED] ?: return@edit
            val current = runCatching { json.decodeFromString(listSerializer, raw).toMutableList() }.getOrNull() ?: return@edit
            if (current.remove(trimmed)) {
                prefs[SEARCH_PINNED] = json.encodeToString(listSerializer, current)
            }
        }
    }

    suspend fun setThemePalette(palette: String) {
        dataStore.edit { prefs ->
            if (palette == "system") prefs.remove(THEME_PALETTE) else prefs[THEME_PALETTE] = palette
        }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        dataStore.edit { prefs ->
            if (!enabled) prefs.remove(AMOLED_BLACK) else prefs[AMOLED_BLACK] = true
        }
    }

    suspend fun setThemeMode(mode: String) {
        dataStore.edit { prefs ->
            if (mode == "system") prefs.remove(THEME_MODE) else prefs[THEME_MODE] = mode
        }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { prefs ->
            if (enabled) prefs.remove(DYNAMIC_COLOR) else prefs[DYNAMIC_COLOR] = false
        }
    }

    suspend fun setViewerQuickActions(actions: List<String>) {
        dataStore.edit { prefs ->
            prefs[VIEWER_ACTIONS] = json.encodeToString(listSerializer, actions)
            prefs[VIEWER_JSON_ACTIONS_ADDED] = true
            prefs[VIEWER_TAG_PC_ACTION_ADDED] = true
        }
    }

    suspend fun setViewerOverflowActions(actions: List<String>) {
        dataStore.edit { prefs ->
            prefs[VIEWER_OVERFLOW_ACTIONS] = json.encodeToString(listSerializer, actions)
            prefs[VIEWER_JSON_ACTIONS_ADDED] = true
            prefs[VIEWER_TAG_PC_ACTION_ADDED] = true
        }
    }

    suspend fun setViewerHideTitle(hide: Boolean) {
        dataStore.edit { prefs ->
            if (hide) prefs.remove(VIEWER_HIDE_TITLE) else prefs[VIEWER_HIDE_TITLE] = false
        }
    }

    suspend fun setViewerInfoOrder(order: List<String>) {
        dataStore.edit { prefs ->
            prefs[VIEWER_INFO_ORDER] = json.encodeToString(listSerializer, order)
        }
    }

    suspend fun resetViewerActionsToDefault() {
        dataStore.edit { prefs ->
            prefs.remove(VIEWER_ACTIONS)
            prefs.remove(VIEWER_OVERFLOW_ACTIONS)
            prefs[VIEWER_JSON_ACTIONS_ADDED] = true
            prefs[VIEWER_TAG_PC_ACTION_ADDED] = true
        }
    }

    suspend fun resetViewerInfoOrderToDefault() {
        dataStore.edit { prefs ->
            prefs.remove(VIEWER_INFO_ORDER)
        }
    }

    suspend fun setViewerHideInfoFilename(hide: Boolean) {
        dataStore.edit { prefs ->
            if (hide) prefs[VIEWER_HIDE_INFO_FILENAME] = true else prefs.remove(VIEWER_HIDE_INFO_FILENAME)
        }
    }

    suspend fun setViewerConfidenceStyle(style: String) {
        val normalized = normalizeConfidenceStyle(style)
        dataStore.edit { prefs ->
            if (normalized == CONFIDENCE_PERCENT) {
                prefs.remove(VIEWER_CONFIDENCE_STYLE)
            } else {
                prefs[VIEWER_CONFIDENCE_STYLE] = normalized
            }
        }
    }

    suspend fun setViewerConfidenceVisible(visible: Boolean) {
        dataStore.edit { prefs ->
            if (visible) prefs.remove(VIEWER_CONFIDENCE_VISIBLE) else prefs[VIEWER_CONFIDENCE_VISIBLE] = false
        }
    }

    suspend fun setViewerTagSort(sort: String) {
        dataStore.edit { prefs ->
            if (sort == TAG_SORT_CONFIDENCE) prefs[VIEWER_TAG_SORT] = TAG_SORT_CONFIDENCE else prefs.remove(VIEWER_TAG_SORT)
        }
    }

    suspend fun setViewerInfoCardPosition(position: String) {
        dataStore.edit { prefs ->
            if (position == INFO_CARD_TOP) prefs[VIEWER_INFO_CARD_POSITION] = INFO_CARD_TOP else prefs.remove(VIEWER_INFO_CARD_POSITION)
        }
    }

    suspend fun setGridCellDp(dp: Int) {
        val clamped = dp.coerceIn(GRID_CELL_MIN_DP, GRID_CELL_MAX_DP)
        dataStore.edit { prefs ->
            if (clamped == GRID_CELL_DEFAULT_DP) prefs.remove(GRID_CELL_DP) else prefs[GRID_CELL_DP] = clamped
        }
    }

    val pinnedPaths: Flow<List<String>> by lazy {
        dataStore.data.map { decodePinned(it[PINNED_KEY]) }.distinctUntilChanged()
    }

    /**
     * Ordered Collections pins. Null until the user edits the row; an empty list is an explicit clear.
     * Tokens are [HomePins.encode].
     */
    val homePins: Flow<List<String>?> by lazy {
        dataStore.data
            .map { prefs -> prefs[HOME_PINS]?.let(::decodeHomePinRaw) }
            .distinctUntilChanged()
    }

    val updateAutoCheck: Flow<Boolean> by lazy {
        dataStore.data.map { it[UPDATE_AUTO_CHECK] ?: true }.distinctUntilChanged()
    }

    val updateIncludePrereleases: Flow<Boolean> by lazy {
        dataStore.data.map { it[UPDATE_INCLUDE_PRERELEASES] ?: false }.distinctUntilChanged()
    }

    val updateLastCheckAt: Flow<Long> by lazy {
        dataStore.data.map { it[UPDATE_LAST_CHECK_AT] ?: 0L }.distinctUntilChanged()
    }

    val updateLastEtag: Flow<String?> by lazy {
        dataStore.data.map { it[UPDATE_LAST_ETAG] }.distinctUntilChanged()
    }

    val updateCachedReleaseJson: Flow<String?> by lazy {
        dataStore.data.map { it[UPDATE_CACHED_RELEASE_JSON] }.distinctUntilChanged()
    }

    val updateDismissedTag: Flow<String?> by lazy {
        dataStore.data.map { it[UPDATE_DISMISSED_TAG] }.distinctUntilChanged()
    }

    val updateDismissedAt: Flow<Long> by lazy {
        dataStore.data.map { it[UPDATE_DISMISSED_AT] ?: 0L }.distinctUntilChanged()
    }

    val updateInstalledFromVersion: Flow<String?> by lazy {
        dataStore.data.map { it[UPDATE_INSTALLED_FROM_VERSION] }.distinctUntilChanged()
    }

    suspend fun setUpdateAutoCheck(enabled: Boolean) {
        dataStore.edit { prefs ->
            if (enabled) prefs.remove(UPDATE_AUTO_CHECK) else prefs[UPDATE_AUTO_CHECK] = false
        }
    }

    suspend fun setUpdateIncludePrereleases(include: Boolean) {
        dataStore.edit { prefs ->
            if (include) prefs[UPDATE_INCLUDE_PRERELEASES] = true else prefs.remove(UPDATE_INCLUDE_PRERELEASES)
            prefs.remove(UPDATE_LAST_ETAG)
            prefs.remove(UPDATE_CACHED_RELEASE_JSON)
            prefs.remove(UPDATE_LAST_CHECK_AT)
        }
    }

    suspend fun recordUpdateCheck(checkedAtMillis: Long, etag: String?, cachedReleaseJson: String?) {
        dataStore.edit { prefs ->
            prefs[UPDATE_LAST_CHECK_AT] = checkedAtMillis
            if (etag.isNullOrBlank()) prefs.remove(UPDATE_LAST_ETAG) else prefs[UPDATE_LAST_ETAG] = etag
            if (cachedReleaseJson.isNullOrBlank()) {
                prefs.remove(UPDATE_CACHED_RELEASE_JSON)
            } else {
                prefs[UPDATE_CACHED_RELEASE_JSON] = cachedReleaseJson
            }
        }
    }

    suspend fun touchUpdateCheckTime(checkedAtMillis: Long) {
        dataStore.edit { prefs ->
            prefs[UPDATE_LAST_CHECK_AT] = checkedAtMillis
        }
    }

    suspend fun dismissUpdateBanner(tag: String, dismissedAtMillis: Long) {
        dataStore.edit { prefs ->
            prefs[UPDATE_DISMISSED_TAG] = tag
            prefs[UPDATE_DISMISSED_AT] = dismissedAtMillis
        }
    }

    suspend fun setUpdateInstalledFromVersion(version: String?) {
        dataStore.edit { prefs ->
            if (version.isNullOrBlank()) {
                prefs.remove(UPDATE_INSTALLED_FROM_VERSION)
            } else {
                prefs[UPDATE_INSTALLED_FROM_VERSION] = version
            }
        }
    }

    suspend fun setHomePins(pins: List<HomePin>) {
        dataStore.edit { prefs -> writeHomePins(prefs, pins) }
    }

    suspend fun currentHomePins(): List<HomePin>? = dataStore.data.first().let { prefs ->
        if (HOME_PINS !in prefs) null else HomePins.decodeAll(decodeHomePinRaw(prefs[HOME_PINS].orEmpty()))
    }

    suspend fun hideFolder(path: String) {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return
        dataStore.edit { prefs ->
            val hidden = prefs[HIDDEN_KEY].orEmpty().toMutableSet()
            hidden += folder
            prefs[HIDDEN_KEY] = hidden
            val pinned = decodePinned(prefs[PINNED_KEY]).filter { it != folder }
            writePinned(prefs, pinned)
            if (HOME_PINS in prefs) {
                writeHomePins(prefs, HomePins.withoutFolder(readHomePins(prefs), folder))
            }
        }
    }

    suspend fun unhideFolder(path: String) {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return
        dataStore.edit { prefs ->
            val hidden = prefs[HIDDEN_KEY].orEmpty().toMutableSet()
            hidden.remove(folder)
            if (hidden.isEmpty()) prefs.remove(HIDDEN_KEY) else prefs[HIDDEN_KEY] = hidden
        }
    }

    /** Keeps hide, pin, and backup-originals attached when a folder path changes, including nested paths. */
    suspend fun rewriteFolder(from: String, to: String) {
        val source = FolderRules.normalizeFolderPath(from)
        val dest = FolderRules.normalizeFolderPath(to)
        if (source.isEmpty() || dest.isEmpty() || source == dest) return
        dataStore.edit { prefs ->
            val hidden = prefs[HIDDEN_KEY].orEmpty().map { FolderRules.rewriteRoot(it, source, dest) }.toSet()
            if (hidden.isEmpty()) prefs.remove(HIDDEN_KEY) else prefs[HIDDEN_KEY] = hidden
            val pinned = decodePinned(prefs[PINNED_KEY]).map { FolderRules.rewriteRoot(it, source, dest) }.distinct()
            writePinned(prefs, pinned)
            if (HOME_PINS in prefs) {
                writeHomePins(prefs, HomePins.rewriteFolder(readHomePins(prefs), source, dest))
            }
            val backups = prefs[BRIDGE_BACKUP_ALBUMS].orEmpty().map { FolderRules.rewriteRoot(it, source, dest) }.toSet()
            if (backups.isEmpty()) prefs.remove(BRIDGE_BACKUP_ALBUMS) else prefs[BRIDGE_BACKUP_ALBUMS] = backups
        }
    }

    suspend fun setPinned(path: String, pinned: Boolean) {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return
        dataStore.edit { prefs ->
            val current = decodePinned(prefs[PINNED_KEY]).toMutableList()
            current.remove(folder)
            if (pinned) current.add(folder)
            writePinned(prefs, current)
            if (HOME_PINS in prefs) {
                val pin = HomePin.Folder(folder)
                val home = readHomePins(prefs).filterNot { it == pin }
                writeHomePins(prefs, if (pinned) home + pin else home)
            }
        }
    }

    private fun Preferences.toLibraryPrefs(): LibraryPrefs = LibraryPrefs(
        hiddenFolders = this[HIDDEN_KEY].orEmpty().map(FolderRules::normalizeFolderPath).filter { it.isNotEmpty() }.toSet(),
        pinnedPaths = decodePinned(this[PINNED_KEY]),
    )

    private fun decodePinned(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val decoded = runCatching { json.decodeFromString(listSerializer, raw) }.getOrDefault(emptyList())
        return decoded.map(FolderRules::normalizeFolderPath).filter { it.isNotEmpty() }.distinct()
    }

    private fun writePinned(prefs: androidx.datastore.preferences.core.MutablePreferences, paths: List<String>) {
        if (paths.isEmpty()) prefs.remove(PINNED_KEY) else prefs[PINNED_KEY] = json.encodeToString(listSerializer, paths)
    }

    private fun decodeHomePinRaw(raw: String): List<String> =
        runCatching { json.decodeFromString(listSerializer, raw) }.getOrDefault(emptyList())

    private fun readHomePins(prefs: Preferences): List<HomePin> =
        HomePins.decodeAll(decodeHomePinRaw(prefs[HOME_PINS].orEmpty()))

    private fun writeHomePins(prefs: androidx.datastore.preferences.core.MutablePreferences, pins: List<HomePin>) {
        prefs[HOME_PINS] = json.encodeToString(listSerializer, HomePins.encodeAll(pins))
    }

    companion object {
        const val GRID_CELL_DEFAULT_DP = 100
        const val GRID_CELL_MIN_DP = 72
        const val GRID_CELL_MAX_DP = 220
        const val ZOOMED_IN_RIVER = "river"
        const val ZOOMED_IN_MASONRY = "masonry"
        const val START_TAB_PHOTOS = "photos"
        const val START_TAB_COLLECTIONS = "collections"
        const val START_TAB_TAGS = "tags"

        const val MAX_VIEWER_QUICK_ACTIONS = 5
        const val ACTION_TAG_ON_PC = "tag_on_pc"
        private val NEW_VIEWER_JSON_ACTIONS = listOf("copy_json", "clear_tags")
        val ALL_VIEWER_ACTIONS = listOf("share", "favorite", "delete", "copy", "move", "edit", "set_as", "info", "rename", "copy_json", "clear_tags", ACTION_TAG_ON_PC)
        val DEFAULT_VIEWER_QUICK_ACTIONS = listOf("share", "favorite", "delete", "copy")
        val DEFAULT_VIEWER_OVERFLOW_ACTIONS = listOf("move", "edit", "set_as", "info", "rename", "copy_json", "clear_tags", ACTION_TAG_ON_PC)
        val DEFAULT_VIEWER_INFO_ORDER = listOf("info", "rating", "artist", "franchise", "characters", "meta", "general", "details")

        const val CONFIDENCE_PERCENT = "percent"
        const val CONFIDENCE_DECIMAL = "decimal"
        const val CONFIDENCE_BAR = "bar"
        const val CONFIDENCE_HIDDEN = "hidden"

        const val TAG_SORT_ALPHA = "alpha"
        const val TAG_SORT_CONFIDENCE = "confidence"

        const val INFO_CARD_BOTTOM = "bottom"
        const val INFO_CARD_TOP = "top"

        private fun normalizeConfidenceStyle(raw: String?): String = when (raw) {
            CONFIDENCE_DECIMAL, CONFIDENCE_BAR, CONFIDENCE_HIDDEN -> raw
            else -> CONFIDENCE_PERCENT
        }

        private val ZOOMED_IN_LAYOUT = stringPreferencesKey("zoomed_in_layout")
        private val HIDDEN_KEY = stringSetPreferencesKey("hidden_folders")
        private val PINNED_KEY = stringPreferencesKey("pinned_albums")
        private val SHOW_UNTAGGED = booleanPreferencesKey("show_untagged_counts")
        private val CONFIRM_TRASH = booleanPreferencesKey("confirm_trash")
        private val VIDEO_MUTED = booleanPreferencesKey("video_muted")
        private val SHOW_TAG_BADGES = booleanPreferencesKey("show_tag_count_badges")
        private val GRID_SPACING_DP = intPreferencesKey("grid_spacing_dp")
        private val DEVICE_ALBUMS_COLUMNS = intPreferencesKey("device_albums_columns")
        private val ALBUM_GROUPING = stringPreferencesKey("album_grouping")
        private val TAG_DEFAULT_SORT = stringPreferencesKey("tag_default_sort")
        private val TAG_SHOW_COUNTS = booleanPreferencesKey("tag_show_counts")
        private val TAG_COLLAPSED_CATEGORIES = stringSetPreferencesKey("tag_collapsed_categories")
        private val TAG_GROUP_BY_CATEGORY = booleanPreferencesKey("tag_group_by_category")
        private val SEARCH_SAVE_HISTORY = booleanPreferencesKey("search_save_history")
        private val SEARCH_HISTORY = stringPreferencesKey("search_history")
        private val SEARCH_PINNED = stringPreferencesKey("search_pinned")
        private val THEME_PALETTE = stringPreferencesKey("theme_palette")
        private val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val VIEWER_ACTIONS = stringPreferencesKey("viewer_quick_actions")
        private val VIEWER_OVERFLOW_ACTIONS = stringPreferencesKey("viewer_overflow_actions")
        private val VIEWER_JSON_ACTIONS_ADDED = booleanPreferencesKey("viewer_json_actions_added")
        private val VIEWER_TAG_PC_ACTION_ADDED = booleanPreferencesKey("viewer_tag_pc_action_added")
        private val VIEWER_HIDE_TITLE = booleanPreferencesKey("viewer_hide_title")
        private val VIEWER_HIDE_INFO_FILENAME = booleanPreferencesKey("viewer_hide_info_filename")
        private val VIEWER_INFO_ORDER = stringPreferencesKey("viewer_info_order")
        private val VIEWER_CONFIDENCE_STYLE = stringPreferencesKey("viewer_confidence_style")
        private val VIEWER_CONFIDENCE_VISIBLE = booleanPreferencesKey("viewer_confidence_visible")
        private val VIEWER_TAG_SORT = stringPreferencesKey("viewer_tag_sort")
        private val VIEWER_INFO_CARD_POSITION = stringPreferencesKey("viewer_info_card_position")
        private val VIEWER_ANIMATED_CONTROLS = booleanPreferencesKey("viewer_animated_controls")
        private val START_TAB = stringPreferencesKey("start_tab")
        private val HOLD_TO_SELECT = booleanPreferencesKey("hold_to_select")
        private val ALBUM_SORT = stringPreferencesKey("album_sort")
        private val ALBUM_MANUAL_ORDER = stringPreferencesKey("album_manual_order")
        private val GRID_CELL_DP = intPreferencesKey("grid_cell_dp")
        private val INDEX_COMPLETE = booleanPreferencesKey("initial_index_complete")
        private val HOME_PINS = stringPreferencesKey("home_pins")
        private val BRIDGE_ENABLED = booleanPreferencesKey("bridge_enabled")
        private val BRIDGE_WIFI_ONLY = booleanPreferencesKey("bridge_wifi_only")
        private val BRIDGE_CHARGING_ONLY = booleanPreferencesKey("bridge_charging_only")
        private val BRIDGE_DEFAULT_PC_ID = stringPreferencesKey("bridge_default_pc_id")
        private val BRIDGE_RETAG_POLICY = stringPreferencesKey("bridge_retag_policy")
        private val BRIDGE_BACKUP_DEFAULT = booleanPreferencesKey("bridge_backup_default")
        private val BRIDGE_BACKUP_ALBUMS = stringSetPreferencesKey("bridge_backup_albums")
        private val UPDATE_AUTO_CHECK = booleanPreferencesKey("update_auto_check")
        private val UPDATE_INCLUDE_PRERELEASES = booleanPreferencesKey("update_include_prereleases")
        private val UPDATE_LAST_CHECK_AT = longPreferencesKey("update_last_check_at")
        private val UPDATE_LAST_ETAG = stringPreferencesKey("update_last_etag")
        private val UPDATE_CACHED_RELEASE_JSON = stringPreferencesKey("update_cached_release_json")
        private val UPDATE_DISMISSED_TAG = stringPreferencesKey("update_dismissed_tag")
        private val UPDATE_DISMISSED_AT = longPreferencesKey("update_dismissed_at")
        private val UPDATE_INSTALLED_FROM_VERSION = stringPreferencesKey("update_installed_from_version")
    }
}
