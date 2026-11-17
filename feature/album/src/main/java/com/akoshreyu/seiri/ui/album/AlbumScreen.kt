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
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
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
import com.akoshreyu.seiri.data.TagBadge
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.ui.ClearSelectionOnBack
import com.akoshreyu.seiri.ui.DeleteConfirmDialog
import com.akoshreyu.seiri.ui.FileActionHost
import com.akoshreyu.seiri.ui.TrashConfirmDialog
import com.akoshreyu.seiri.ui.GridLevelOverlay
import com.akoshreyu.seiri.ui.GridPinchFrame
import com.akoshreyu.seiri.ui.GridZoomLevel
import com.akoshreyu.seiri.ui.GridZoomMotion
import com.akoshreyu.seiri.ui.gridPlaceholderColor
import com.akoshreyu.seiri.ui.gridLevelForAlbumColumns
import com.akoshreyu.seiri.ui.gridLevelNeighbour
import com.akoshreyu.seiri.ui.gridLevelPinch
import com.akoshreyu.seiri.ui.photoDragSelect
import com.akoshreyu.seiri.ui.rememberGridZoomLevel
import com.akoshreyu.seiri.ui.rememberSquareColumns
import com.akoshreyu.seiri.ui.scrollOffsetForViewportTop
import com.akoshreyu.seiri.ui.squareCellRect
import com.akoshreyu.seiri.ui.squareCellSize
import com.akoshreyu.seiri.ui.squareIndexAt
import com.akoshreyu.seiri.ui.trashNeedsConfirm
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaGridCell
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.SelectionBar
import com.akoshreyu.seiri.ui.justified.JustifiedLayout
import com.akoshreyu.seiri.ui.justified.JustifiedPagingRows
import com.akoshreyu.seiri.ui.justified.comfortableAspect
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
import kotlinx.coroutines.flow.first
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

    fun dragTo(order: List<Long>, underId: Long) {
        selectionState.update { it.dragTo(order, underId) }
    }

    fun endDrag() {
        selectionState.update { it.endDrag() }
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
    val zoomLevel = rememberGridZoomLevel(graph.preferences)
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
        onDrag = viewModel::dragTo,
        onDragEnd = viewModel::endDrag,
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
        level = zoomLevel.value,
        onLevel = { zoomLevel.value = it },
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
    onDrag: (List<Long>, Long) -> Unit,
    onDragEnd: () -> Unit,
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
    level: GridZoomLevel,
    onLevel: (GridZoomLevel) -> Unit,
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
            AlbumPagesGrid(
                pages = pages,
                badges = badges,
                revealItemId = revealItemId,
                selection = selection,
                level = level,
                fixedColumns = header.columns,
                onLevel = onLevel,
                onOpenItem = onOpenItem,
                onToggleItem = onToggleItem,
                onLongPressItem = onLongPressItem,
                onDrag = onDrag,
                onDragEnd = onDragEnd,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

@Composable
private fun AlbumPagesGrid(
    pages: androidx.paging.compose.LazyPagingItems<MediaItem>,
    badges: Map<Long, TagBadge>,
    revealItemId: Long?,
    selection: ItemSelection,
    level: GridZoomLevel,
    fixedColumns: Int?,
    onLevel: (GridZoomLevel) -> Unit,
    onOpenItem: (Int) -> Unit,
    onToggleItem: (Long) -> Unit,
    onLongPressItem: (Long) -> Unit,
    onDrag: (List<Long>, Long) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val widthPx = with(density) { config.screenWidthDp.dp.roundToPx() }
    val heightPx = with(density) { config.screenHeightDp.dp.roundToPx() }
    val mapped = gridLevelForAlbumColumns(fixedColumns, config.smallestScreenWidthDp)
    val shown = mapped ?: level
    val squareColumns = rememberSquareColumns(shown)
    val columns = fixedColumns ?: squareColumns
    val comfortable = fixedColumns == null && shown == GridZoomLevel.Comfortable
    var frame by remember { mutableStateOf(GridPinchFrame()) }
    var anchor by remember { mutableStateOf<PinchAnchor?>(null) }
    var layoutGeneration by remember { mutableIntStateOf(0) }
    var laidOutGeneration by remember { mutableIntStateOf(0) }
    val gridState = rememberPagingRevealState(revealItemId, pages)
    val listState = rememberLazyListState()
    var justified by remember { mutableStateOf(JustifiedLayout.Empty) }
    var viewportWidth by remember { mutableFloatStateOf(0f) }
    var viewportHeight by remember { mutableFloatStateOf(0f) }
    val gapPx = with(density) { GridZoomMotion.GUTTER_DP.dp.toPx() }
    fun contentScrollY(): Float {
        if (comfortable) {
            val row = justified.rows.getOrNull(listState.firstVisibleItemIndex)
            return (row?.y ?: 0) + listState.firstVisibleItemScrollOffset.toFloat()
        }
        val first = gridState.layoutInfo.visibleItemsInfo.minByOrNull { it.index }
        if (first == null || columns <= 0 || viewportWidth <= 0f) return 0f
        val cell = squareCellSize(viewportWidth, columns, gapPx)
        val row = first.index / columns
        return row * (cell + gapPx) - first.offset.y
    }
    val trackingPinch = frame.active || frame.progress > 0f || anchor != null
    val scrollY = if (trackingPinch) contentScrollY() else 0f
    val order = pages.itemSnapshotList.map { it?.id }
    val aspects = pages.itemSnapshotList.map { item ->
        if (item == null) 1f else item.comfortableAspect()
    }
    fun anchorIndex(): Int? {
        val contentYOffset = contentScrollY()
        val contentX = frame.centroid.x
        val contentY = frame.centroid.y + contentYOffset
        if (comfortable) {
            val row = justified.rowAtY(contentY) ?: return null
            val x = contentX.toInt()
            return (row.firstItem..row.lastItem).firstOrNull { candidate ->
                val place = justified.placements.getOrNull(candidate) ?: return@firstOrNull false
                x >= place.x && x < place.x + place.width
            }
        }
        val cell = squareCellSize(viewportWidth, columns, gapPx)
        return squareIndexAt(contentX, contentY, columns, cell, gapPx, pages.itemCount)
    }
    fun viewportTopOf(index: Int): Float {
        val contentYOffset = contentScrollY()
        if (comfortable) {
            val top = justified.placements.getOrNull(index)?.y?.toFloat() ?: return 0f
            return top - contentYOffset
        }
        val cell = squareCellSize(viewportWidth, columns, gapPx)
        return squareCellRect(index, columns, cell, gapPx).top - contentYOffset
    }
    fun itemAt(position: Offset): Long? {
        if (comfortable) {
            val contentY = position.y + contentScrollY()
            val row = justified.rowAtY(contentY) ?: return null
            val x = position.x.toInt()
            val index = (row.firstItem..row.lastItem).firstOrNull { candidate ->
                val place = justified.placements.getOrNull(candidate) ?: return@firstOrNull false
                x >= place.x && x < place.x + place.width
            } ?: return null
            return pages.itemSnapshotList.getOrNull(index)?.id
        }
        val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
            position.x >= info.offset.x &&
                position.x < info.offset.x + info.size.width &&
                position.y >= info.offset.y &&
                position.y < info.offset.y + info.size.height
        } ?: return null
        return pages.itemSnapshotList.getOrNull(hit.index)?.id
    }
    val gridModifier = modifier
        .onSizeChanged {
            viewportWidth = it.width.toFloat()
            viewportHeight = it.height.toFloat()
        }
        .gridLevelPinch(
            enabled = fixedColumns == null,
            canGoLarger = gridLevelNeighbour(shown, towardLarger = true) != null,
            canGoSmaller = gridLevelNeighbour(shown, towardLarger = false) != null,
            onFrame = { frame = it },
            onCommit = { larger ->
                val next = gridLevelNeighbour(shown, larger) ?: return@gridLevelPinch
                val index = anchorIndex()
                if (index != null) {
                    layoutGeneration += 1
                    anchor = PinchAnchor(
                        sourceLevel = shown,
                        level = next,
                        index = index,
                        viewportTop = viewportTopOf(index),
                        scrollY = contentScrollY(),
                        towardLarger = larger,
                        centroid = frame.centroid,
                        generation = layoutGeneration,
                    )
                }
                onLevel(next)
            },
        )
        .photoDragSelect(
            itemAt = ::itemAt,
            viewportHeightPx = { viewportHeight },
            scrollBy = { delta ->
                if (comfortable) listState.scrollBy(delta) else gridState.scrollBy(delta)
            },
            onLongPress = onLongPressItem,
            onMove = { id -> onDrag(order.mapNotNull { it }, id) },
            onEnd = onDragEnd,
        )
    val hold = anchor
    val drawn = if (hold != null && frame.progress <= 0.001f) {
        GridPinchFrame(
            active = true,
            progress = 1f,
            towardLarger = hold.towardLarger,
            centroid = hold.centroid,
        )
    } else {
        frame
    }
    val overlayLevel = hold?.sourceLevel ?: shown
    val overlayScroll = hold?.scrollY ?: scrollY
    LaunchedEffect(hold?.generation, shown) {
        val pending = hold ?: return@LaunchedEffect
        if (pending.level != shown) return@LaunchedEffect
        try {
            val delta = scrollOffsetForViewportTop(pending.viewportTop).toFloat()
            if (pending.level == GridZoomLevel.Comfortable && fixedColumns == null) {
                snapshotFlow { laidOutGeneration to justified.placements.size }
                    .first { (generation, size) ->
                        generation == pending.generation && (pages.itemCount == 0 || size >= pages.itemCount)
                    }
                justified.rowOfItem(pending.index)?.let { row ->
                    listState.scrollToItem(row.index)
                    if (delta != 0f) listState.scrollBy(delta)
                }
            } else if (pending.index < pages.itemCount) {
                gridState.scrollToItem(pending.index)
                if (delta != 0f) gridState.scrollBy(delta)
            }
        } finally {
            if (anchor?.generation == pending.generation) anchor = null
        }
    }
    Box(gridModifier) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = if (drawn.progress > 0.001f) 0f else 1f
                    val scale = if (drawn.progress <= 0.001f) drawn.rubber else 1f
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            if (pages.itemCount == 0 && pages.loadState.refresh is LoadState.Loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (comfortable) {
                JustifiedPagingRows(
                    pages = pages,
                    aspectOf = { it.comfortableAspect() },
                    modifier = Modifier.fillMaxSize(),
                    gap = GridZoomMotion.COMFORTABLE_GUTTER_DP.dp,
                    state = listState,
                    onLayout = { layout ->
                        justified = layout
                        laidOutGeneration = layoutGeneration
                    },
                ) { item, index ->
                    PagingCell(item, index, badges, selection, onOpenItem, onToggleItem, square = false)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns.coerceAtLeast(1)),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(0.dp),
                    horizontalArrangement = Arrangement.spacedBy(GridZoomMotion.GUTTER_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(GridZoomMotion.GUTTER_DP.dp),
                ) {
                    items(count = pages.itemCount, key = pages.itemKey { it.id }) { index ->
                        PagingCell(
                            item = pages[index],
                            index = index,
                            badges = badges,
                            selection = selection,
                            onOpenItem = onOpenItem,
                            onToggleItem = onToggleItem,
                            square = true,
                        )
                    }
                }
            }
        }
        val overlayNeighbour = gridLevelNeighbour(overlayLevel, drawn.towardLarger)
        GridLevelOverlay(
            frame = drawn,
            level = overlayLevel,
            smallestWidthDp = config.smallestScreenWidthDp,
            widthPx = widthPx,
            heightPx = heightPx,
            viewportWidthPx = viewportWidth,
            viewportHeightPx = viewportHeight,
            scrollY = overlayScroll,
            count = pages.itemCount,
            aspects = aspects,
        ) { index ->
            PagingCell(
                item = pages.itemSnapshotList.getOrNull(index),
                index = index,
                badges = badges,
                selection = selection,
                onOpenItem = onOpenItem,
                onToggleItem = onToggleItem,
                square = overlayLevel != GridZoomLevel.Comfortable &&
                    overlayNeighbour != GridZoomLevel.Comfortable,
                clicksEnabled = false,
            )
        }
    }
}

private data class PinchAnchor(
    val sourceLevel: GridZoomLevel,
    val level: GridZoomLevel,
    val index: Int,
    val viewportTop: Float,
    val scrollY: Float,
    val towardLarger: Boolean,
    val centroid: Offset,
    val generation: Int,
)

@Composable
private fun PagingCell(
    item: MediaItem?,
    index: Int,
    badges: Map<Long, TagBadge>,
    selection: ItemSelection,
    onOpenItem: (Int) -> Unit,
    onToggleItem: (Long) -> Unit,
    square: Boolean,
    clicksEnabled: Boolean = true,
) {
    if (item == null) {
        Box(
            Modifier
                .then(if (square) Modifier.aspectRatio(1f) else Modifier.fillMaxSize())
                .background(gridPlaceholderColor()),
        )
        return
    }
    val badge = badges[item.id]
    MediaGridCell(
        item = item,
        square = square,
        selectionActive = selection.active,
        clicksEnabled = clicksEnabled,
        onClick = {
            if (selection.active) onToggleItem(item.id) else onOpenItem(index)
        },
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

@Composable
fun AlbumContent(
    state: AlbumUiState,
    onBack: () -> Unit,
    onOpenItem: (Int) -> Unit,
    onSearch: () -> Unit = {},
    modifier: Modifier = Modifier,
    columns: Int? = null,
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
            val dayColumns = rememberSquareColumns(GridZoomLevel.Day)
            LazyVerticalGrid(
                columns = GridCells.Fixed((columns ?: dayColumns).coerceAtLeast(1)),
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(0.dp),
                horizontalArrangement = Arrangement.spacedBy(GridZoomMotion.GUTTER_DP.dp),
                verticalArrangement = Arrangement.spacedBy(GridZoomMotion.GUTTER_DP.dp),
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
