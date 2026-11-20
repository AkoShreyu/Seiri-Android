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
import android.view.HapticFeedbackConstants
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.akoshreyu.seiri.ui.ClipboardCopy
import com.akoshreyu.seiri.ui.Lora
import androidx.compose.material3.HorizontalDivider
import com.akoshreyu.seiri.tags.search.SearchSort
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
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
import com.akoshreyu.seiri.ui.DatePill
import com.akoshreyu.seiri.ui.DateScrubber
import com.akoshreyu.seiri.ui.DateSectionHeader
import com.akoshreyu.seiri.ui.GridHeaderMotion
import com.akoshreyu.seiri.ui.GridSlot
import com.akoshreyu.seiri.ui.SectionGeometry
import com.akoshreyu.seiri.ui.SectionGrain
import com.akoshreyu.seiri.ui.SectionSpan
import com.akoshreyu.seiri.ui.activeSectionIndex
import com.akoshreyu.seiri.ui.cellAt
import com.akoshreyu.seiri.ui.cellMediaAt
import com.akoshreyu.seiri.ui.rowMediaAt
import com.akoshreyu.seiri.ui.scrubMediaIndex
import com.akoshreyu.seiri.ui.sectionTitleLabel
import com.akoshreyu.seiri.ui.datePillVisible
import com.akoshreyu.seiri.ui.fillBuckets
import com.akoshreyu.seiri.ui.layoutComfortableSections
import com.akoshreyu.seiri.ui.layoutSquareSections
import com.akoshreyu.seiri.ui.scrollFraction
import com.akoshreyu.seiri.ui.sectionGrain
import com.akoshreyu.seiri.ui.sectionSpans
import com.akoshreyu.seiri.ui.sectionTitle
import com.akoshreyu.seiri.ui.sectionTitleText
import com.akoshreyu.seiri.ui.timeBucket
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
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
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

enum class AlbumGrouping {
    Day,
    Month,
    None,
}

class AlbumViewModel(
    private val repository: MediaRepository,
    private val albumKey: String,
) : ViewModel() {
    val header: StateFlow<AlbumHeaderState> = repository.browse
        .map { albumHeader(albumKey, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), albumHeader(albumKey, repository.browse.value))

    private val sortState = MutableStateFlow(SearchSort.Newest)
    val sort: StateFlow<SearchSort> = sortState.asStateFlow()

    private val groupingState = MutableStateFlow(AlbumGrouping.Day)
    val grouping: StateFlow<AlbumGrouping> = groupingState.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val pages = sortState.flatMapLatest { sortOrder ->
        repository.albumPages(albumKey, sortOrder)
    }.cachedIn(viewModelScope)

    fun setSort(newSort: SearchSort) {
        sortState.value = newSort
    }

    fun setGrouping(newGrouping: AlbumGrouping) {
        groupingState.value = newGrouping
    }

    val badges: StateFlow<Map<Long, TagBadge>> = repository.tagBadges

    private val selectionState = MutableStateFlow(ItemSelection())
    val selection: StateFlow<ItemSelection> = selectionState.asStateFlow()
    val scrubTimes: StateFlow<LongArray> = repository.albumSortTimes(albumKey)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LongArray(0))
    private val actions = ItemActionController(repository, viewModelScope, onChanged = ::clearSelection)

    init {
        viewModelScope.launch {
            repository.browse.collect {
                val checked = selectionState.value.ids
                if (checked.isEmpty()) return@collect
                val present = repository.idsInAlbum(albumKey, checked)
                selectionState.update { state -> state.pruneAbsent(checked, present) }
            }
        }
    }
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

    /** Header tap selects the loaded ids in that day or month, or clears them when they are all in. */
    fun selectSection(ids: List<Long>) {
        if (ids.isEmpty()) return
        selectionState.update { state ->
            val picked = ids.toSet()
            val base = state.endDrag()
            if (picked.all { it in base.ids }) {
                val next = base.ids - picked
                if (next.isEmpty()) ItemSelection() else base.copy(ids = next)
            } else {
                base.copy(active = true, ids = base.ids + picked)
            }
        }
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
    onOpenItem: (Int, Long, String) -> Unit,
    onSearch: () -> Unit,
    revealItemId: Long? = null,
    showBack: Boolean = true,
    showCoverHeader: Boolean = true,
    onSelectionActiveChange: (Boolean) -> Unit = {},
    bottomContentPadding: Dp = 0.dp,
    onOpenSettings: (() -> Unit)? = null,
) {
    val graph = LocalSeiriGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = graph.preferences
    val showUntagged by preferences.showUntaggedCounts.collectAsStateWithLifecycle(false)
    val showCountBadges by preferences.showTagCountBadges.collectAsStateWithLifecycle(false)
    val gridSpacing by preferences.gridSpacingDp.collectAsStateWithLifecycle(3)
    val copiedMessage = stringResource(UiR.string.copied_to_clipboard)
    val viewModel: AlbumViewModel = viewModel(
        key = albumKey,
        factory = AlbumViewModel.factory(graph.repository, albumKey),
    )
    val currentSort by viewModel.sort.collectAsStateWithLifecycle()
    val currentGrouping by viewModel.grouping.collectAsStateWithLifecycle()
    val header by viewModel.header.collectAsStateWithLifecycle()
    val pages = viewModel.pages.collectAsLazyPagingItems()
    val badges by viewModel.badges.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val scrubTimes by viewModel.scrubTimes.collectAsStateWithLifecycle()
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
        scrubTimes = scrubTimes,
        onBack = onBack,
        onOpenItem = { index, itemId -> onOpenItem(index, itemId, currentSort.key) },
        onSearch = onSearch,
        onLongPressItem = viewModel::longPressItem,
        onDrag = viewModel::dragTo,
        onDragEnd = viewModel::endDrag,
        onSelectSection = viewModel::selectSection,
        onToggleItem = viewModel::toggleItem,
        onClearSelection = viewModel::clearSelection,
        onSelectUntagged = viewModel::selectUntagged,
        snackbarHostState = snackbarHostState,
        inTrash = viewModel.inTrash,
        onFavourite = viewModel::favouriteSelection,
        onRename = if (selection.ids.size == 1) viewModel::requestRename else null,
        onMove = viewModel::requestMove,
        onCopy = {
            val items = pages.itemSnapshotList.filterNotNull().filter { it.id in selection.ids }
            ClipboardCopy.copyMediaList(context, items)
            viewModel.clearSelection()
            scope.launch { snackbarHostState.showSnackbar(copiedMessage) }
        },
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
        level = zoomLevel.value,
        onLevel = { zoomLevel.value = it },
        showBack = showBack,
        showCoverHeader = showCoverHeader,
        bottomContentPadding = bottomContentPadding,
        onOpenSettings = onOpenSettings,
        showUntagged = showUntagged,
        showCountBadges = showCountBadges,
        gridSpacing = gridSpacing,
        currentSort = currentSort,
        currentGrouping = currentGrouping,
        onSort = viewModel::setSort,
        onGrouping = viewModel::setGrouping,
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
    scrubTimes: LongArray,
    onBack: () -> Unit,
    onOpenItem: (Int, Long) -> Unit,
    onSearch: () -> Unit,
    onLongPressItem: (Long) -> Unit,
    onDrag: (List<Long>, Long) -> Unit,
    onDragEnd: () -> Unit,
    onSelectSection: (List<Long>) -> Unit,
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
    level: GridZoomLevel,
    onLevel: (GridZoomLevel) -> Unit,
    showBack: Boolean = true,
    showCoverHeader: Boolean = true,
    bottomContentPadding: Dp = 0.dp,
    onOpenSettings: (() -> Unit)? = null,
    showUntagged: Boolean = false,
    showCountBadges: Boolean = false,
    gridSpacing: Int = 3,
    currentSort: SearchSort = SearchSort.Newest,
    currentGrouping: AlbumGrouping = AlbumGrouping.Day,
    onSort: (SearchSort) -> Unit = {},
    onGrouping: (AlbumGrouping) -> Unit = {},
) {
    ClearSelectionOnBack(selection.active, onClearSelection)
    val cover = header.cover
    val waiting = header.loading && header.fileCount == 0 && pages.itemCount == 0
    val empty = !waiting && header.fileCount == 0 && pages.itemCount == 0 && pages.loadState.refresh !is LoadState.Loading
    if (!selection.active && cover == null && pages.itemCount == 0 && (waiting || empty || pages.loadState.refresh is LoadState.Loading)) {
        val loadingDescription = stringResource(UiR.string.loading)
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                LibraryTopBar(
                    title = if (!showBack) stringResource(UiR.string.app_display_name) else header.title.text(),
                    onBack = if (showBack) onBack else null,
                ) {
                    SortGroupMenu(currentSort, currentGrouping, onSort, onGrouping)
                    if (!showBack) {
                        IconButton(onClick = { onOpenSettings?.invoke() }) {
                            Icon(Icons.Outlined.Settings, contentDescription = stringResource(UiR.string.settings))
                        }
                    } else {
                        IconButton(onClick = onSearch) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(UiR.string.search))
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(Modifier.fillMaxSize().padding(innerPadding).padding(bottom = bottomContentPadding), contentAlignment = Alignment.Center) {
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
        return
    }
    val countLabel = pluralStringResource(UiR.plurals.item_count, header.fileCount.coerceAtLeast(pages.itemCount), header.fileCount.coerceAtLeast(pages.itemCount))
    val summary = stringResource(R.string.album_summary, FileSize.format(header.totalSizeBytes), countLabel)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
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
            } else {
                LibraryTopBar(
                    title = if (!showBack) stringResource(UiR.string.app_display_name) else "",
                    onBack = if (showBack) onBack else null,
                ) {
                    SortGroupMenu(currentSort, currentGrouping, onSort, onGrouping)
                    if (!showBack) {
                        IconButton(onClick = { onOpenSettings?.invoke() }) {
                            Icon(Icons.Outlined.Settings, contentDescription = stringResource(UiR.string.settings))
                        }
                    } else {
                        IconButton(onClick = onSearch) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(UiR.string.search))
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = bottomContentPadding)) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!selection.active && showBack) {
                CompactAlbumHeader(
                    title = header.title.text(),
                    summary = summary,
                )
            }
            AlbumPagesGrid(
                pages = pages,
                badges = badges,
                revealItemId = revealItemId,
                selection = selection,
                scrubTimes = scrubTimes,
                level = level,
                fixedColumns = null,
                onLevel = onLevel,
                onOpenItem = onOpenItem,
                onToggleItem = onToggleItem,
                onLongPressItem = onLongPressItem,
                onDrag = onDrag,
                onDragEnd = onDragEnd,
                onSelectSection = onSelectSection,
                bottomContentPadding = bottomContentPadding,
                showUntagged = showUntagged,
                showCountBadges = showCountBadges,
                gridSpacing = gridSpacing,
                grouping = currentGrouping,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

@Composable
private fun SortGroupMenu(
    currentSort: SearchSort,
    currentGrouping: AlbumGrouping,
    onSort: (SearchSort) -> Unit,
    onGrouping: (AlbumGrouping) -> Unit,
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { sortMenuOpen = true }) {
            Icon(
                Icons.AutoMirrored.Filled.Sort,
                contentDescription = stringResource(R.string.menu_sort),
            )
        }
        DropdownMenu(
            expanded = sortMenuOpen,
            onDismissRequest = { sortMenuOpen = false },
        ) {
            Text(
                text = stringResource(R.string.sort_section),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sort_newest)) },
                leadingIcon = if (currentSort == SearchSort.Newest) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onSort(SearchSort.Newest)
                    sortMenuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sort_oldest)) },
                leadingIcon = if (currentSort == SearchSort.Oldest) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onSort(SearchSort.Oldest)
                    sortMenuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sort_name)) },
                leadingIcon = if (currentSort == SearchSort.Name) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onSort(SearchSort.Name)
                    sortMenuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sort_size)) },
                leadingIcon = if (currentSort == SearchSort.Size) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onSort(SearchSort.Size)
                    sortMenuOpen = false
                },
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = stringResource(R.string.group_section),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.group_day)) },
                leadingIcon = if (currentGrouping == AlbumGrouping.Day) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onGrouping(AlbumGrouping.Day)
                    sortMenuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.group_month)) },
                leadingIcon = if (currentGrouping == AlbumGrouping.Month) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onGrouping(AlbumGrouping.Month)
                    sortMenuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.group_none)) },
                leadingIcon = if (currentGrouping == AlbumGrouping.None) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onGrouping(AlbumGrouping.None)
                    sortMenuOpen = false
                },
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
    scrubTimes: LongArray,
    level: GridZoomLevel,
    fixedColumns: Int?,
    onLevel: (GridZoomLevel) -> Unit,
    onOpenItem: (Int, Long) -> Unit,
    onToggleItem: (Long) -> Unit,
    onLongPressItem: (Long) -> Unit,
    onDrag: (List<Long>, Long) -> Unit,
    onDragEnd: () -> Unit,
    onSelectSection: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 0.dp,
    showUntagged: Boolean = false,
    showCountBadges: Boolean = false,
    gridSpacing: Int = 3,
    grouping: AlbumGrouping = AlbumGrouping.Day,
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
    val trackingPinch = frame.active || frame.progress > 0f || anchor != null
    var pinchGeneration by remember { mutableIntStateOf(0) }
    var viewportWidth by remember { mutableFloatStateOf(0f) }
    var viewportHeight by remember { mutableFloatStateOf(0f) }
    val gapPx = with(density) { gridSpacing.dp.toPx() }
    val zone = remember { java.time.ZoneId.systemDefault() }
    val today = remember(zone) { java.time.LocalDate.now(zone) }
    val headerPx = with(density) { GridHeaderMotion.HEIGHT_DP.dp.toPx() }
    val snapshot = pages.itemSnapshotList
    val pageCount = pages.itemCount
    fun buckets(grain: SectionGrain): List<Long?> {
        if (scrubTimes.size == pageCount && pageCount > 0) {
            return List(pageCount) { index -> timeBucket(scrubTimes[index], grain, zone) }
        }
        return fillBuckets(
            List(pageCount) { index ->
                snapshot.getOrNull(index)?.sortTimeMillis()?.let { timeBucket(it, grain, zone) }
            },
        )
    }
    val daySpans = remember(snapshot, scrubTimes, zone, pageCount) { sectionSpans(buckets(SectionGrain.Day)) }
    val monthSpans = if (shown == GridZoomLevel.Month || trackingPinch || grouping == AlbumGrouping.Month) {
        remember(snapshot, scrubTimes, zone, pageCount) { sectionSpans(buckets(SectionGrain.Month)) }
    } else {
        emptyList()
    }
    val spans = when (grouping) {
        AlbumGrouping.None -> if (pageCount > 0) listOf(SectionSpan(bucket = null, start = 0, endExclusive = pageCount)) else emptyList()
        AlbumGrouping.Month -> monthSpans
        AlbumGrouping.Day -> if (shown == GridZoomLevel.Month) monthSpans else daySpans
    }
    val headerGrain = if (grouping == AlbumGrouping.Month || shown == GridZoomLevel.Month) SectionGrain.Month else SectionGrain.Day
    val aspects = if (comfortable || trackingPinch) {
        remember(snapshot) {
            List(pageCount) { index ->
                val item = snapshot.getOrNull(index)
                if (item == null) 1f else item.comfortableAspect()
            }
        }
    } else {
        emptyList()
    }
    val squareGeometry = if (comfortable) SectionGeometry.Empty else remember(spans, columns, viewportWidth, gapPx, headerPx) { layoutSquareSections(
        spans,
        columns.coerceAtLeast(1),
        squareCellSize(viewportWidth, columns, gapPx),
        gapPx,
        headerPx,
    ) }
    val comfortableGap = with(density) { GridZoomMotion.COMFORTABLE_GUTTER_DP.dp.roundToPx() }
    val comfortableGeometry = if (!comfortable) SectionGeometry.Empty else remember(spans, aspects, viewportWidth, comfortableGap, headerPx, density) { layoutComfortableSections(
        spans,
        aspects,
        viewportWidth.toInt(),
        comfortableGap,
        headerPx,
        with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.TARGET_ROW_HEIGHT_DP.dp.roundToPx() },
        with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.MIN_ROW_HEIGHT_DP.dp.roundToPx() },
        with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.MAX_ROW_HEIGHT_DP.dp.roundToPx() },
        with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.MIN_HORIZONTAL_GAP_DP.dp.roundToPx() },
    ) }
    val geometry = if (comfortable) comfortableGeometry else squareGeometry
    val gridState = rememberPagingRevealState(revealItemId, pages) { media ->
        geometry.mediaSlot.getOrElse(media) { media }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    fun contentScrollY(): Float {
        if (comfortable) {
            val first = listState.layoutInfo.visibleItemsInfo.minByOrNull { it.index } ?: return 0f
            val top = geometry.slotTops.getOrNull(first.index) ?: return 0f
            return top - first.offset
        }
        val first = gridState.layoutInfo.visibleItemsInfo.minByOrNull { it.index } ?: return 0f
        val top = geometry.slotTops.getOrNull(first.index) ?: return 0f
        return top - first.offset.y
    }
    val scrollY = if (trackingPinch) contentScrollY() else 0f
    fun anchorIndex(): Int? = cellAt(
        geometry.cellRects,
        frame.centroid.x,
        frame.centroid.y + contentScrollY(),
    )
    fun viewportTopOf(index: Int): Float {
        val rect = geometry.cellRects.getOrNull(index) ?: return 0f
        return rect.top - contentScrollY()
    }
    fun mediaId(index: Int): Long? = pages.peek(index)?.id
    fun itemAt(position: Offset): Long? {
        if (comfortable) {
            val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                position.y >= info.offset && position.y < info.offset + info.size
            } ?: return null
            val slot = geometry.slots.getOrNull(hit.index) as? GridSlot.Row ?: return null
            val media = rowMediaAt(
                geometry.cellRects,
                slot.media,
                position.x,
                position.y - hit.offset,
            ) ?: return null
            return mediaId(media)
        }
        val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
            position.x >= info.offset.x &&
                position.x < info.offset.x + info.size.width &&
                position.y >= info.offset.y &&
                position.y < info.offset.y + info.size.height
        }
        val fromSlot = hit?.let { cellMediaAt(geometry.slots, it.index) }?.let { mediaId(it) }
        if (fromSlot != null) return fromSlot
        val media = cellAt(geometry.cellRects, position.x, position.y + contentScrollY()) ?: return null
        return mediaId(media)
    }
    val dragModifier = Modifier.photoDragSelect(
        itemAt = ::itemAt,
        viewportHeightPx = { viewportHeight },
        scrollBy = { delta ->
            if (comfortable) listState.scrollBy(delta) else gridState.scrollBy(delta)
        },
        onLongPress = onLongPressItem,
        onMove = { id -> onDrag(pages.itemSnapshotList.mapNotNull { it?.id }, id) },
        onEnd = onDragEnd,
    )
    val gridModifier = modifier
        .onSizeChanged {
            viewportWidth = it.width.toFloat()
            viewportHeight = it.height.toFloat()
        }
        .gridLevelPinch(
            enabled = fixedColumns == null,
            canGoLarger = shown != GridZoomLevel.Comfortable || pages.itemCount > 0,
            canGoSmaller = gridLevelNeighbour(shown, towardLarger = false) != null,
            onFrame = { frame = it },
            onCommit = { larger ->
                if (larger && shown == GridZoomLevel.Comfortable) {
                    val index = anchorIndex()
                    val item = index?.let { pages.peek(it) }
                    if (index != null && item != null) {
                        onOpenItem(index, item.id)
                    }
                    return@gridLevelPinch
                }
                val next = gridLevelNeighbour(shown, larger) ?: return@gridLevelPinch
                val index = anchorIndex()
                if (index != null) {
                    pinchGeneration += 1
                    anchor = PinchAnchor(
                        sourceLevel = shown,
                        level = next,
                        index = index,
                        viewportTop = viewportTopOf(index),
                        scrollY = contentScrollY(),
                        towardLarger = larger,
                        centroid = frame.centroid,
                        generation = pinchGeneration,
                    )
                }
                onLevel(next)
            },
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
    LaunchedEffect(hold?.generation, shown) {
        val pending = hold ?: return@LaunchedEffect
        if (pending.level != shown) return@LaunchedEffect
        try {
            val delta = scrollOffsetForViewportTop(pending.viewportTop).toFloat()
            val slot = geometry.mediaSlot.getOrElse(pending.index) { pending.index }
            if (pending.level == GridZoomLevel.Comfortable && fixedColumns == null) {
                snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
                listState.scrollToItem(slot)
                if (delta != 0f) listState.scrollBy(delta)
            } else if (pending.index < pages.itemCount) {
                snapshotFlow { gridState.layoutInfo.viewportSize.height }.first { it > 0 }
                gridState.scrollToItem(slot)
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
                    val scale = if (drawn.active && drawn.scale > 0f) {
                        drawn.scale.coerceIn(0.75f, 1.35f)
                    } else if (drawn.progress <= 0.001f) {
                        drawn.rubber.coerceIn(0.85f, 1.15f)
                    } else {
                        1f
                    }
                    scaleX = scale
                    scaleY = scale
                    if (viewportWidth > 0f && viewportHeight > 0f && drawn.centroid != Offset.Zero) {
                        transformOrigin = TransformOrigin(
                            (drawn.centroid.x / viewportWidth).coerceIn(0f, 1f),
                            (drawn.centroid.y / viewportHeight).coerceIn(0f, 1f),
                        )
                    }
                },
        ) {
            if (pages.itemCount == 0 && pages.loadState.refresh is LoadState.Loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (comfortable) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().then(dragModifier),
                    contentPadding = PaddingValues(bottom = bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(GridZoomMotion.COMFORTABLE_GUTTER_DP.dp),
                ) {
                    items(
                        count = geometry.slots.size,
                        key = { slotKey(geometry.slots[it], snapshot) },
                        contentType = { slotContentType(geometry.slots[it]) },
                    ) { index ->
                        when (val slot = geometry.slots[index]) {
                            is GridSlot.Header -> SectionHeaderSlot(
                                span = spans[slot.section],
                                snapshot = snapshot,
                                today = today,
                                grain = headerGrain,
                                selection = selection,
                                onSelectSection = onSelectSection,
                            )
                            is GridSlot.Row -> Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(with(density) { slot.height.toDp() }),
                            ) {
                                for (media in slot.media) {
                                    val rect = geometry.cellRects.getOrNull(media) ?: continue
                                    Box(
                                        Modifier
                                            .offset { IntOffset(rect.left.roundToInt(), 0) }
                                            .size(
                                                with(density) { rect.width.toDp() },
                                                with(density) { rect.height.toDp() },
                                            ),
                                    ) {
                                        PagingCell(
                                            pages[media],
                                            media,
                                            badges,
                                            selection,
                                            onOpenItem,
                                            onToggleItem,
                                            onLongPressItem,
                                            square = false,
                                            showUntagged = showUntagged,
                                            showCountBadges = showCountBadges,
                                        )
                                    }
                                }
                            }
                            is GridSlot.Cell -> Unit
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns.coerceAtLeast(1)),
                    state = gridState,
                    modifier = Modifier.fillMaxSize().then(dragModifier),
                    contentPadding = PaddingValues(bottom = bottomContentPadding),
                    horizontalArrangement = Arrangement.spacedBy(gridSpacing.dp),
                    verticalArrangement = Arrangement.spacedBy(gridSpacing.dp),
                ) {
                    items(
                        count = geometry.slots.size,
                        key = { slotKey(geometry.slots[it], snapshot) },
                        span = { index ->
                            if (geometry.slots[index] is GridSlot.Header) {
                                GridItemSpan(maxLineSpan)
                            } else {
                                GridItemSpan(1)
                            }
                        },
                        contentType = { slotContentType(geometry.slots[it]) },
                    ) { index ->
                        when (val slot = geometry.slots[index]) {
                            is GridSlot.Header -> SectionHeaderSlot(
                                span = spans[slot.section],
                                snapshot = snapshot,
                                today = today,
                                grain = headerGrain,
                                selection = selection,
                                onSelectSection = onSelectSection,
                            )
                            is GridSlot.Cell -> PagingCell(
                                item = pages[slot.mediaIndex],
                                index = slot.mediaIndex,
                                badges = badges,
                                selection = selection,
                                onOpenItem = onOpenItem,
                                onToggleItem = onToggleItem,
                                onLongPressItem = onLongPressItem,
                                square = true,
                                showUntagged = showUntagged,
                                showCountBadges = showCountBadges,
                            )
                            is GridSlot.Row -> Unit
                        }
                    }
                }
            }
        }
        AlbumDateChrome(
            geometry = geometry,
            scrollY = { contentScrollY() },
            selectionActive = selection.active,
            scrolling = if (comfortable) listState.isScrollInProgress else gridState.isScrollInProgress,
            viewportHeight = viewportHeight,
            today = today,
            grain = headerGrain,
            scrubTimes = scrubTimes,
            zone = zone,
            onScrub = { media ->
                val slot = geometry.mediaSlot.getOrElse(media) { media }
                scope.launch {
                    if (comfortable) listState.scrollToItem(slot) else gridState.scrollToItem(slot)
                }
            },
        )
    }
}

private fun slotKey(slot: GridSlot, snapshot: List<MediaItem?>): Any = when (slot) {
    is GridSlot.Header -> "h${slot.section}"
    is GridSlot.Cell -> snapshot.getOrNull(slot.mediaIndex)?.id ?: "c${slot.mediaIndex}"
    is GridSlot.Row -> "r${slot.media.first}"
}

private fun slotContentType(slot: GridSlot): String = when (slot) {
    is GridSlot.Header -> "header"
    is GridSlot.Cell -> "cell"
    is GridSlot.Row -> "row"
}

@Composable
private fun SectionHeaderSlot(
    span: SectionSpan,
    snapshot: List<MediaItem?>,
    today: java.time.LocalDate,
    grain: SectionGrain,
    selection: ItemSelection,
    onSelectSection: (List<Long>) -> Unit,
) {
    val bucket = span.bucket ?: return
    val ids = (span.start until span.endExclusive).mapNotNull { snapshot.getOrNull(it)?.id }
    DateSectionHeader(
        title = sectionTitleText(sectionTitle(bucket, grain, today)),
        selectionActive = selection.active,
        checked = ids.isNotEmpty() && ids.all { it in selection.ids },
        onClick = { onSelectSection(ids) },
    )
}

@Composable
private fun AlbumDateChrome(
    geometry: SectionGeometry,
    scrollY: () -> Float,
    selectionActive: Boolean,
    scrolling: Boolean,
    viewportHeight: Float,
    today: java.time.LocalDate,
    grain: SectionGrain,
    scrubTimes: LongArray,
    zone: java.time.ZoneId,
    onScrub: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val threshold = with(density) { GridHeaderMotion.PILL_HIDE_DP.dp.toPx() }
    val todayText = stringResource(com.akoshreyu.seiri.ui.R.string.date_today)
    val yesterdayText = stringResource(com.akoshreyu.seiri.ui.R.string.date_yesterday)
    val labels = remember(geometry.spans, grain, today, todayText, yesterdayText) {
        geometry.spans.map { span ->
            val bucket = span.bucket ?: return@map null
            sectionTitleLabel(sectionTitle(bucket, grain, today), todayText, yesterdayText)
        }
    }
    val pill by remember(geometry.headerTops, scrollY, selectionActive, threshold, labels) {
        derivedStateOf {
            val y = scrollY()
            val section = activeSectionIndex(geometry.headerTops, y)
            val headerY = if (section >= 0) geometry.headerTops[section] - y else 0f
            if (section >= 0 && datePillVisible(headerY, threshold, selectionActive)) labels.getOrNull(section) else null
        }
    }
    var visible by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var bubble by remember { mutableStateOf<String?>(null) }
    val view = LocalView.current
    val totalMedia = maxOf(scrubTimes.size, geometry.cellRects.size)
    LaunchedEffect(scrolling, dragging) {
        if (dragging || scrolling) {
            visible = true
            return@LaunchedEffect
        }
        if (visible) {
            delay(GridHeaderMotion.SCRUBBER_HIDE_MS.toLong())
            visible = false
        }
    }
    fun labelAt(fraction: Float): String? {
        if (totalMedia <= 0) return null
        val media = scrubMediaIndex(fraction, geometry.cellRects.size, scrubTimes.size)
        val time = scrubTimes.getOrNull(media)
        if (time != null) {
            return sectionTitleLabel(
                sectionTitle(timeBucket(time, grain, zone), grain, today),
                todayText,
                yesterdayText,
            )
        }
        val index = geometry.spans.indexOfFirst { media in it.start until it.endExclusive }
        return labels.getOrNull(index)
    }
    fun scrubMedia(fraction: Float): Int = scrubMediaIndex(fraction, geometry.cellRects.size, scrubTimes.size)
    Box(Modifier.fillMaxSize()) {
        val currentPill = pill
        if (currentPill != null) {
            DatePill(
                currentPill,
                Modifier
                    .align(Alignment.TopStart)
                    .padding(GridHeaderMotion.PILL_MARGIN_DP.dp),
            )
        }
        DateScrubber(
            visible = visible,
            dragging = dragging,
            fraction = {
                if (dragging) dragFraction else scrollFraction(scrollY(), geometry.contentHeight, viewportHeight)
            },
            bubble = bubble,
            onDragStart = { fraction ->
                dragging = true
                dragFraction = fraction
                val next = labelAt(fraction)
                if (next != null && next != bubble) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
                bubble = next
                onScrub(scrubMedia(fraction))
            },
            onDrag = { fraction ->
                dragFraction = fraction
                val next = labelAt(fraction)
                if (next != null && next != bubble) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    bubble = next
                }
                onScrub(scrubMedia(fraction))
            },
            onDragEnd = { dragging = false },
        )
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
    onOpenItem: (Int, Long) -> Unit,
    onToggleItem: (Long) -> Unit,
    onLongPressItem: (Long) -> Unit,
    square: Boolean,
    clicksEnabled: Boolean = true,
    showUntagged: Boolean = false,
    showCountBadges: Boolean = false,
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
    val graph = LocalSeiriGraph.current
    MediaGridCell(
        item = item,
        square = square,
        selectionActive = selection.active,
        clicksEnabled = clicksEnabled,
        onClick = {
            if (selection.active) {
                onToggleItem(item.id)
            } else {
                graph.repository.seedItem(item)
                onOpenItem(index, item.id)
            }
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
        showUntaggedStatus = showUntagged,
        showCountBadge = showCountBadges,
    )
}

@Composable
fun AlbumContent(
    state: AlbumUiState,
    onBack: () -> Unit,
    onOpenItem: (Int, Long) -> Unit,
    onSearch: () -> Unit = {},
    modifier: Modifier = Modifier,
    columns: Int? = null,
    showTagCountBadges: Boolean = false,
    showUntaggedCounts: Boolean = false,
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
            CompactAlbumHeader(
                title = state.title.text(),
                summary = summary,
            )
            val dayColumns = rememberSquareColumns(GridZoomLevel.Day)
            LazyVerticalGrid(
                columns = GridCells.Fixed((columns ?: dayColumns).coerceAtLeast(1)),
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(0.dp),
                horizontalArrangement = Arrangement.spacedBy(GridZoomMotion.GUTTER_DP.dp),
                verticalArrangement = Arrangement.spacedBy(GridZoomMotion.GUTTER_DP.dp),
            ) {
                itemsIndexed(
                    items = state.items,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "cell" },
                ) { index, item ->
                    MediaGridCell(
                        item = item,
                        onClick = { onOpenItem(index, item.id) },
                        showUntaggedStatus = showUntaggedCounts,
                        showCountBadge = showTagCountBadges,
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
        expandedHeight = 64.dp,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        title = {
            if (title.isNotEmpty()) {
                val isBrand = title == stringResource(UiR.string.app_display_name)
                Text(
                    text = title,
                    fontFamily = if (isBrand || onBack != null) Lora else null,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isBrand) 24.sp else 20.sp,
                    lineHeight = 28.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
private fun CompactAlbumHeader(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(
            text = title,
            fontFamily = Lora,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
