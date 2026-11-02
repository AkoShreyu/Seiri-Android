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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.data.IndexStatus
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaLibrary
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.newestOrNull
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.text
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
    val menuAlbumPath: String?,
    val indexStatus: IndexStatus = IndexStatus.Idle,
    val showUntaggedCounts: Boolean = false,
    val refreshing: Boolean = false,
)

class AlbumsViewModel(
    private val repository: MediaRepository,
    private val preferences: UserPreferences,
) : ViewModel() {
    private val menuPath = MutableStateFlow<String?>(null)

    val uiState: StateFlow<AlbumsHomeUiState> = combine(
        repository.library,
        menuPath,
        preferences.showUntaggedCounts,
        repository.refreshing,
    ) { library, menu, showUntagged, refreshing ->
        mapLibrary(library, menu).copy(showUntaggedCounts = showUntagged, refreshing = refreshing)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        mapLibrary(repository.library.value, null),
    )

    fun openMenu(path: String) {
        menuPath.value = path
    }

    fun dismissMenu() {
        menuPath.value = null
    }

    fun hide(path: String) {
        menuPath.value = null
        viewModelScope.launch { preferences.hideFolder(path) }
    }

    fun togglePin(path: String) {
        val pinnedNow = repository.library.value.pinnedPaths.any { it == path }
        menuPath.value = null
        viewModelScope.launch { preferences.setPinned(path, pinned = !pinnedNow) }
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

private fun mapLibrary(library: MediaLibrary, menuPath: String?): AlbumsHomeUiState {
    val nonTrashed = library.items.filter { !it.isTrashed }
    val favorites = nonTrashed.filter { it.isFavorite }
    val trashed = library.items.filter { it.isTrashed }
    val shortcuts = buildList {
        add(ShortcutUi(AlbumSources.ALL, AlbumTitle.All, nonTrashed.size, nonTrashed.newestOrNull()))
        add(ShortcutUi(AlbumSources.FAVORITES, AlbumTitle.Favorites, favorites.size, favorites.newestOrNull()))
        add(ShortcutUi(AlbumSources.TRASH, AlbumTitle.Trash, trashed.size, trashed.newestOrNull()))
        for (path in library.pinnedPaths) {
            val album = library.albums.find { it.path == path } ?: continue
            add(ShortcutUi(AlbumSources.folder(album.path), AlbumTitle.Folder(album.name), album.count, album.cover))
        }
    }
    val openMenu = menuPath?.takeIf { path -> library.albums.any { it.path == path } }
    return AlbumsHomeUiState(
        loading = library.loading,
        shortcuts = shortcuts,
        albums = library.albums,
        pinnedPaths = library.pinnedPaths.toSet(),
        menuAlbumPath = openMenu,
        indexStatus = library.indexStatus,
    )
}

@Composable
fun AlbumsHomeScreen(
    onOpenAlbum: (String) -> Unit,
    onOpenHiddenFolders: () -> Unit,
    onOpenSettings: () -> Unit,
    overflowExpanded: Boolean,
    onOverflowExpandedChange: (Boolean) -> Unit,
) {
    val graph = LocalSeiriGraph.current
    val viewModel: AlbumsViewModel = viewModel(
        factory = AlbumsViewModel.factory(graph.repository, graph.preferences),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AlbumsHomeContent(
        state = state,
        overflowExpanded = overflowExpanded,
        onOverflowExpandedChange = onOverflowExpandedChange,
        onOpenShortcut = onOpenAlbum,
        onOpenAlbum = { path -> onOpenAlbum(AlbumSources.folder(path)) },
        onOpenMenu = viewModel::openMenu,
        onDismissMenu = viewModel::dismissMenu,
        onTogglePin = viewModel::togglePin,
        onHide = viewModel::hide,
        onOpenHiddenFolders = onOpenHiddenFolders,
        onOpenSettings = onOpenSettings,
        onRefresh = viewModel::refresh,
    )
}

@Composable
fun AlbumsHomeContent(
    state: AlbumsHomeUiState,
    overflowExpanded: Boolean,
    onOverflowExpandedChange: (Boolean) -> Unit,
    onOpenShortcut: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenMenu: (String) -> Unit,
    onDismissMenu: () -> Unit,
    onTogglePin: (String) -> Unit,
    onHide: (String) -> Unit,
    onOpenHiddenFolders: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit = { item, itemModifier ->
        MediaThumbnail(item, itemModifier)
    },
) {
    val noMedia = state.shortcuts.all { it.count == 0 } && state.albums.isEmpty()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(UiR.string.gallery_title)) },
                actions = {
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
                                    pinned = album.path in state.pinnedPaths,
                                    menuOpen = state.menuAlbumPath == album.path,
                                    showUntagged = state.showUntaggedCounts,
                                    onClick = { onOpenAlbum(album.path) },
                                    onLongClick = { onOpenMenu(album.path) },
                                    onDismissMenu = onDismissMenu,
                                    onTogglePin = { onTogglePin(album.path) },
                                    onHide = { onHide(album.path) },
                                    thumbnail = thumbnail,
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
            thumbnail(cover, Modifier.fillMaxWidth().height(84.dp))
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
    pinned: Boolean,
    menuOpen: Boolean,
    showUntagged: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDismissMenu: () -> Unit,
    onTogglePin: () -> Unit,
    onHide: () -> Unit,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit,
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
            thumbnail(album.cover, Modifier.fillMaxWidth().height(120.dp))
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
                if (showUntagged) {
                    Text(
                        text = pluralStringResource(R.plurals.untagged_count, album.untaggedCount, album.untaggedCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = onDismissMenu) {
            DropdownMenuItem(
                text = { Text(stringResource(if (pinned) R.string.action_unpin else R.string.action_pin)) },
                onClick = onTogglePin,
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_hide)) },
                onClick = onHide,
            )
        }
    }
}
