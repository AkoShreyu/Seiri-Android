/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.automirrored.outlined.LabelOff
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.albums.R
import com.akoshreyu.seiri.bridge.BridgeController
import com.akoshreyu.seiri.bridge.BridgeJobState
import com.akoshreyu.seiri.bridge.BridgeProgressUi
import com.akoshreyu.seiri.data.Album
import com.akoshreyu.seiri.data.AlbumSelection
import com.akoshreyu.seiri.data.AlbumSort
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.HomePin
import com.akoshreyu.seiri.data.HomePins
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.data.IndexStatus
import com.akoshreyu.seiri.data.ItemActionController
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.update.AvailableUpdate
import com.akoshreyu.seiri.ui.AlbumSelectionBar
import com.akoshreyu.seiri.ui.ClearSelectionOnBack
import com.akoshreyu.seiri.ui.FileActionHost
import com.akoshreyu.seiri.ui.HomeProgressBar
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.ReorderableListItem
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.ui.SeiriBrandHeader
import com.akoshreyu.seiri.ui.SeiriCircularProgressIndicator
import com.akoshreyu.seiri.ui.SeiriLoadingIndicator
import com.akoshreyu.seiri.ui.TrashConfirmDialog
import com.akoshreyu.seiri.ui.text
import com.akoshreyu.seiri.ui.trashNeedsConfirm
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ShortcutUi(
    val key: String,
    val title: AlbumTitle,
    val count: Int,
    val cover: MediaItem?,
)

data class AlbumsHomeUiState(
    val loading: Boolean,
    val shortcuts: List<ShortcutUi>,
    val albums: List<Album>,
    val pinnedPaths: Set<String>,
    val homePins: List<com.akoshreyu.seiri.data.HomePin>? = null,
    val hiddenFolders: Set<String> = emptySet(),
    val albumSort: AlbumSort = AlbumSort.LastEdited,
    val albumManualOrder: List<String> = emptyList(),
    val indexStatus: IndexStatus = IndexStatus.Idle,
    val showUntaggedCounts: Boolean = false,
    val refreshing: Boolean = false,
    val bridgeEnabled: Boolean = false,
    val bridgeProgress: BridgeProgressUi? = null,
    val availableUpdate: AvailableUpdate? = null,
)

class AlbumsViewModel(
    private val repository: MediaRepository,
    private val preferences: UserPreferences,
    private val bridge: BridgeController? = null,
) : ViewModel() {
    private val selectionState = MutableStateFlow(AlbumSelection())
    val selection: StateFlow<AlbumSelection> = selectionState.asStateFlow()
    private val actions = ItemActionController(repository, viewModelScope, onChanged = ::clearSelection)
    val actionPrompts = actions.prompts

    private val tagChoicesState = MutableStateFlow<List<HomePin.Tag>>(emptyList())
    val tagChoices: StateFlow<List<HomePin.Tag>> = tagChoicesState.asStateFlow()
    private var pinTagQuery: Job? = null

    val uiState: StateFlow<AlbumsHomeUiState> = combine(
        repository.browse,
        repository.indexStatus,
        repository.untaggedCounts,
        repository.refreshing,
        combine(
            preferences.showUntaggedCounts,
            preferences.homePins,
            preferences.albumSort,
            preferences.albumManualOrder,
            combine(
                repository.hiddenFolders,
                bridge?.bridgeEnabled ?: flowOf(false),
                bridge?.activeProgress ?: flowOf(null),
            ) { hidden, bridgeEnabled, bridgeProgress -> Triple(hidden, bridgeEnabled, bridgeProgress) },
        ) { showUntagged, pins, sort, manualOrder, extra ->
            HomeExtraPrefs(showUntagged, pins, extra.first, sort, manualOrder, extra.second, extra.third)
        },
    ) { browse, status, untagged, refreshing, prefs ->
        mapLibrary(browse, status, untagged).copy(
            showUntaggedCounts = prefs.showUntagged,
            refreshing = refreshing,
            homePins = HomePins.resolve(prefs.pins, browse.pinnedPaths),
            hiddenFolders = prefs.hiddenFolders,
            albumSort = prefs.albumSort,
            albumManualOrder = prefs.albumManualOrder,
            bridgeEnabled = prefs.bridgeEnabled,
            bridgeProgress = prefs.bridgeProgress,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        mapLibrary(repository.browse.value, repository.indexStatus.value, repository.untaggedCounts.value),
    )

    fun longPress(path: String) {
        selectionState.update { it.longPress(path) }
    }

    fun toggle(path: String) {
        selectionState.update { it.tap(path) }
    }

    fun clearSelection() {
        selectionState.value = AlbumSelection()
    }

    fun requestMove() = actions.requestMoveFolders(selectionState.value.paths)

    fun requestCopy() = actions.requestCopyFolders(selectionState.value.paths)

    fun requestRename() {
        val path = selectionState.value.paths.singleOrNull() ?: return
        val name = uiState.value.albums.find { it.path == path }?.name ?: path.substringAfterLast('/')
        actions.requestAlbumRename(path, name)
    }

    fun renameAlbum(path: String, name: String) = actions.renameAlbum(path, name)

    fun relocate(copy: Boolean, ids: List<Long>, dest: String) = actions.relocate(ids, dest, copy)

    fun trashSelection() = actions.trashFolders(selectionState.value.paths)

    fun onLaunchFinished(ok: Boolean) = actions.onLaunchFinished(ok)

    fun pinSelection() {
        val paths = selectionState.value.paths
        if (paths.isEmpty()) return
        val pinned = uiState.value.pinnedPaths
        val allPinned = paths.all { it in pinned }
        for (path in paths) {
            if (allPinned || path !in pinned) repository.togglePin(path)
        }
    }

    fun hideSelection() {
        val paths = selectionState.value.paths.toList()
        clearSelection()
        paths.forEach { repository.hideAlbum(it) }
    }

    fun setHomePins(pins: List<HomePin>) {
        viewModelScope.launch { preferences.setHomePins(pins) }
    }

    /** Top matches by count. Room runs the query off the main thread; the row cap stays small. */
    fun searchPinTags(query: String) {
        pinTagQuery?.cancel()
        val needle = query.trim()
        pinTagQuery = viewModelScope.launch {
            val hits = repository.searchSuggestions(
                category = null,
                prefix = needle,
                limit = PinTagCandidateLimit,
            )
            ensureActive()
            tagChoicesState.value = hits.map { HomePin.Tag(it.category, it.name) }
        }
    }

    fun setAlbumSort(sort: AlbumSort) {
        viewModelScope.launch { preferences.setAlbumSort(sort) }
    }

    fun setAlbumManualOrder(paths: List<String>) {
        viewModelScope.launch { preferences.setAlbumManualOrder(paths) }
    }

    fun refresh() {
        viewModelScope.launch { repository.refresh() }
    }

    companion object {
        fun factory(
            repository: MediaRepository,
            preferences: UserPreferences,
            bridge: BridgeController? = null,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { AlbumsViewModel(repository, preferences, bridge) }
            }
    }
}

private data class HomeExtraPrefs(
    val showUntagged: Boolean,
    val pins: List<String>?,
    val hiddenFolders: Set<String>,
    val albumSort: AlbumSort,
    val albumManualOrder: List<String>,
    val bridgeEnabled: Boolean,
    val bridgeProgress: BridgeProgressUi?,
)

@Composable
fun PinEditorScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = LocalSeiriGraph.current
    val viewModel: AlbumsViewModel = viewModel(
        factory = AlbumsViewModel.factory(graph.repository, graph.preferences, graph.bridge),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tagChoices by viewModel.tagChoices.collectAsStateWithLifecycle()
    val pins = state.homePins ?: HomePins.resolve(null, state.pinnedPaths.toList())
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.edit_shortcuts_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(UiR.string.back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        HomePinEditor(
            pins = pins,
            albums = state.albums,
            hiddenFolders = state.hiddenFolders,
            tags = tagChoices,
            onChange = viewModel::setHomePins,
            onSearchTags = viewModel::searchPinTags,
            contentBottomPadding = 16.dp,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        )
    }
}

@Composable
fun AlbumsHomeScreen(
    onOpenAlbum: (String) -> Unit,
    onOpenHiddenFolders: () -> Unit,
    onOpenSettings: () -> Unit,
    overflowExpanded: Boolean,
    onOverflowExpandedChange: (Boolean) -> Unit,
    onOpenQuery: (String) -> Unit = {},
    onSelectionActiveChange: (Boolean) -> Unit = {},
    contentBottomPadding: Dp = 0.dp,
    onOpenTagOnPc: () -> Unit = {},
    onOpenUpdates: () -> Unit = {},
    onOpenAlbumOrder: () -> Unit = {},
) {
    val graph = LocalSeiriGraph.current
    val viewModel: AlbumsViewModel = viewModel(
        factory = AlbumsViewModel.factory(graph.repository, graph.preferences, graph.bridge),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val availableUpdate by graph.updater.bannerUpdate.collectAsStateWithLifecycle(null)
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val tagChoices by viewModel.tagChoices.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmTrashOpen by remember { mutableStateOf(false) }
    val confirmTrash by graph.preferences.confirmTrash.collectAsStateWithLifecycle(false)
    val deviceAlbumsColumns by graph.preferences.deviceAlbumsColumns.collectAsStateWithLifecycle(2)
    LaunchedEffect(selection.active) { onSelectionActiveChange(selection.active) }
    DisposableEffect(Unit) {
        onDispose { onSelectionActiveChange(false) }
    }
    FileActionHost(
        prompts = viewModel.actionPrompts,
        snackbarHostState = snackbarHostState,
        onLaunchFinished = viewModel::onLaunchFinished,
        onRename = { _, _ -> },
        onRelocate = viewModel::relocate,
        onAlbumRename = viewModel::renameAlbum,
    )
    if (confirmTrashOpen) {
        TrashConfirmDialog(
            count = selection.paths.size.coerceAtLeast(1),
            albums = true,
            onDismiss = { confirmTrashOpen = false },
            onConfirm = {
                confirmTrashOpen = false
                viewModel.trashSelection()
            },
        )
    }
    AlbumsHomeContent(
        state = state.copy(availableUpdate = availableUpdate),
        selection = selection,
        overflowExpanded = overflowExpanded,
        onOverflowExpandedChange = onOverflowExpandedChange,
        onOpenShortcut = onOpenAlbum,
        onOpenAlbum = { path -> onOpenAlbum(AlbumSources.folder(path)) },
        onLongPressAlbum = viewModel::longPress,
        onToggleAlbum = viewModel::toggle,
        onClearSelection = viewModel::clearSelection,
        onMove = viewModel::requestMove,
        onCopy = viewModel::requestCopy,
        onRename = if (selection.paths.size == 1) viewModel::requestRename else null,
        onTrash = {
            if (trashNeedsConfirm(confirmTrash, restoring = false)) {
                confirmTrashOpen = true
            } else {
                viewModel.trashSelection()
            }
        },
        onPin = viewModel::pinSelection,
        onHide = viewModel::hideSelection,
        onOpenHiddenFolders = onOpenHiddenFolders,
        onOpenSettings = onOpenSettings,
        onRefresh = viewModel::refresh,
        onOpenQuery = onOpenQuery,
        onSavePins = viewModel::setHomePins,
        onAlbumSort = { sort ->
            if (sort == AlbumSort.Manual && state.albumManualOrder.isEmpty()) {
                val currentOrder = collectionsLayout(state).deviceAlbums.map { it.path }
                viewModel.setAlbumManualOrder(currentOrder)
            }
            viewModel.setAlbumSort(sort)
        },
        onOpenAlbumOrder = onOpenAlbumOrder,
        onSearchTags = viewModel::searchPinTags,
        tagChoices = tagChoices,
        deviceAlbumsColumns = deviceAlbumsColumns,
        contentBottomPadding = contentBottomPadding,
        snackbarHostState = snackbarHostState,
        onOpenTagOnPc = onOpenTagOnPc,
        onOpenUpdates = onOpenUpdates,
        onDismissUpdate = graph.updater::dismissBanner,
    )
}

@Composable
fun AlbumsHomeContent(
    state: AlbumsHomeUiState,
    overflowExpanded: Boolean,
    onOverflowExpandedChange: (Boolean) -> Unit,
    onOpenShortcut: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenHiddenFolders: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    selection: AlbumSelection = AlbumSelection(),
    onLongPressAlbum: (String) -> Unit = {},
    onToggleAlbum: (String) -> Unit = {},
    onClearSelection: () -> Unit = {},
    onMove: () -> Unit = {},
    onCopy: () -> Unit = {},
    onRename: (() -> Unit)? = null,
    onTrash: () -> Unit = {},
    onPin: () -> Unit = {},
    onHide: () -> Unit = {},
    onOpenQuery: (String) -> Unit = {},
    onSavePins: (List<HomePin>) -> Unit = {},
    onAlbumSort: (AlbumSort) -> Unit = {},
    onOpenAlbumOrder: () -> Unit = {},
    onSearchTags: (String) -> Unit = {},
    tagChoices: List<HomePin.Tag> = emptyList(),
    deviceAlbumsColumns: Int = 2,
    contentBottomPadding: Dp = 0.dp,
    snackbarHostState: SnackbarHostState? = null,
    modifier: Modifier = Modifier,
    onOpenTagOnPc: () -> Unit = {},
    onOpenUpdates: () -> Unit = {},
    onDismissUpdate: (String) -> Unit = {},
    thumbnail: @Composable (MediaItem, Modifier) -> Unit = { item, itemModifier ->
        MediaThumbnail(item, itemModifier)
    },
) {
    val layout = collectionsLayout(state)
    val noMedia = state.shortcuts.all { it.count == 0 } && state.albums.isEmpty()
    val homeListState = rememberLazyListState()
    val allPinned = selection.paths.isNotEmpty() && selection.paths.all { it in state.pinnedPaths }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var orderMenuOpen by remember { mutableStateOf(false) }
    ClearSelectionOnBack(selection.active, onClearSelection)
    BackHandler(enabled = showAll && !selection.active) { showAll = false }
    val pins = state.homePins ?: HomePins.resolve(null, state.pinnedPaths.toList())
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = {
            if (snackbarHostState != null) {
                SnackbarHost(snackbarHostState, Modifier.padding(bottom = contentBottomPadding))
            }
        },
        topBar = {
            if (selection.active) {
                AlbumSelectionBar(
                    count = selection.paths.size,
                    allPinned = allPinned,
                    onClear = onClearSelection,
                    onMove = onMove,
                    onCopy = onCopy,
                    onRename = onRename,
                    onTrash = onTrash,
                    onPin = onPin,
                    onHide = onHide,
                )
            } else if (showAll) {
                TopAppBar(
                    title = { Text(stringResource(R.string.on_this_device)) },
                    navigationIcon = {
                        IconButton(onClick = { showAll = false }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(UiR.string.back),
                            )
                        }
                    },
                    actions = {
                        if (state.bridgeEnabled) {
                            TagOnPcActionButton(
                                progress = state.bridgeProgress,
                                onClick = onOpenTagOnPc,
                            )
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                Icons.Outlined.Settings,
                                contentDescription = stringResource(UiR.string.settings),
                            )
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = { SeiriBrandHeader() },
                    actions = {
                        if (state.bridgeEnabled) {
                            TagOnPcActionButton(
                                progress = state.bridgeProgress,
                                onClick = onOpenTagOnPc,
                            )
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                Icons.Outlined.Settings,
                                contentDescription = stringResource(UiR.string.settings),
                            )
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (showAll) {
                Column(Modifier.fillMaxSize()) {
                    IndexProgressBar(state)
                    TagOnPcProgressBar(state, onClick = onOpenTagOnPc)
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(148.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 16.dp + contentBottomPadding,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            items = state.albums,
                            key = { it.path },
                            contentType = { "album" },
                        ) { album ->
                            DeviceAlbumCard(
                                album = album,
                                showUntagged = state.showUntaggedCounts,
                                selected = selection.active && album.path in selection.paths,
                                onClick = {
                                    if (selection.active) onToggleAlbum(album.path) else onOpenAlbum(album.path)
                                },
                                onLongClick = { onLongPressAlbum(album.path) },
                                thumbnail = thumbnail,
                                modifier = Modifier,
                            )
                        }
                    }
                }
            } else {
                val pinnedRows = remember(layout.pinned) { layout.pinned.chunked(2) }
                val albumRows = remember(layout.deviceAlbums, deviceAlbumsColumns) {
                    layout.deviceAlbums.chunked(deviceAlbumsColumns)
                }
                val loadingState = state.loading && state.albums.isEmpty()
                val cardHeight = if (deviceAlbumsColumns == 2) 136.dp else 104.dp
                LazyColumn(
                    state = homeListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp + contentBottomPadding),
                ) {
                    item(key = "index_progress", contentType = "progress") {
                        IndexProgressBar(state)
                    }
                    item(key = "tag_on_pc_progress", contentType = "progress") {
                        TagOnPcProgressBar(state, onClick = onOpenTagOnPc)
                    }
                    state.availableUpdate?.let { update ->
                        item(key = "update_banner", contentType = "banner") {
                            UpdateAvailableBanner(
                                update = update,
                                onOpenUpdates = onOpenUpdates,
                                onDismiss = { onDismissUpdate(update.tagName) },
                            )
                        }
                    }
                    if (pinnedRows.isNotEmpty()) {
                        item(key = "pinned_top_spacer", contentType = "spacer") {
                            Spacer(Modifier.height(8.dp))
                        }
                        itemsIndexed(
                            items = pinnedRows,
                            key = { index, _ -> "pin_row_$index" },
                            contentType = { _, _ -> "pinned_row" },
                        ) { _, row ->
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    row.forEach { entry ->
                                        val folderPath = when (entry) {
                                            is PinnedEntry.Folder -> entry.path
                                            is PinnedEntry.ScreenshotsAlbum -> entry.album.path
                                            else -> null
                                        }
                                        PinnedPill(
                                            entry = entry,
                                            selected = folderPath != null && selection.active && folderPath in selection.paths,
                                            showUntagged = state.showUntaggedCounts,
                                            onClick = {
                                                when (entry) {
                                                    is PinnedEntry.Library -> onOpenShortcut(entry.shortcut.key)
                                                    is PinnedEntry.Folder -> onOpenAlbum(entry.path)
                                                    is PinnedEntry.ScreenshotsAlbum -> onOpenAlbum(entry.album.path)
                                                    is PinnedEntry.TagPin -> onOpenQuery(SearchGrammar.tagToken(entry.category, entry.name))
                                                    PinnedEntry.All -> onOpenShortcut(AlbumSources.ALL)
                                                    PinnedEntry.Videos -> onOpenQuery(VIDEOS_QUERY)
                                                    PinnedEntry.Untagged -> onOpenQuery(UNTAGGED_QUERY)
                                                    PinnedEntry.HiddenFolders -> onOpenHiddenFolders()
                                                }
                                            },
                                            onLongClick = folderPath?.let { path -> { onLongPressAlbum(path) } },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (row.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                        item(key = "pinned_spacer", contentType = "spacer") {
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    item(key = "device_header", contentType = "header") {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.on_this_device),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Box {
                                    TextButton(onClick = { orderMenuOpen = true }) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Sort,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.size(6.dp))
                                        Text(albumSortLabel(state.albumSort))
                                    }
                                    DropdownMenu(
                                        expanded = orderMenuOpen,
                                        onDismissRequest = { orderMenuOpen = false },
                                    ) {
                                        AlbumSort.entries.forEach { sort ->
                                            DropdownMenuItem(
                                                text = { Text(albumSortLabel(sort)) },
                                                leadingIcon = if (state.albumSort == sort) {
                                                    { Icon(Icons.Filled.Check, contentDescription = null) }
                                                } else null,
                                                onClick = {
                                                    orderMenuOpen = false
                                                    onAlbumSort(sort)
                                                },
                                            )
                                        }
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.album_order_customize)) },
                                            onClick = {
                                                orderMenuOpen = false
                                                onOpenAlbumOrder()
                                            },
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                    when {
                        loadingState -> {
                            item(key = "albums_loading", contentType = "status") {
                                val loadingDescription = stringResource(UiR.string.loading)
                                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                                    SeiriLoadingIndicator(
                                        Modifier.semantics { contentDescription = loadingDescription },
                                    )
                                }
                            }
                        }
                        layout.deviceAlbums.isEmpty() -> {
                            item(key = "albums_empty", contentType = "status") {
                                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = stringResource(if (noMedia) R.string.empty_library else R.string.empty_albums),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                            }
                        }
                        else -> {
                            items(
                                items = albumRows,
                                key = { row -> row.first().path },
                                contentType = { "album_row" },
                            ) { row ->
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        row.forEach { album ->
                                            DeviceAlbumCard(
                                                album = album,
                                                showUntagged = state.showUntaggedCounts,
                                                selected = selection.active && album.path in selection.paths,
                                                onClick = {
                                                    if (selection.active) onToggleAlbum(album.path) else onOpenAlbum(album.path)
                                                },
                                                onLongClick = { onLongPressAlbum(album.path) },
                                                thumbnail = thumbnail,
                                                modifier = Modifier.weight(1f),
                                                coverHeight = cardHeight,
                                            )
                                        }
                                        repeat(deviceAlbumsColumns - row.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val PinnedCorner = 28.dp
private val CoverCorner = 14.dp
private val CoverHeight = 104.dp
private val AlbumTextBlock = 72.dp

@Composable
private fun TagOnPcActionButton(
    progress: BridgeProgressUi?,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.Computer,
                contentDescription = stringResource(UiR.string.action_tag_on_pc),
            )
            if (progress != null && !progress.paused) {
                SeiriCircularProgressIndicator(
                    modifier = Modifier.align(Alignment.BottomEnd),
                    size = 14.dp,
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun IndexProgressBar(state: AlbumsHomeUiState, modifier: Modifier = Modifier) {
    val status = state.indexStatus
    val fraction = if (status.total > 0) {
        (status.indexed.toFloat() / status.total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    HomeProgressBar(
        label = stringResource(R.string.indexing_media),
        countLabel = stringResource(
            R.string.index_progress,
            FileSize.grouped(status.indexed),
            FileSize.grouped(status.total),
        ),
        fraction = fraction,
        visible = status.showLine,
        modifier = modifier,
        onClick = null,
    )
}

@Composable
private fun TagOnPcProgressBar(
    state: AlbumsHomeUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = state.bridgeProgress
    val visible = state.bridgeEnabled && progress != null
    val countLabel = when {
        progress == null -> ""
        progress.paused -> stringResource(R.string.tag_on_pc_paused_progress, progress.done, progress.total)
        else -> stringResource(R.string.tag_on_pc_progress, progress.done, progress.total)
    }
    val label = when {
        progress?.interrupted == true -> stringResource(R.string.tag_on_pc_resume_label)
        progress?.state == BridgeJobState.BACKING_UP -> stringResource(R.string.tag_on_pc_backing_up_label)
        else -> stringResource(R.string.tag_on_pc_progress_label)
    }
    HomeProgressBar(
        label = label,
        countLabel = countLabel,
        fraction = progress?.fraction ?: 0f,
        visible = visible,
        modifier = modifier,
        onClick = onClick,
    )
}

@Composable
private fun UpdateAvailableBanner(
    update: AvailableUpdate,
    onOpenUpdates: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Seiri v${update.versionName} available",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = "Tap View to download in Settings → About",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            TextButton(onClick = onOpenUpdates) {
                Text("View")
            }
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, action: String, onAction: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        TextButton(onClick = onAction) {
            Text(action, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun LibraryMenu(
    overflowExpanded: Boolean,
    onOverflowExpandedChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onOpenHiddenFolders: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    IconButton(onClick = { onOverflowExpandedChange(true) }) {
        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more))
    }
    DropdownMenu(
        expanded = overflowExpanded,
        onDismissRequest = { onOverflowExpandedChange(false) },
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.menu_refresh)) },
            onClick = {
                onOverflowExpandedChange(false)
                onRefresh()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.menu_hidden_folders)) },
            onClick = {
                onOverflowExpandedChange(false)
                onOpenHiddenFolders()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.menu_settings)) },
            onClick = {
                onOverflowExpandedChange(false)
                onOpenSettings()
            },
        )
    }
}

@Composable
private fun PinnedPill(
    entry: PinnedEntry,
    selected: Boolean,
    showUntagged: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val title = when (entry) {
        is PinnedEntry.Library -> entry.shortcut.title.text()
        is PinnedEntry.Folder -> entry.name
        is PinnedEntry.ScreenshotsAlbum -> entry.album.name
        is PinnedEntry.TagPin -> entry.name
        PinnedEntry.All -> stringResource(UiR.string.shortcut_all)
        PinnedEntry.Videos -> stringResource(R.string.collection_videos)
        PinnedEntry.Untagged -> stringResource(R.string.collection_untagged)
        PinnedEntry.HiddenFolders -> stringResource(R.string.menu_hidden_folders)
    }
    val untagged = when (entry) {
        is PinnedEntry.Folder -> entry.album?.untaggedCount
        is PinnedEntry.ScreenshotsAlbum -> entry.album.untaggedCount
        else -> null
    }
    val icon = when (entry) {
        is PinnedEntry.Library -> when (entry.shortcut.key) {
            AlbumSources.FAVORITES -> Icons.Outlined.Star
            AlbumSources.TRASH -> Icons.Outlined.Delete
            else -> Icons.Outlined.Folder
        }
        is PinnedEntry.ScreenshotsAlbum -> Icons.Outlined.Screenshot
        is PinnedEntry.Folder -> Icons.Outlined.Folder
        is PinnedEntry.TagPin -> Icons.Outlined.Tag
        PinnedEntry.All -> Icons.Outlined.Photo
        PinnedEntry.Videos -> Icons.Outlined.PlayCircle
        PinnedEntry.Untagged -> Icons.AutoMirrored.Outlined.LabelOff
        PinnedEntry.HiddenFolders -> Icons.Outlined.VisibilityOff
    }
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onClickLabel = stringResource(R.string.cd_open, title),
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = title,
            modifier = Modifier
                .padding(start = 10.dp)
                .weight(1f),
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showUntagged && untagged != null && untagged > 0) {
            Text(
                text = pluralStringResource(R.plurals.untagged_count, untagged, untagged),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = stringResource(UiR.string.cd_selected),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun DeviceAlbumCard(
    album: Album,
    showUntagged: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    coverHeight: Dp = CoverHeight,
) {
    val shape = RoundedCornerShape(CoverCorner)
    Column(
        modifier = modifier
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onClickLabel = stringResource(R.string.cd_open, album.name),
                onLongClickLabel = stringResource(R.string.cd_album_actions),
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(coverHeight)
                .clip(shape),
        ) {
            thumbnail(
                album.backdrop ?: album.cover,
                Modifier.fillMaxSize(),
            )
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = stringResource(UiR.string.cd_selected),
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    tint = Color.White,
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        ) {
            Text(
                text = album.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(UiR.plurals.item_count, album.count, album.count),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
            )
            if (showUntagged && album.untaggedCount >= 0) {
                Text(
                    text = pluralStringResource(R.plurals.untagged_count, album.untaggedCount, album.untaggedCount),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun HomePinEditor(
    pins: List<HomePin>,
    albums: List<Album>,
    tags: List<HomePin.Tag>,
    onChange: (List<HomePin>) -> Unit,
    onSearchTags: (String) -> Unit,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier,
    hiddenFolders: Set<String> = emptySet(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) { onSearchTags(query) }
    val rows = pinEditorRows(pins, albums, tags, hiddenFolders)
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp + contentBottomPadding),
    ) {
        item(key = "edit-title") {
            Column(modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 8.dp)) {
                Text(
                    text = stringResource(R.string.pinned),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Drag the handle to reorder shortcut buttons.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (rows.pinned.isEmpty()) {
            item(key = "no-pinned") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.no_pinned_items),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            item(key = "pinned-card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        rows.pinned.forEachIndexed { index, pin ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                            }
                            val isHidden = pin is HomePin.Folder && pin.path in hiddenFolders
                            ReorderableListItem(
                                canMoveUp = index > 0,
                                canMoveDown = index < rows.pinned.lastIndex,
                                rowHeight = 56.dp,
                                onMoveUp = { onChange(HomePins.move(pins, index, index - 1)) },
                                onMoveDown = { onChange(HomePins.move(pins, index, index + 1)) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = pinIcon(pin),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = pinLabel(pin, albums),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isHidden) {
                                    Icon(
                                        imageVector = Icons.Outlined.VisibilityOff,
                                        contentDescription = stringResource(R.string.menu_hidden_folders),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .size(18.dp),
                                    )
                                }
                                IconButton(onClick = { onChange(HomePins.toggle(pins, pin)) }) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = stringResource(UiR.string.action_unpin),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (rows.shortcuts.isNotEmpty()) {
            item(key = "shortcuts-title") {
                Text(
                    text = stringResource(R.string.section_system_shortcuts),
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            item(key = "shortcuts-card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        rows.shortcuts.forEachIndexed { index, pin ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                            }
                            PinAddRow(
                                label = pinLabel(pin, albums),
                                icon = pinIcon(pin),
                                isHidden = false,
                                onAdd = { onChange(HomePins.toggle(pins, pin)) },
                            )
                        }
                    }
                }
            }
        }

        if (rows.albums.isNotEmpty()) {
            item(key = "folders-title") {
                Text(
                    text = stringResource(R.string.section_folders),
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            item(key = "folders-card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        rows.albums.forEachIndexed { index, pin ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                            }
                            val isHidden = pin is HomePin.Folder && pin.path in hiddenFolders
                            PinAddRow(
                                label = pinLabel(pin, albums),
                                icon = pinIcon(pin),
                                isHidden = isHidden,
                                onAdd = { onChange(HomePins.toggle(pins, pin)) },
                            )
                        }
                    }
                }
            }
        }

        item(key = "tags-title") {
            Text(
                text = stringResource(R.string.section_tags),
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        item(key = "tag-search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                        }
                    }
                } else null,
                label = { Text(stringResource(R.string.pin_search_tags)) },
            )
        }
        items(
            items = rows.tags,
            key = { HomePins.encode(it) },
            contentType = { "tag_row" },
        ) { pin ->
            PinAddRow(
                label = pinLabel(pin, albums),
                icon = pinIcon(pin),
                isHidden = false,
                onAdd = { onChange(HomePins.toggle(pins, pin)) },
            )
        }
    }
}

@Composable
private fun PinAddRow(
    label: String,
    icon: ImageVector,
    isHidden: Boolean = false,
    onAdd: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onAdd)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Text(
            text = label,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isHidden) {
            Icon(
                imageVector = Icons.Outlined.VisibilityOff,
                contentDescription = stringResource(R.string.menu_hidden_folders),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(18.dp),
            )
        }
        Checkbox(checked = false, onCheckedChange = { onAdd() })
    }
}

@Composable
private fun pinLabel(pin: HomePin, albums: List<Album>): String = when (pin) {
    HomePin.Favorites -> stringResource(UiR.string.shortcut_favorites)
    HomePin.Trash -> stringResource(UiR.string.shortcut_trash)
    HomePin.Screenshots -> albums.firstOrNull { isScreenshotsFolder(it.name) }?.name ?: SCREENSHOTS_FOLDER_NAME
    HomePin.All -> stringResource(UiR.string.shortcut_all)
    HomePin.Videos -> stringResource(R.string.collection_videos)
    HomePin.Untagged -> stringResource(R.string.collection_untagged)
    HomePin.HiddenFolders -> stringResource(R.string.menu_hidden_folders)
    is HomePin.Folder -> albums.find { it.path == pin.path }?.name ?: pin.path.substringAfterLast('/')
    is HomePin.Tag -> pin.name
}

private fun pinIcon(pin: HomePin): ImageVector = when (pin) {
    HomePin.Favorites -> Icons.Outlined.Star
    HomePin.Trash -> Icons.Outlined.Delete
    HomePin.Screenshots -> Icons.Outlined.Screenshot
    HomePin.All -> Icons.Outlined.Photo
    HomePin.Videos -> Icons.Outlined.PlayCircle
    HomePin.Untagged -> Icons.AutoMirrored.Outlined.LabelOff
    HomePin.HiddenFolders -> Icons.Outlined.VisibilityOff
    is HomePin.Folder -> Icons.Outlined.Folder
    is HomePin.Tag -> Icons.Outlined.Tag
}
