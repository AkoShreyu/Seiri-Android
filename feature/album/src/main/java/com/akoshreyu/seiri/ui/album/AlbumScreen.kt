/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.album

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.akoshreyu.seiri.album.R
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.data.ItemActionController
import com.akoshreyu.seiri.data.ItemSelection
import com.akoshreyu.seiri.data.LibraryBrowse
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.TagBadge
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.ui.ClearSelectionOnBack
import com.akoshreyu.seiri.ui.DeleteConfirmDialog
import com.akoshreyu.seiri.ui.FileActionHost
import com.akoshreyu.seiri.ui.TrashConfirmDialog
import com.akoshreyu.seiri.ui.cellDpAfterPinch
import com.akoshreyu.seiri.ui.gridCellPinch
import com.akoshreyu.seiri.ui.rememberGridCellDp
import com.akoshreyu.seiri.ui.trashNeedsConfirm
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaGridCell
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.SelectionBar
import com.akoshreyu.seiri.ui.rememberPagingRevealState
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.SeiriShare
import com.akoshreyu.seiri.ui.sharedTransitionKey
import com.akoshreyu.seiri.ui.text
import androidx.paging.cachedIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlbumUiState(
    val title: AlbumTitle,
    val loading: Boolean,
    val items: List<MediaItem>,
    val totalSizeBytes: Long,
)

data class AlbumHeaderState(
    val title: AlbumTitle,
    val loading: Boolean,
    val fileCount: Int,
    val totalSizeBytes: Long,
    val cover: MediaItem?,
    val columns: Int? = null,
    val backdropItemId: Long? = null,
    val folderPath: String? = null,
)

internal fun albumHeader(key: String, browse: LibraryBrowse): AlbumHeaderState {
    val path = AlbumSources.folderPath(key)
    val album = path?.let { folder -> browse.albums.find { it.path == folder } }
    val title = when {
        key == AlbumSources.ALL -> AlbumTitle.All
        key == AlbumSources.FAVORITES -> AlbumTitle.Favorites
        key == AlbumSources.TRASH -> AlbumTitle.Trash
        album != null -> AlbumTitle.Folder(album.name)
        else -> AlbumSources.titleOf(key, browse.volumeRoots, browse.internalStorageLabel)
    }
    return when (key) {
        AlbumSources.ALL -> AlbumHeaderState(title, browse.loading, browse.allCount, browse.allSizeBytes, browse.allCover)
        AlbumSources.FAVORITES -> AlbumHeaderState(
            title,
            browse.loading,
            browse.favoritesCount,
            browse.favoritesSizeBytes,
            browse.favoritesCover,
        )
        AlbumSources.TRASH -> AlbumHeaderState(title, browse.loading, browse.trashCount, browse.trashSizeBytes, browse.trashCover)
        else -> if (album == null) {
            AlbumHeaderState(title, browse.loading, 0, 0L, null, folderPath = path)
        } else {
            AlbumHeaderState(
                title,
                loading = false,
                album.count,
                album.totalSizeBytes,
                album.backdrop ?: album.cover,
                columns = album.columns,
                backdropItemId = album.backdropItemId,
                folderPath = album.path,
            )
        }
    }
}

class AlbumViewModel(
    private val repository: MediaRepository,
    private val albumKey: String,
) : ViewModel() {
    val header: StateFlow<AlbumHeaderState> = repository.browse
        .map { albumHeader(albumKey, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), albumHeader(albumKey, repository.browse.value))

    val pages = repository.albumPages(albumKey).cachedIn(viewModelScope)

    val badges: StateFlow<Map<Long, TagBadge>> = repository.tagBadges

    private val selectionState = MutableStateFlow(ItemSelection())
    val selection: StateFlow<ItemSelection> = selectionState.asStateFlow()
    private val actions = ItemActionController(repository, viewModelScope, onChanged = ::clearSelection)
    val actionPrompts = actions.prompts
    val inTrash: Boolean = albumKey == AlbumSources.TRASH

    fun longPressItem(id: Long) {
        selectionState.update { it.longPress(id) }
    }

    fun toggleItem(id: Long) {
        selectionState.update { it.tap(id) }
    }

    fun clearSelection() {
        selectionState.value = ItemSelection()
    }

    fun selectUntagged() {
        val scope = SearchScope.fromKey(albumKey)
        viewModelScope.launch {
            val ids = repository.untaggedIds(scope).toSet()
            selectionState.update { state ->
                if (!state.active) state else state.select(ids)
            }
        }
    }

    fun requestRename() {
        val id = selectionState.value.ids.singleOrNull() ?: return
        actions.requestRename(id)
    }

    fun rename(id: Long, baseName: String) = actions.rename(id, baseName)

    fun requestMove() = actions.requestMove(selectionState.value.ids)

    fun requestCopy() = actions.requestCopy(selectionState.value.ids)

    fun relocate(copy: Boolean, ids: List<Long>, dest: String) = actions.relocate(ids, dest, copy)

    fun favouriteSelection() = actions.favourite(selectionState.value.ids)

    fun trashSelection() = actions.trash(selectionState.value.ids, trashed = !inTrash)

    fun deleteSelection() = actions.delete(selectionState.value.ids)

    fun shareSelection() = actions.share(selectionState.value.ids)

    fun setColumns(columns: Int?) {
        val path = AlbumSources.folderPath(albumKey) ?: return
        repository.setAlbumColumns(path, columns)
    }

    fun setBackdrop(itemId: Long) {
        val path = AlbumSources.folderPath(albumKey) ?: return
        repository.setAlbumBackdrop(path, itemId)
    }

    fun clearBackdrop() {
        val path = AlbumSources.folderPath(albumKey) ?: return
        repository.setAlbumBackdrop(path, null)
    }

    fun onLaunchFinished(ok: Boolean) = actions.onLaunchFinished(ok)

    companion object {
        fun factory(repository: MediaRepository, albumKey: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { AlbumViewModel(repository, albumKey) }
        }
    }
}

@Composable
fun AlbumScreen(
    albumKey: String,
    onBack: () -> Unit,
    onOpenItem: (Int) -> Unit,
    onSearch: () -> Unit,
    revealItemId: Long? = null,
    showBack: Boolean = true,
    showCoverHeader: Boolean = true,
    onSelectionActiveChange: (Boolean) -> Unit = {},
    bottomContentPadding: Dp = 0.dp,
) {
    val graph = LocalSeiriGraph.current
    val viewModel: AlbumViewModel = viewModel(
        key = albumKey,
        factory = AlbumViewModel.factory(graph.repository, albumKey),
    )
    val header by viewModel.header.collectAsStateWithLifecycle()
    val pages = viewModel.pages.collectAsLazyPagingItems()
    val badges by viewModel.badges.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    LaunchedEffect(selection.active) { onSelectionActiveChange(selection.active) }
    DisposableEffect(Unit) {
        onDispose { onSelectionActiveChange(false) }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmTrashOpen by remember { mutableStateOf(false) }
    val confirmTrash by graph.preferences.confirmTrash.collectAsStateWithLifecycle(false)
    val cellDp = rememberGridCellDp(graph.preferences)
    FileActionHost(
        prompts = viewModel.actionPrompts,
        snackbarHostState = snackbarHostState,
        onLaunchFinished = viewModel::onLaunchFinished,
        onRename = viewModel::rename,
        onRelocate = viewModel::relocate,
    )
    if (confirmDelete) {
        DeleteConfirmDialog(
            count = selection.ids.size.coerceAtLeast(1),
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                viewModel.deleteSelection()
            },
        )
    }
    if (confirmTrashOpen) {
        TrashConfirmDialog(
            count = selection.ids.size.coerceAtLeast(1),
            onDismiss = { confirmTrashOpen = false },
            onConfirm = {
                confirmTrashOpen = false
                viewModel.trashSelection()
            },
        )
    }
    AlbumBrowseContent(
        albumKey = albumKey,
        header = header,
        pages = pages,
        badges = badges,
        revealItemId = revealItemId,
        selection = selection,
        onBack = onBack,
        onOpenItem = onOpenItem,
        onSearch = onSearch,
        onLongPressItem = viewModel::longPressItem,
        onToggleItem = viewModel::toggleItem,
        onClearSelection = viewModel::clearSelection,
        onSelectUntagged = viewModel::selectUntagged,
        snackbarHostState = snackbarHostState,
        inTrash = viewModel.inTrash,
        onFavourite = viewModel::favouriteSelection,
        onRename = if (selection.ids.size == 1) viewModel::requestRename else null,
        onMove = viewModel::requestMove,
        onCopy = viewModel::requestCopy,
        onTrash = {
            if (trashNeedsConfirm(confirmTrash, restoring = viewModel.inTrash)) {
                confirmTrashOpen = true
            } else {
                viewModel.trashSelection()
            }
        },
        onDelete = { confirmDelete = true },
        onShare = viewModel::shareSelection,
        onSetBackdrop = if (header.folderPath != null && selection.ids.size == 1) {
            { viewModel.setBackdrop(selection.ids.first()) }
        } else {
            null
        },
        onColumns = if (header.folderPath != null) viewModel::setColumns else null,
        onClearBackdrop = if (header.folderPath != null && header.backdropItemId != null) viewModel::clearBackdrop else null,
        cellDp = cellDp.intValue,
        onGridZoom = { zoom -> cellDp.intValue = cellDpAfterPinch(cellDp.intValue, zoom) },
        showBack = showBack,
        showCoverHeader = showCoverHeader,
        bottomContentPadding = bottomContentPadding,
    )
}

@Composable
private fun AlbumBrowseContent(
    albumKey: String,
    header: AlbumHeaderState,
    pages: androidx.paging.compose.LazyPagingItems<MediaItem>,
    badges: Map<Long, TagBadge>,
    revealItemId: Long?,
    selection: ItemSelection,
    onBack: () -> Unit,
    onOpenItem: (Int) -> Unit,
    onSearch: () -> Unit,
    onLongPressItem: (Long) -> Unit,
    onToggleItem: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onSelectUntagged: () -> Unit,
    snackbarHostState: SnackbarHostState,
    inTrash: Boolean,
    onFavourite: () -> Unit,
    onRename: (() -> Unit)?,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onTrash: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onSetBackdrop: (() -> Unit)?,
    onColumns: ((Int?) -> Unit)?,
    onClearBackdrop: (() -> Unit)?,
    cellDp: Int,
    onGridZoom: (Float) -> Unit,
    showBack: Boolean = true,
    showCoverHeader: Boolean = true,
    bottomContentPadding: Dp = 0.dp,
) {
    ClearSelectionOnBack(selection.active, onClearSelection)
    val cover = header.cover
    val waiting = header.loading && header.fileCount == 0 && pages.itemCount == 0
    val empty = !waiting && header.fileCount == 0 && pages.itemCount == 0 && pages.loadState.refresh !is LoadState.Loading
    if (!selection.active && cover == null && pages.itemCount == 0 && (waiting || empty || pages.loadState.refresh is LoadState.Loading)) {
        val loadingDescription = stringResource(UiR.string.loading)
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(bottom = bottomContentPadding)) {
                LibraryTopBar(
                    title = header.title.text(),
                    onBack = if (showBack) onBack else null,
                ) {
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(UiR.string.search))
                    }
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (waiting || pages.loadState.refresh is LoadState.Loading) {
                        CircularProgressIndicator(Modifier.semantics { contentDescription = loadingDescription })
                    } else {
                        Text(
                            stringResource(UiR.string.album_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
            }
        }
        return
    }
    val countLabel = pluralStringResource(UiR.plurals.item_count, header.fileCount.coerceAtLeast(pages.itemCount), header.fileCount.coerceAtLeast(pages.itemCount))
    val summary = stringResource(R.string.album_summary, FileSize.format(header.totalSizeBytes), countLabel)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = bottomContentPadding)) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(bottom = bottomContentPadding),
        ) {
            if (selection.active) {
                SelectionBar(
                    count = selection.ids.size,
                    onClear = onClearSelection,
                    onSelectUntagged = onSelectUntagged,
                    onFavourite = onFavourite,
                    onRename = onRename,
                    onMove = onMove,
                    onCopy = onCopy,
                    onTrash = onTrash,
                    onDelete = onDelete,
                    onShare = onShare,
                    inTrash = inTrash,
                    onSetBackdrop = onSetBackdrop,
                )
            } else if (showCoverHeader && cover != null) {
                AlbumHeader(
                    title = header.title.text(),
                    summary = summary,
                    cover = cover,
                    onBack = onBack,
                    showBack = showBack,
                    onSearch = onSearch,
                    thumbnail = { item, itemModifier -> MediaThumbnail(item, itemModifier) },
                    shareKey = SeiriShare.album(albumKey),
                    onColumns = onColumns,
                    onClearBackdrop = onClearBackdrop,
                )
            } else {
                LibraryTopBar(
                    title = header.title.text(),
                    onBack = if (showBack) onBack else null,
                ) {
                    AlbumLayoutMenu(onColumns, onClearBackdrop)
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(UiR.string.search))
                    }
                }
            }
            val columns = header.columns
            val gridState = rememberPagingRevealState(revealItemId, pages)
            if (pages.itemCount == 0 && pages.loadState.refresh is LoadState.Loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val gridModifier = if (columns == null) {
                    Modifier.fillMaxWidth().weight(1f).gridCellPinch(onGridZoom)
                } else {
                    Modifier.fillMaxWidth().weight(1f)
                }
                LazyVerticalGrid(
                    columns = if (columns == null) GridCells.Adaptive(cellDp.dp) else GridCells.Fixed(columns),
                    state = gridState,
                    modifier = gridModifier,
                    contentPadding = PaddingValues(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(
                        count = pages.itemCount,
                        key = pages.itemKey { it.id },
                    ) { index ->
                        val item = pages[index]
                        if (item == null) {
                            Box(
                                Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                        } else {
                            val badge = badges[item.id]
                            MediaGridCell(
                                item = item,
                                onClick = {
                                    if (selection.active) onToggleItem(item.id) else onOpenItem(index)
                                },
                                onLongClick = { onLongPressItem(item.id) },
                                selected = item.id in selection.ids,
                                thumbnail = { thumb, itemModifier ->
                                    MediaThumbnail(
                                        thumb,
                                        itemModifier.sharedTransitionKey(SeiriShare.media(thumb.id)),
                                    )
                                },
                                badge = badge,
                                showTags = badge != null,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AlbumContent(
    state: AlbumUiState,
    onBack: () -> Unit,
    onOpenItem: (Int) -> Unit,
    onSearch: () -> Unit = {},
    modifier: Modifier = Modifier,
    cellDp: Int = UserPreferences.GRID_CELL_DEFAULT_DP,
    columns: Int? = null,
    onGridZoom: ((Float) -> Unit)? = null,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit = { item, itemModifier ->
        MediaThumbnail(item, itemModifier)
    },
) {
    val loadingDescription = stringResource(UiR.string.loading)
    if (state.items.isEmpty()) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            topBar = {
                LibraryTopBar(
                    title = state.title.text(),
                    onBack = onBack,
                ) {
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(UiR.string.search))
                    }
                }
            },
        ) { innerPadding ->
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                if (state.loading) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = loadingDescription })
                } else {
                    Text(
                        stringResource(UiR.string.album_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
        return
    }

    val countLabel = pluralStringResource(UiR.plurals.item_count, state.items.size, state.items.size)
    val summary = stringResource(R.string.album_summary, FileSize.format(state.totalSizeBytes), countLabel)
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AlbumHeader(
                title = state.title.text(),
                summary = summary,
                cover = state.items.first(),
                onBack = onBack,
                onSearch = onSearch,
                thumbnail = thumbnail,
                shareKey = null,
            )
            val gridModifier = if (columns == null && onGridZoom != null) {
                Modifier.fillMaxWidth().weight(1f).gridCellPinch(onGridZoom)
            } else {
                Modifier.fillMaxWidth().weight(1f)
            }
            LazyVerticalGrid(
                columns = if (columns == null) GridCells.Adaptive(cellDp.dp) else GridCells.Fixed(columns),
                modifier = gridModifier,
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(state.items, key = { _, item -> item.id }) { index, item ->
                    MediaGridCell(
                        item = item,
                        onClick = { onOpenItem(index) },
                        thumbnail = { thumb, itemModifier ->
                            thumbnail(thumb, itemModifier.sharedTransitionKey(SeiriShare.media(thumb.id)))
                        },
                    )
                }
            }
        }
    }
}

/** Album and search action bar: 64 dp, 20 sp title, 3 dp elevation. */
@Composable
private fun LibraryTopBar(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    TopAppBar(
        modifier = Modifier.shadow(3.dp),
        expandedHeight = 64.dp,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        title = {
            Text(
                text = title,
                fontSize = 20.sp,
                lineHeight = 28.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                }
            }
        },
        actions = actions,
    )
}

@Composable
private fun AlbumLayoutMenu(
    onColumns: ((Int?) -> Unit)?,
    onClearBackdrop: (() -> Unit)?,
    iconTint: Color = Color.Unspecified,
) {
    if (onColumns == null && onClearBackdrop == null) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.album_more), tint = iconTint)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        if (onColumns != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.columns_auto)) },
                onClick = {
                    open = false
                    onColumns(null)
                },
            )
            for (count in 2..8) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.columns_count, count)) },
                    onClick = {
                        open = false
                        onColumns(count)
                    },
                )
            }
        }
        if (onClearBackdrop != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_clear_backdrop)) },
                onClick = {
                    open = false
                    onClearBackdrop()
                },
            )
        }
        }
    }
}

@Composable
private fun AlbumHeader(
    title: String,
    summary: String,
    cover: MediaItem,
    onBack: () -> Unit,
    showBack: Boolean = true,
    onSearch: () -> Unit,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit,
    shareKey: String? = null,
    onColumns: ((Int?) -> Unit)? = null,
    onClearBackdrop: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(188.dp),
    ) {
        thumbnail(cover, Modifier.fillMaxSize().sharedTransitionKey(shareKey))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                    ),
                ),
        )
        if (showBack) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(UiR.string.back),
                    tint = Color.White,
                )
            }
        }
        Row(Modifier.align(Alignment.TopEnd), verticalAlignment = Alignment.CenterVertically) {
            AlbumLayoutMenu(onColumns, onClearBackdrop, iconTint = Color.White)
            IconButton(onClick = onSearch) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = stringResource(UiR.string.search),
                    tint = Color.White,
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = summary,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
