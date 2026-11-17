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

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.albums.R
import com.akoshreyu.seiri.data.Album
import com.akoshreyu.seiri.data.AlbumSelection
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.data.IndexStatus
import com.akoshreyu.seiri.data.ItemActionController
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.ui.AlbumSelectionBar
import com.akoshreyu.seiri.ui.ClearSelectionOnBack
import com.akoshreyu.seiri.ui.FileActionHost
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.SeiriShare
import com.akoshreyu.seiri.ui.TrashConfirmDialog
import com.akoshreyu.seiri.ui.sharedTransitionKey
import com.akoshreyu.seiri.ui.text
import com.akoshreyu.seiri.ui.trashNeedsConfirm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
    val indexStatus: IndexStatus = IndexStatus.Idle,
    val showUntaggedCounts: Boolean = false,
    val refreshing: Boolean = false,
)

class AlbumsViewModel(
    private val repository: MediaRepository,
    private val preferences: UserPreferences,
) : ViewModel() {
    private val selectionState = MutableStateFlow(AlbumSelection())
    val selection: StateFlow<AlbumSelection> = selectionState.asStateFlow()
    private val actions = ItemActionController(repository, viewModelScope, onChanged = ::clearSelection)
    val actionPrompts = actions.prompts

    val uiState: StateFlow<AlbumsHomeUiState> = combine(
        repository.browse,
        repository.indexStatus,
        repository.untaggedCounts,
        repository.refreshing,
        combine(preferences.showUntaggedCounts, preferences.hiddenShortcuts) { showUntagged, hidden ->
            showUntagged to hidden
        },
    ) { browse, status, untagged, refreshing, prefs ->
        val (showUntagged, hidden) = prefs
        mapLibrary(browse, status, untagged, hidden).copy(
            showUntaggedCounts = showUntagged,
            refreshing = refreshing,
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

    fun refresh() {
        viewModelScope.launch { repository.refresh() }
    }

    companion object {
        fun factory(repository: MediaRepository, preferences: UserPreferences): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { AlbumsViewModel(repository, preferences) }
            }
    }
}

@Composable
fun AlbumsHomeScreen(
    onOpenAlbum: (String) -> Unit,
    onOpenHiddenFolders: () -> Unit,
    onOpenSettings: () -> Unit,
    overflowExpanded: Boolean,
    onOverflowExpandedChange: (Boolean) -> Unit,
    onSearch: () -> Unit,
) {
    val graph = LocalSeiriGraph.current
    val viewModel: AlbumsViewModel = viewModel(
        factory = AlbumsViewModel.factory(graph.repository, graph.preferences),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmTrashOpen by remember { mutableStateOf(false) }
    val confirmTrash by graph.preferences.confirmTrash.collectAsStateWithLifecycle(false)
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
        state = state,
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
        onSearch = onSearch,
        snackbarHostState = snackbarHostState,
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
    onSearch: () -> Unit = {},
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
    snackbarHostState: SnackbarHostState? = null,
    modifier: Modifier = Modifier,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit = { item, itemModifier ->
        MediaThumbnail(item, itemModifier)
    },
) {
    val noMedia = state.shortcuts.all { it.count == 0 } && state.albums.isEmpty()
    val allPinned = selection.paths.isNotEmpty() && selection.paths.all { it in state.pinnedPaths }
    ClearSelectionOnBack(selection.active, onClearSelection)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { if (snackbarHostState != null) SnackbarHost(snackbarHostState) },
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
            } else {
            TopAppBar(
                title = { Text(stringResource(UiR.string.gallery_title)) },
                actions = {
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(UiR.string.search))
                    }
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
            Column(Modifier.fillMaxSize()) {
                if (state.indexStatus.showLine) {
                    Text(
                        text = stringResource(
                            R.string.index_progress,
                            FileSize.grouped(state.indexStatus.indexed),
                            FileSize.grouped(state.indexStatus.total),
                        ),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val shortcutKeys = state.shortcuts.mapTo(HashSet()) { it.key }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.shortcuts, key = { it.key }) { shortcut ->
                        ShortcutCard(
                            shortcut = shortcut,
                            onClick = { onOpenShortcut(shortcut.key) },
                            thumbnail = thumbnail,
                        )
                    }
                }
                when {
                    state.loading && state.albums.isEmpty() -> {
                        val loadingDescription = stringResource(UiR.string.loading)
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                Modifier.semantics { contentDescription = loadingDescription },
                            )
                        }
                    }
                    state.albums.isEmpty() -> {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(if (noMedia) R.string.empty_library else R.string.empty_albums),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(148.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(state.albums, key = { it.path }) { album ->
                                AlbumCard(
                                    album = album,
                                    showUntagged = state.showUntaggedCounts,
                                    selected = selection.active && album.path in selection.paths,
                                    onClick = {
                                        if (selection.active) onToggleAlbum(album.path) else onOpenAlbum(album.path)
                                    },
                                    onLongClick = { onLongPressAlbum(album.path) },
                                    thumbnail = thumbnail,
                                    shareKey = folderCardShareKey(album.path, shortcutKeys),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutCard(
    shortcut: ShortcutUi,
    onClick: () -> Unit,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit,
) {
    val title = shortcut.title.text()
    Card(
        modifier = Modifier
            .width(148.dp)
            .combinedClickable(
                onClick = onClick,
                onClickLabel = stringResource(R.string.cd_open, title),
            ),
    ) {
        val cover = shortcut.cover
        if (cover != null) {
            thumbnail(
                cover,
                Modifier.fillMaxWidth().height(84.dp).sharedTransitionKey(SeiriShare.album(shortcut.key)),
            )
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(UiR.plurals.item_count, shortcut.count, shortcut.count),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AlbumCard(
    album: Album,
    showUntagged: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit,
    shareKey: String? = null,
) {
    Box {
        Card(
            modifier = Modifier.combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onClickLabel = stringResource(R.string.cd_open, album.name),
                onLongClickLabel = stringResource(R.string.cd_album_actions),
            ),
        ) {
            thumbnail(
                album.backdrop ?: album.cover,
                Modifier.fillMaxWidth().height(120.dp).sharedTransitionKey(shareKey),
            )
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pluralStringResource(UiR.plurals.item_count, album.count, album.count),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (showUntagged && album.untaggedCount >= 0) {
                    Text(
                        text = pluralStringResource(R.plurals.untagged_count, album.untaggedCount, album.untaggedCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = stringResource(UiR.string.cd_selected),
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
