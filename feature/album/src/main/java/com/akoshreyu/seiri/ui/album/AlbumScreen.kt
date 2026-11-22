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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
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
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Surface
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.akoshreyu.seiri.ui.ClipboardCopy
import com.akoshreyu.seiri.ui.GalleryLayoutMode
import com.akoshreyu.seiri.ui.GridMorphOverlay
import com.akoshreyu.seiri.ui.MorphThumbnailCell
import com.akoshreyu.seiri.ui.LocalGalleryViewerBridge
import com.akoshreyu.seiri.ui.Lora
import com.akoshreyu.seiri.ui.gridLevelNeighbour
import com.akoshreyu.seiri.ui.gridRubberBand
import com.akoshreyu.seiri.ui.layoutMasonrySections
import com.akoshreyu.seiri.ui.pointerSpan
import com.akoshreyu.seiri.ui.scrollOffsetForViewportTop
import com.akoshreyu.seiri.ui.toLayoutMode
import com.akoshreyu.seiri.ui.toZoomLevel
import kotlinx.coroutines.delay
import androidx.compose.material3.HorizontalDivider
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.tags.search.SearchSort
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.akoshreyu.seiri.data.FolderRules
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
import com.akoshreyu.seiri.ui.AlbumGridGeometries
import com.akoshreyu.seiri.ui.SectionGeometry
import com.akoshreyu.seiri.ui.SectionGrain
import com.akoshreyu.seiri.ui.SectionSpan
import com.akoshreyu.seiri.ui.sectionSpansFromTimes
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
import com.akoshreyu.seiri.ui.gridLevelPinch
import com.akoshreyu.seiri.ui.photoDragSelect
import com.akoshreyu.seiri.ui.rememberGridZoomLevel
import com.akoshreyu.seiri.ui.rememberSquareColumns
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
import com.akoshreyu.seiri.ui.rememberPagingStaggeredGridRevealState
import com.akoshreyu.seiri.ui.rememberPagingListRevealState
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
    val path = AlbumSources.folderPath(key) ?: FolderRules.normalizeFolderPath(key).takeIf { it.startsWith("/") }
    val album = browse.albums.find { it.path == path || it.path == key }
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
    val zoomedInLayout by preferences.zoomedInLayout.collectAsStateWithLifecycle(UserPreferences.ZOOMED_IN_RIVER)
    LaunchedEffect(selection.active) { onSelectionActiveChange(selection.active) }
    DisposableEffect(Unit) {
        onDispose { onSelectionActiveChange(false) }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmTrashOpen by remember { mutableStateOf(false) }
    val confirmTrash by graph.preferences.confirmTrash.collectAsStateWithLifecycle(false)
    val savedGridCellDp by graph.preferences.gridCellDp.collectAsStateWithLifecycle(null)
    val zoomLevel = rememberGridZoomLevel(graph.preferences, savedGridCellDp)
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
        zoomedInLayout = zoomedInLayout,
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
    zoomedInLayout: String = UserPreferences.ZOOMED_IN_RIVER,
    currentSort: SearchSort = SearchSort.Newest,
    currentGrouping: AlbumGrouping = AlbumGrouping.Day,
    onSort: (SearchSort) -> Unit = {},
    onGrouping: (AlbumGrouping) -> Unit = {},
) {
    ClearSelectionOnBack(selection.active, onClearSelection)
    val cover = header.cover
    val hasContent = header.fileCount > 0 || pages.itemCount > 0 || cover != null
    val waiting = header.loading && !hasContent
    val empty = !waiting && !hasContent && pages.loadState.refresh !is LoadState.Loading
    if (!selection.active && !hasContent && (waiting || empty || pages.loadState.refresh is LoadState.Loading)) {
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
    var scrollOffset by remember { mutableFloatStateOf(0f) }
    var headerHeightPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val collapseDistancePx = if (headerHeightPx > 0f) headerHeightPx else with(density) { 72.dp.toPx() }
    val collapseFraction = (scrollOffset / collapseDistancePx).coerceIn(0f, 1f)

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
                val titleAlpha = if (showBack) ((collapseFraction - 0.35f) / 0.65f).coerceIn(0f, 1f) else 1f
                val titleTranslationY = if (showBack) (1f - collapseFraction) * with(density) { 16.dp.toPx() } else 0f
                LibraryTopBar(
                    title = if (!showBack) stringResource(UiR.string.app_display_name) else header.title.text(),
                    onBack = if (showBack) onBack else null,
                    titleAlpha = titleAlpha,
                    titleTranslationY = titleTranslationY,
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
                val headerAlpha = (1f - collapseFraction * 1.5f).coerceIn(0f, 1f)
                val headerOffset = -scrollOffset.coerceAtMost(collapseDistancePx)
                val currentHeaderHeight = with(density) { (collapseDistancePx - scrollOffset.coerceAtMost(collapseDistancePx)).toDp() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(currentHeaderHeight)
                        .graphicsLayer {
                            translationY = headerOffset
                            alpha = headerAlpha
                            clip = true
                        },
                ) {
                    CompactAlbumHeader(
                        title = header.title.text(),
                        summary = summary,
                        modifier = Modifier.onSizeChanged { size ->
                            if (size.height > 0 && headerHeightPx == 0f) {
                                headerHeightPx = size.height.toFloat()
                            }
                        },
                    )
                }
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
                zoomedInLayout = zoomedInLayout,
                grouping = currentGrouping,
                onScrollOffsetChange = { scrollOffset = it },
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

private data class ActiveGridSnapshot(
    val anchorMediaIndex: Int,
    val anchorViewportY: Float,
    val visibleMediaIndices: List<Int>,
    val scrollY: Float,
)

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
    zoomedInLayout: String = UserPreferences.ZOOMED_IN_RIVER,
    grouping: AlbumGrouping = AlbumGrouping.Day,
    onScrollOffsetChange: (Float) -> Unit = {},
) {
    val view = LocalView.current
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val widthPx = with(density) { config.screenWidthDp.dp.roundToPx() }
    val heightPx = with(density) { config.screenHeightDp.dp.roundToPx() }
    val mapped = gridLevelForAlbumColumns(fixedColumns, config.smallestScreenWidthDp)
    val shown = mapped ?: level
    val squareColumns = rememberSquareColumns(shown)
    val columns = fixedColumns ?: squareColumns
    var pinchScale by remember { mutableFloatStateOf(1f) }
    var pinchCentroid by remember { mutableStateOf(Offset.Zero) }
    var isPinching by remember { mutableStateOf(false) }
    var indicatorVisible by remember { mutableStateOf(false) }
    val animatedPinchScale by animateFloatAsState(
        targetValue = if (isPinching) pinchScale else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
        label = "pinchScale",
    )
    var activeGridMode by rememberSaveable { mutableStateOf(shown.toLayoutMode(zoomedInLayout)) }
    var morphAnchorViewportY by remember { mutableFloatStateOf(0f) }
    var morphVisibleIndices by remember { mutableStateOf<List<Int>>(emptyList()) }
    var isMorphing by remember { mutableStateOf(false) }
    var isSettling by remember { mutableStateOf(false) }
    var morphGestureProgress by remember { mutableFloatStateOf(0f) }
    var morphSourceMode by remember { mutableStateOf(GalleryLayoutMode.COMFORTABLE_GRID) }
    var morphDestMode by remember { mutableStateOf<GalleryLayoutMode?>(null) }
    var morphAnchorIndex by remember { mutableIntStateOf(0) }
    var morphSourceScrollY by remember { mutableFloatStateOf(0f) }
    val morphProgress = remember { Animatable(0f) }
    var morphPanOffset by remember { mutableStateOf(Offset.Zero) }
    var morphRubberScale by remember { mutableFloatStateOf(1f) }
    var morphSourceGeometry by remember { mutableStateOf(SectionGeometry.Empty) }
    var morphDestGeometry by remember { mutableStateOf<SectionGeometry?>(null) }
    var skipNextModeScroll by remember { mutableStateOf(false) }
    var viewportWidth by remember { mutableFloatStateOf(widthPx.toFloat()) }
    var viewportHeight by remember { mutableFloatStateOf(heightPx.toFloat()) }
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
    val hasScrubTimes = scrubTimes.size == pageCount && pageCount > 0
    val daySpans = remember(if (hasScrubTimes) Unit else snapshot, scrubTimes, zone, pageCount) {
        if (hasScrubTimes) {
            sectionSpansFromTimes(scrubTimes, SectionGrain.Day, zone)
        } else {
            sectionSpans(buckets(SectionGrain.Day))
        }
    }
    val monthSpans = remember(if (hasScrubTimes) Unit else snapshot, scrubTimes, zone, pageCount) {
        if (hasScrubTimes) {
            sectionSpansFromTimes(scrubTimes, SectionGrain.Month, zone)
        } else {
            sectionSpans(buckets(SectionGrain.Month))
        }
    }
    fun spansFor(mode: GalleryLayoutMode): List<SectionSpan> = when (grouping) {
        AlbumGrouping.None -> if (pageCount > 0) listOf(SectionSpan(bucket = null, start = 0, endExclusive = pageCount)) else emptyList()
        AlbumGrouping.Month -> monthSpans
        AlbumGrouping.Day -> if (mode == GalleryLayoutMode.COMPACT_GRID) monthSpans else daySpans
    }
    val spans = spansFor(activeGridMode)
    val headerGrain = if (grouping == AlbumGrouping.Month || shown == GridZoomLevel.Month) SectionGrain.Month else SectionGrain.Day
    val currentMode = activeGridMode
    val isRiver = currentMode == GalleryLayoutMode.RIVER_GRID
    val aspects = remember(snapshot, pageCount) {
        if (pageCount <= 0) return@remember emptyList()
        object : AbstractList<Float>() {
            override val size: Int get() = pageCount
            override fun get(index: Int): Float {
                val item = snapshot.getOrNull(index)
                return if (item == null) 1f else item.comfortableAspect()
            }
        }
    }
    val comfortableGap = with(density) { GridZoomMotion.COMFORTABLE_GUTTER_DP.dp.roundToPx() }
    val zoomedInMode = remember(zoomedInLayout) {
        GridZoomLevel.Comfortable.toLayoutMode(zoomedInLayout)
    }
    val geometries = remember(
        pageCount,
        scrubTimes,
        daySpans,
        monthSpans,
        viewportWidth,
        gapPx,
        headerPx,
        fixedColumns,
        aspects,
        density,
        zoomedInMode,
    ) {
        if (pageCount <= 0 || viewportWidth <= 0f) {
            AlbumGridGeometries.Empty
        } else {
            val compactSpans = spansFor(GalleryLayoutMode.COMPACT_GRID)
            val comfortableSpans = spansFor(GalleryLayoutMode.COMFORTABLE_GRID)
            val zoomedInSpans = spansFor(zoomedInMode)

            val colsCompact = fixedColumns ?: 5
            val compactGeom = layoutSquareSections(
                spans = compactSpans,
                columns = colsCompact.coerceAtLeast(1),
                cellPx = squareCellSize(viewportWidth, colsCompact, gapPx),
                gapPx = gapPx,
                headerPx = headerPx,
            )

            val colsComfortable = fixedColumns ?: 3
            val comfortableGeom = layoutSquareSections(
                spans = comfortableSpans,
                columns = colsComfortable.coerceAtLeast(1),
                cellPx = squareCellSize(viewportWidth, colsComfortable, gapPx),
                gapPx = gapPx,
                headerPx = headerPx,
            )

            val zoomedInGeom = when (zoomedInMode) {
                GalleryLayoutMode.MASONRY_GRID -> {
                    val colsMasonry = fixedColumns ?: 2
                    val masonryGap = with(density) { 6.dp.toPx() }
                    layoutMasonrySections(
                        spans = zoomedInSpans,
                        aspects = aspects,
                        columns = colsMasonry.coerceAtLeast(1),
                        viewportWidthPx = viewportWidth,
                        gapPx = masonryGap,
                        headerPx = headerPx,
                    )
                }
                else -> {
                    layoutComfortableSections(
                        spans = zoomedInSpans,
                        aspects = aspects,
                        widthPx = viewportWidth.toInt().coerceAtLeast(1),
                        gapPx = comfortableGap,
                        headerPx = headerPx,
                        targetRowPx = with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.TARGET_ROW_HEIGHT_DP.dp.roundToPx() },
                        minRowPx = with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.MIN_ROW_HEIGHT_DP.dp.roundToPx() },
                        maxRowPx = with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.MAX_ROW_HEIGHT_DP.dp.roundToPx() },
                        minHorizontalGapPx = with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.MIN_HORIZONTAL_GAP_DP.dp.roundToPx() },
                    )
                }
            }

            AlbumGridGeometries(
                compact = compactGeom,
                comfortable = comfortableGeom,
                zoomedIn = zoomedInGeom,
                zoomedInMode = zoomedInMode,
            )
        }
    }

    val currentGeometries by rememberUpdatedState(geometries)

    fun geometryFor(mode: GalleryLayoutMode): SectionGeometry = currentGeometries.geometryFor(mode)

    val geometry = remember(currentMode, geometries) {
        geometries.geometryFor(currentMode)
    }
    val currentShown by rememberUpdatedState(shown)
    val currentOnLevel by rememberUpdatedState(onLevel)
    val currentOnOpenItem by rememberUpdatedState(onOpenItem)
    val currentGeometry by rememberUpdatedState(geometry)
    val currentActiveGridMode by rememberUpdatedState(activeGridMode)
    val currentZoomedInLayout by rememberUpdatedState(zoomedInLayout)
    val currentItemCount by rememberUpdatedState(pages.itemCount)
    val currentItemSnapshot by rememberUpdatedState(pages.itemSnapshotList)
    val currentSpansFor by rememberUpdatedState(::spansFor)
    val gridState5 = rememberPagingRevealState(
        revealItemId = if (currentMode == GalleryLayoutMode.COMPACT_GRID) revealItemId else null,
        pages = pages,
    ) { media -> geometry.mediaSlot.getOrElse(media) { media } }
    val gridState3 = rememberPagingRevealState(
        revealItemId = if (currentMode == GalleryLayoutMode.COMFORTABLE_GRID) revealItemId else null,
        pages = pages,
    ) { media -> geometry.mediaSlot.getOrElse(media) { media } }
    val staggeredGridState = rememberPagingStaggeredGridRevealState(
        revealItemId = if (currentMode == GalleryLayoutMode.MASONRY_GRID) revealItemId else null,
        pages = pages,
    ) { media -> geometry.mediaSlot.getOrElse(media) { media } }
    val listState = rememberPagingListRevealState(
        revealItemId = if (currentMode == GalleryLayoutMode.RIVER_GRID) revealItemId else null,
        pages = pages,
    ) { media -> geometry.mediaSlot.getOrElse(media) { media } }
    val scope = rememberCoroutineScope()

    fun snapshotActiveGrid(
        mode: GalleryLayoutMode,
        touchPosition: Offset? = null,
        geoms: AlbumGridGeometries = currentGeometries,
    ): ActiveGridSnapshot {
        val geom = geoms.geometryFor(mode)
        val fallbackTouch = touchPosition ?: Offset(viewportWidth / 2f, viewportHeight / 2f)

        when (mode) {
            GalleryLayoutMode.COMPACT_GRID -> {
                val visible = gridState5.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) return ActiveGridSnapshot(0, 0f, emptyList(), 0f)
                val first = visible.minBy { it.index }
                val top = geom.slotTops.getOrNull(first.index) ?: 0f
                val scrollY = top - first.offset.y

                val hitInfo = visible.firstOrNull { info ->
                    fallbackTouch.x >= info.offset.x && fallbackTouch.x < info.offset.x + info.size.width &&
                        fallbackTouch.y >= info.offset.y && fallbackTouch.y < info.offset.y + info.size.height
                } ?: visible.minBy { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = fallbackTouch.x - cx
                    val dy = fallbackTouch.y - cy
                    dx * dx + dy * dy
                }

                val anchorSlot = geom.slots.getOrNull(hitInfo.index)
                val anchorMedia = when (anchorSlot) {
                    is GridSlot.Cell -> anchorSlot.mediaIndex
                    is GridSlot.Header -> spansFor(mode).getOrNull(anchorSlot.section)?.start ?: 0
                    is GridSlot.Row -> anchorSlot.media.first
                    null -> 0
                }
                val anchorY = hitInfo.offset.y.toFloat()

                val visibleMedia = visible.mapNotNull { info ->
                    when (val slot = geom.slots.getOrNull(info.index)) {
                        is GridSlot.Cell -> slot.mediaIndex
                        else -> null
                    }
                }

                return ActiveGridSnapshot(anchorMedia, anchorY, visibleMedia, scrollY)
            }
            GalleryLayoutMode.COMFORTABLE_GRID -> {
                val visible = gridState3.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) return ActiveGridSnapshot(0, 0f, emptyList(), 0f)
                val first = visible.minBy { it.index }
                val top = geom.slotTops.getOrNull(first.index) ?: 0f
                val scrollY = top - first.offset.y

                val hitInfo = visible.firstOrNull { info ->
                    fallbackTouch.x >= info.offset.x && fallbackTouch.x < info.offset.x + info.size.width &&
                        fallbackTouch.y >= info.offset.y && fallbackTouch.y < info.offset.y + info.size.height
                } ?: visible.minBy { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = fallbackTouch.x - cx
                    val dy = fallbackTouch.y - cy
                    dx * dx + dy * dy
                }

                val anchorSlot = geom.slots.getOrNull(hitInfo.index)
                val anchorMedia = when (anchorSlot) {
                    is GridSlot.Cell -> anchorSlot.mediaIndex
                    is GridSlot.Header -> spansFor(mode).getOrNull(anchorSlot.section)?.start ?: 0
                    is GridSlot.Row -> anchorSlot.media.first
                    null -> 0
                }
                val anchorY = hitInfo.offset.y.toFloat()

                val visibleMedia = visible.mapNotNull { info ->
                    when (val slot = geom.slots.getOrNull(info.index)) {
                        is GridSlot.Cell -> slot.mediaIndex
                        else -> null
                    }
                }

                return ActiveGridSnapshot(anchorMedia, anchorY, visibleMedia, scrollY)
            }
            GalleryLayoutMode.MASONRY_GRID -> {
                val visible = staggeredGridState.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) return ActiveGridSnapshot(0, 0f, emptyList(), 0f)
                val first = visible.minBy { it.index }
                val top = geom.slotTops.getOrNull(first.index) ?: 0f
                val scrollY = top - first.offset.y

                val hitInfo = visible.firstOrNull { info ->
                    fallbackTouch.x >= info.offset.x && fallbackTouch.x < info.offset.x + info.size.width &&
                        fallbackTouch.y >= info.offset.y && fallbackTouch.y < info.offset.y + info.size.height
                } ?: visible.minBy { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = fallbackTouch.x - cx
                    val dy = fallbackTouch.y - cy
                    dx * dx + dy * dy
                }

                val anchorSlot = geom.slots.getOrNull(hitInfo.index)
                val anchorMedia = when (anchorSlot) {
                    is GridSlot.Cell -> anchorSlot.mediaIndex
                    is GridSlot.Header -> spansFor(mode).getOrNull(anchorSlot.section)?.start ?: 0
                    is GridSlot.Row -> anchorSlot.media.first
                    null -> 0
                }
                val anchorY = hitInfo.offset.y.toFloat()

                val visibleMedia = visible.mapNotNull { info ->
                    when (val slot = geom.slots.getOrNull(info.index)) {
                        is GridSlot.Cell -> slot.mediaIndex
                        else -> null
                    }
                }

                return ActiveGridSnapshot(anchorMedia, anchorY, visibleMedia, scrollY)
            }
            GalleryLayoutMode.RIVER_GRID -> {
                val visible = listState.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) return ActiveGridSnapshot(0, 0f, emptyList(), 0f)
                val first = visible.minBy { it.index }
                val top = geom.slotTops.getOrNull(first.index) ?: 0f
                val scrollY = top - first.offset

                val hitInfo = visible.firstOrNull { info: LazyListItemInfo ->
                    fallbackTouch.y >= info.offset.toFloat() && fallbackTouch.y < (info.offset + info.size).toFloat()
                } ?: visible.minBy { info: LazyListItemInfo ->
                    val cy = info.offset + info.size / 2f
                    kotlin.math.abs(fallbackTouch.y - cy)
                }

                val anchorSlot = geom.slots.getOrNull(hitInfo.index)
                val anchorMedia = when (anchorSlot) {
                    is GridSlot.Row -> {
                        var bestMedia = anchorSlot.media.first
                        var bestDist = Float.MAX_VALUE
                        for (m in anchorSlot.media) {
                            val rect = geom.cellRects.getOrNull(m) ?: continue
                            if (fallbackTouch.x >= rect.left && fallbackTouch.x < rect.right) {
                                bestMedia = m
                                break
                            }
                            val cx = rect.left + rect.width / 2f
                            val dist = kotlin.math.abs(fallbackTouch.x - cx)
                            if (dist < bestDist) {
                                bestDist = dist
                                bestMedia = m
                            }
                        }
                        bestMedia
                    }
                    is GridSlot.Header -> spansFor(mode).getOrNull(anchorSlot.section)?.start ?: 0
                    is GridSlot.Cell -> anchorSlot.mediaIndex
                    null -> 0
                }
                val anchorY = hitInfo.offset.toFloat()

                val visibleMedia = visible.flatMap { info ->
                    when (val slot = geom.slots.getOrNull(info.index)) {
                        is GridSlot.Row -> slot.media.toList()
                        is GridSlot.Cell -> listOf(slot.mediaIndex)
                        else -> emptyList()
                    }
                }

                return ActiveGridSnapshot(anchorMedia, anchorY, visibleMedia, scrollY)
            }
        }
    }

    val currentSnapshotActiveGrid by rememberUpdatedState(::snapshotActiveGrid)

    fun contentScrollY(): Float {
        val mode = activeGridMode
        val first = when (mode) {
            GalleryLayoutMode.COMPACT_GRID -> gridState5.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.let { it.index to it.offset.y.toFloat() }
            GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.let { it.index to it.offset.y.toFloat() }
            GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.let { it.index to it.offset.y.toFloat() }
            GalleryLayoutMode.RIVER_GRID -> listState.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.let { info: LazyListItemInfo -> info.index to info.offset.toFloat() }
        } ?: return 0f
        val top = currentGeometries.geometryFor(mode).slotTops.getOrNull(first.first) ?: return 0f
        return top - first.second
    }

    LaunchedEffect(shown, zoomedInLayout) {
        val targetMode = shown.toLayoutMode(zoomedInLayout)
        if (targetMode != activeGridMode) {
            if (skipNextModeScroll) {
                skipNextModeScroll = false
                activeGridMode = targetMode
                return@LaunchedEffect
            }
            val snapshot = snapshotActiveGrid(activeGridMode, geoms = currentGeometries)
            val anchorMedia = snapshot.anchorMediaIndex
            val targetGeometry = currentGeometries.geometryFor(targetMode)
            val anchorSlot = targetGeometry.mediaSlot.getOrElse(anchorMedia) { anchorMedia }
            val targetScrollOffset = scrollOffsetForViewportTop(snapshot.anchorViewportY)

            if (!isMorphing && viewportWidth > 0f && viewportHeight > 0f && snapshot.visibleMediaIndices.isNotEmpty()) {
                val sourceGeom = currentGeometries.geometryFor(activeGridMode)
                morphSourceMode = activeGridMode
                morphDestMode = targetMode
                morphSourceGeometry = sourceGeom
                morphDestGeometry = targetGeometry
                morphAnchorIndex = anchorMedia
                morphAnchorViewportY = snapshot.anchorViewportY
                morphVisibleIndices = snapshot.visibleMediaIndices
                morphSourceScrollY = snapshot.scrollY
                morphPanOffset = Offset.Zero
                morphRubberScale = 1f
                isMorphing = true
                isSettling = true
                indicatorVisible = true
                scope.launch {
                    morphProgress.snapTo(0f)
                    morphProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                    activeGridMode = targetMode
                    when (targetMode) {
                        GalleryLayoutMode.COMPACT_GRID -> gridState5.scrollToItem(anchorSlot, targetScrollOffset)
                        GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.scrollToItem(anchorSlot, targetScrollOffset)
                        GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.scrollToItem(anchorSlot, targetScrollOffset)
                        GalleryLayoutMode.RIVER_GRID -> listState.scrollToItem(anchorSlot, targetScrollOffset)
                    }
                    delay(24L)
                    isMorphing = false
                    isSettling = false
                    morphProgress.snapTo(0f)
                    delay(500L)
                    indicatorVisible = false
                }
            } else {
                activeGridMode = targetMode
                when (targetMode) {
                    GalleryLayoutMode.COMPACT_GRID -> gridState5.scrollToItem(anchorSlot, targetScrollOffset)
                    GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.scrollToItem(anchorSlot, targetScrollOffset)
                    GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.scrollToItem(anchorSlot, targetScrollOffset)
                    GalleryLayoutMode.RIVER_GRID -> listState.scrollToItem(anchorSlot, targetScrollOffset)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { contentScrollY() }
            .distinctUntilChanged()
            .collect { onScrollOffsetChange(it) }
    }

    fun anchorIndex(): Int? = cellAt(
        currentGeometry.cellRects,
        pinchCentroid.x,
        pinchCentroid.y + contentScrollY(),
    )

    fun viewportTopOf(index: Int): Float {
        val rect = currentGeometry.cellRects.getOrNull(index) ?: return 0f
        return rect.top - contentScrollY()
    }

    fun mediaId(index: Int): Long? = pages.peek(index)?.id ?: snapshot.getOrNull(index)?.id

    fun itemAt(position: Offset): Long? {
        val mode = activeGridMode
        val hitIndex = when (mode) {
            GalleryLayoutMode.COMPACT_GRID -> {
                val hit = gridState5.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                    position.x >= info.offset.x &&
                        position.x < info.offset.x + info.size.width &&
                        position.y >= info.offset.y &&
                        position.y < info.offset.y + info.size.height
                } ?: gridState5.layoutInfo.visibleItemsInfo.minByOrNull { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy
                }?.takeIf { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val maxDistSq = (info.size.width * 1.5f) * (info.size.width * 1.5f)
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy <= maxDistSq
                }
                hit?.index
            }
            GalleryLayoutMode.COMFORTABLE_GRID -> {
                val hit = gridState3.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                    position.x >= info.offset.x &&
                        position.x < info.offset.x + info.size.width &&
                        position.y >= info.offset.y &&
                        position.y < info.offset.y + info.size.height
                } ?: gridState3.layoutInfo.visibleItemsInfo.minByOrNull { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy
                }?.takeIf { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val maxDistSq = (info.size.width * 1.5f) * (info.size.width * 1.5f)
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy <= maxDistSq
                }
                hit?.index
            }
            GalleryLayoutMode.MASONRY_GRID -> {
                val hit = staggeredGridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                    position.x >= info.offset.x &&
                        position.x < info.offset.x + info.size.width &&
                        position.y >= info.offset.y &&
                        position.y < info.offset.y + info.size.height
                } ?: staggeredGridState.layoutInfo.visibleItemsInfo.minByOrNull { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy
                }?.takeIf { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val maxDistSq = (info.size.width * 1.5f) * (info.size.width * 1.5f)
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy <= maxDistSq
                }
                hit?.index
            }
            GalleryLayoutMode.RIVER_GRID -> {
                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info: LazyListItemInfo ->
                    position.y >= info.offset.toFloat() && position.y < (info.offset + info.size).toFloat()
                }
                hit?.index
            }
        }
        val fromSlot = hitIndex?.let { cellMediaAt(currentGeometry.slots, it) }?.let { mediaId(it) }
        if (fromSlot != null) return fromSlot
        val media = cellAt(currentGeometry.cellRects, position.x, position.y + contentScrollY()) ?: return null
        return mediaId(media)
    }

    val dragModifier = Modifier.photoDragSelect(
        itemAt = ::itemAt,
        viewportHeightPx = { viewportHeight },
        scrollBy = { delta ->
            when (activeGridMode) {
                GalleryLayoutMode.COMPACT_GRID -> gridState5.scrollBy(delta)
                GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.scrollBy(delta)
                GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.scrollBy(delta)
                GalleryLayoutMode.RIVER_GRID -> listState.scrollBy(delta)
            }
        },
        onLongPress = onLongPressItem,
        onMove = { id -> onDrag(pages.itemSnapshotList.mapNotNull { it?.id }, id) },
        onEnd = onDragEnd,
        selectionActive = selection.active,
    )

    val gridModifier = modifier
        .onSizeChanged {
            viewportWidth = it.width.toFloat()
            viewportHeight = it.height.toFloat()
        }
        .pointerInput(fixedColumns == null) {
            if (fixedColumns != null) return@pointerInput
            awaitEachGesture {
                var startSpan = 0f
                var lastSpan = 0f
                var currentZoom = 1f
                var activePinch = false
                var gestureCentroid = Offset.Zero
                var startCentroid = Offset.Zero
                val slop = viewConfiguration.touchSlop
                var currentSourceMode = activeGridMode
                var currentTargetMode: GalleryLayoutMode? = null
                var activeSourceGeom: SectionGeometry? = null
                var activeDestGeom: SectionGeometry? = null

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.size < 2) {
                        if (activePinch) break
                        if (pressed.isEmpty()) break
                        startSpan = 0f
                        continue
                    }
                    val points = pressed.map { it.position.x to it.position.y }
                    val span = pointerSpan(points)
                    gestureCentroid = Offset(
                        pressed.sumOf { it.position.x.toDouble() }.toFloat() / pressed.size,
                        pressed.sumOf { it.position.y.toDouble() }.toFloat() / pressed.size,
                    )
                    if (!activePinch) {
                        if (startSpan == 0f) startSpan = span
                        if (kotlin.math.abs(span - startSpan) >= slop) {
                            val activeGeoms = currentGeometries
                            currentSourceMode = currentActiveGridMode
                            val sourceGeom = activeGeoms.geometryFor(currentSourceMode)
                            if (sourceGeom.cellRects.isEmpty()) {
                                return@awaitEachGesture
                            }
                            activePinch = true
                            isPinching = true
                            isMorphing = true
                            indicatorVisible = true
                            lastSpan = span
                            currentZoom = if (startSpan > 0f) span / startSpan else 1f
                            startCentroid = gestureCentroid
                            morphPanOffset = Offset.Zero

                            morphSourceMode = currentSourceMode

                            val towardLarger = span >= startSpan
                            val targetLevel = gridLevelNeighbour(currentSourceMode.toZoomLevel(), towardLarger)
                            val targetLayout = targetLevel?.toLayoutMode(currentZoomedInLayout)
                            currentTargetMode = targetLayout
                            morphDestMode = targetLayout

                            val snapshot = currentSnapshotActiveGrid(currentSourceMode, gestureCentroid, activeGeoms)
                            morphAnchorIndex = snapshot.anchorMediaIndex
                            morphAnchorViewportY = snapshot.anchorViewportY
                            morphVisibleIndices = snapshot.visibleMediaIndices
                            morphSourceScrollY = snapshot.scrollY

                            activeSourceGeom = sourceGeom
                            morphSourceGeometry = activeSourceGeom

                            if (targetLayout != null) {
                                activeDestGeom = activeGeoms.geometryFor(targetLayout)
                                morphDestGeometry = activeDestGeom
                                val p = if (towardLarger) {
                                    ((currentZoom - 1f) / 0.5f).coerceIn(0f, 1f)
                                } else {
                                    ((1f - currentZoom) / 0.4f).coerceIn(0f, 1f)
                                }
                                morphGestureProgress = p
                                morphRubberScale = 1f
                            } else {
                                activeDestGeom = null
                                morphDestGeometry = null
                                morphGestureProgress = 0f
                                morphRubberScale = gridRubberBand(currentZoom)
                            }
                        }
                    } else if (lastSpan > 0f && span > 0f) {
                        currentZoom *= span / lastSpan
                        lastSpan = span
                        morphPanOffset = gestureCentroid - startCentroid

                        val towardLarger = currentZoom >= 1f
                        val targetLevel = gridLevelNeighbour(currentSourceMode.toZoomLevel(), towardLarger)
                        val targetLayout = targetLevel?.toLayoutMode(currentZoomedInLayout)

                        if (targetLayout != currentTargetMode) {
                            currentTargetMode = targetLayout
                            morphDestMode = targetLayout
                            if (targetLayout != null) {
                                activeDestGeom = currentGeometries.geometryFor(targetLayout)
                                morphDestGeometry = activeDestGeom
                            } else {
                                activeDestGeom = null
                                morphDestGeometry = null
                            }
                        }

                        if (targetLayout != null) {
                            val p = if (towardLarger) {
                                ((currentZoom - 1f) / 0.5f).coerceIn(0f, 1f)
                            } else {
                                ((1f - currentZoom) / 0.4f).coerceIn(0f, 1f)
                            }
                            morphGestureProgress = p
                            morphRubberScale = 1f
                        } else {
                            morphGestureProgress = 0f
                            morphRubberScale = gridRubberBand(currentZoom)
                        }
                    }
                    if (activePinch) {
                        event.changes.forEach { it.consume() }
                    }
                }
                if (activePinch) {
                    isPinching = false
                    val finalScale = currentZoom
                    val targetMode = currentTargetMode
                    val isRubberBanding = targetMode == null
                    val currentP = morphGestureProgress

                    if (isRubberBanding) {
                        if (finalScale > 1.25f && (currentSourceMode == GalleryLayoutMode.RIVER_GRID || currentSourceMode == GalleryLayoutMode.MASONRY_GRID)) {
                            val hitItem = when (currentSourceMode) {
                                GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                    gestureCentroid.x >= info.offset.x &&
                                        gestureCentroid.x < info.offset.x + info.size.width &&
                                        gestureCentroid.y >= info.offset.y &&
                                        gestureCentroid.y < info.offset.y + info.size.height
                                }?.index
                                GalleryLayoutMode.RIVER_GRID -> listState.layoutInfo.visibleItemsInfo.firstOrNull { info: LazyListItemInfo ->
                                    gestureCentroid.y >= info.offset.toFloat() && gestureCentroid.y < (info.offset + info.size).toFloat()
                                }?.index
                                GalleryLayoutMode.COMPACT_GRID,
                                GalleryLayoutMode.COMFORTABLE_GRID -> null
                            }
                            val slotIndex = hitItem
                            val mediaIndex = slotIndex?.let { cellMediaAt(currentGeometry.slots, it) }
                                ?: cellAt(currentGeometry.cellRects, gestureCentroid.x, gestureCentroid.y + contentScrollY())
                            val item = mediaIndex?.let { pages.peek(it) }
                            if (mediaIndex != null && item != null) {
                                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                currentOnOpenItem(mediaIndex, item.id)
                            }
                        }
                        scope.launch {
                            animate(
                                initialValue = morphRubberScale,
                                targetValue = 1f,
                                animationSpec = tween(150, easing = LinearOutSlowInEasing),
                            ) { value, _ ->
                                morphRubberScale = value
                            }
                            isMorphing = false
                            morphGestureProgress = 0f
                        }
                    } else if (currentP >= 0.25f || finalScale > 1.15f || finalScale < 0.85f) {
                        isSettling = true
                        scope.launch {
                            morphProgress.snapTo(morphGestureProgress)
                            morphProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)

                            val destGeom = activeDestGeom ?: currentGeometries.geometryFor(targetMode)
                            val anchorSlot = destGeom.mediaSlot.getOrElse(morphAnchorIndex) { morphAnchorIndex }
                            val targetScrollOffset = scrollOffsetForViewportTop(morphAnchorViewportY + morphPanOffset.y)

                            skipNextModeScroll = true
                            activeGridMode = targetMode
                            currentOnLevel(targetMode.toZoomLevel())

                            when (targetMode) {
                                GalleryLayoutMode.COMPACT_GRID -> gridState5.scrollToItem(anchorSlot, targetScrollOffset)
                                GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.scrollToItem(anchorSlot, targetScrollOffset)
                                GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.scrollToItem(anchorSlot, targetScrollOffset)
                                GalleryLayoutMode.RIVER_GRID -> listState.scrollToItem(anchorSlot, targetScrollOffset)
                            }

                            delay(24L)
                            isSettling = false
                            isMorphing = false
                            morphGestureProgress = 0f
                            morphProgress.snapTo(0f)
                        }
                    } else {
                        isSettling = true
                        scope.launch {
                            morphProgress.snapTo(morphGestureProgress)
                            morphProgress.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                            isSettling = false
                            isMorphing = false
                            morphGestureProgress = 0f
                        }
                    }
                    scope.launch {
                        delay(800L)
                        indicatorVisible = false
                    }
                }
            }
        }

    Box(gridModifier) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = if (isMorphing) 0f else 1f
                },
        ) {
            if (pages.itemCount == 0 && pages.loadState.refresh is LoadState.Loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val modeGeom = geometryFor(activeGridMode)
                val modeSpans = spansFor(activeGridMode)
                when (activeGridMode) {
                    GalleryLayoutMode.COMPACT_GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(5),
                            state = gridState5,
                            modifier = Modifier.fillMaxSize().then(dragModifier),
                            contentPadding = PaddingValues(bottom = bottomContentPadding),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(
                                count = modeGeom.slots.size,
                                key = { slotKey(modeGeom.slots[it]) },
                                span = { index ->
                                    if (modeGeom.slots[index] is GridSlot.Header) {
                                        GridItemSpan(maxLineSpan)
                                    } else {
                                        GridItemSpan(1)
                                    }
                                },
                                contentType = { slotContentType(modeGeom.slots[it]) },
                            ) { index ->
                                when (val slot = modeGeom.slots[index]) {
                                    is GridSlot.Header -> SectionHeaderSlot(
                                        span = modeSpans[slot.section],
                                        snapshot = snapshot,
                                        today = today,
                                        grain = headerGrain,
                                        selection = selection,
                                        onSelectSection = onSelectSection,
                                    )
                                    is GridSlot.Cell -> Box {
                                        PagingCell(
                                            item = pages[slot.mediaIndex],
                                            index = slot.mediaIndex,
                                            badges = badges,
                                            selection = selection,
                                            onOpenItem = onOpenItem,
                                            onToggleItem = onToggleItem,
                                            onLongPressItem = null,
                                            square = true,
                                            showUntagged = showUntagged,
                                            showCountBadges = showCountBadges,
                                        )
                                    }
                                    is GridSlot.Row -> Unit
                                }
                            }
                        }
                    }
                    GalleryLayoutMode.COMFORTABLE_GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            state = gridState3,
                            modifier = Modifier.fillMaxSize().then(dragModifier),
                            contentPadding = PaddingValues(bottom = bottomContentPadding),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(
                                count = modeGeom.slots.size,
                                key = { slotKey(modeGeom.slots[it]) },
                                span = { index ->
                                    if (modeGeom.slots[index] is GridSlot.Header) {
                                        GridItemSpan(maxLineSpan)
                                    } else {
                                        GridItemSpan(1)
                                    }
                                },
                                contentType = { slotContentType(modeGeom.slots[it]) },
                            ) { index ->
                                when (val slot = modeGeom.slots[index]) {
                                    is GridSlot.Header -> SectionHeaderSlot(
                                        span = modeSpans[slot.section],
                                        snapshot = snapshot,
                                        today = today,
                                        grain = headerGrain,
                                        selection = selection,
                                        onSelectSection = onSelectSection,
                                    )
                                    is GridSlot.Cell -> Box {
                                        PagingCell(
                                            item = pages[slot.mediaIndex],
                                            index = slot.mediaIndex,
                                            badges = badges,
                                            selection = selection,
                                            onOpenItem = onOpenItem,
                                            onToggleItem = onToggleItem,
                                            onLongPressItem = null,
                                            square = true,
                                            showUntagged = showUntagged,
                                            showCountBadges = showCountBadges,
                                        )
                                    }
                                    is GridSlot.Row -> Unit
                                }
                            }
                        }
                    }
                    GalleryLayoutMode.MASONRY_GRID -> {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(2),
                            state = staggeredGridState,
                            modifier = Modifier.fillMaxSize().then(dragModifier),
                            contentPadding = PaddingValues(bottom = bottomContentPadding),
                            verticalItemSpacing = 6.dp,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(
                                count = modeGeom.slots.size,
                                key = { slotKey(modeGeom.slots[it]) },
                                span = { index ->
                                    if (modeGeom.slots[index] is GridSlot.Header) {
                                        StaggeredGridItemSpan.FullLine
                                    } else {
                                        StaggeredGridItemSpan.SingleLane
                                    }
                                },
                                contentType = { slotContentType(modeGeom.slots[it]) },
                            ) { index ->
                                when (val slot = modeGeom.slots[index]) {
                                    is GridSlot.Header -> SectionHeaderSlot(
                                        span = modeSpans[slot.section],
                                        snapshot = snapshot,
                                        today = today,
                                        grain = headerGrain,
                                        selection = selection,
                                        onSelectSection = onSelectSection,
                                    )
                                    is GridSlot.Cell -> {
                                        val mediaItem = pages.peek(slot.mediaIndex)
                                        val aspect = if (mediaItem != null && mediaItem.width > 0 && mediaItem.height > 0) {
                                             (mediaItem.width.toFloat() / mediaItem.height.toFloat()).coerceIn(0.5f, 2.0f)
                                        } else {
                                            1f
                                        }
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(aspect)
                                                .clip(RoundedCornerShape(12.dp)),
                                        ) {
                                            PagingCell(
                                                item = pages[slot.mediaIndex],
                                                index = slot.mediaIndex,
                                                badges = badges,
                                                selection = selection,
                                                onOpenItem = onOpenItem,
                                                onToggleItem = onToggleItem,
                                                onLongPressItem = null,
                                                square = false,
                                                showUntagged = showUntagged,
                                                showCountBadges = showCountBadges,
                                            )
                                        }
                                    }
                                    is GridSlot.Row -> Unit
                                }
                            }
                        }
                    }
                    GalleryLayoutMode.RIVER_GRID -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().then(dragModifier),
                            contentPadding = PaddingValues(bottom = bottomContentPadding),
                            verticalArrangement = Arrangement.spacedBy(GridZoomMotion.COMFORTABLE_GUTTER_DP.dp),
                        ) {
                            items(
                                count = modeGeom.slots.size,
                                key = { slotKey(modeGeom.slots[it]) },
                                contentType = { slotContentType(modeGeom.slots[it]) },
                            ) { index ->
                                when (val slot = modeGeom.slots[index]) {
                                    is GridSlot.Header -> SectionHeaderSlot(
                                        span = modeSpans[slot.section],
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
                                            val rect = modeGeom.cellRects.getOrNull(media) ?: continue
                                            Box(
                                                Modifier
                                                    .offset { IntOffset(rect.left.roundToInt(), 0) }
                                                    .size(
                                                        with(density) { rect.width.toDp() },
                                                        with(density) { rect.height.toDp() },
                                                    ),
                                            ) {
                                                PagingCell(
                                                    item = pages[media],
                                                    index = media,
                                                    badges = badges,
                                                    selection = selection,
                                                    onOpenItem = onOpenItem,
                                                    onToggleItem = onToggleItem,
                                                    onLongPressItem = null,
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
                    }
                }
            }
        }

        if (isMorphing) {
            GridMorphOverlay(
                sourceGeometry = morphSourceGeometry,
                destGeometry = morphDestGeometry,
                anchorIndex = morphAnchorIndex,
                sourceScrollY = morphSourceScrollY,
                anchorViewportY = morphAnchorViewportY,
                visibleIndices = morphVisibleIndices,
                progress = { if (isSettling) morphProgress.value else morphGestureProgress },
                panOffset = { morphPanOffset },
                rubberScale = { morphRubberScale },
                viewportWidthPx = viewportWidth,
                viewportHeightPx = viewportHeight,
                count = currentItemCount,
                spans = currentSpansFor(morphSourceMode),
                sourceCornerDp = if (morphSourceMode == GalleryLayoutMode.MASONRY_GRID) 12f else 0f,
                destCornerDp = if (morphDestMode == GalleryLayoutMode.MASONRY_GRID) 12f else 0f,
                headerPx = headerPx,
                headerContent = { secIndex ->
                    val morphSpans = currentSpansFor(morphSourceMode)
                    if (secIndex in morphSpans.indices) {
                        SectionHeaderSlot(
                            span = morphSpans[secIndex],
                            snapshot = currentItemSnapshot,
                            today = today,
                            grain = headerGrain,
                            selection = selection,
                            onSelectSection = onSelectSection,
                        )
                    }
                },
                cell = { mediaIndex ->
                    val item = currentItemSnapshot.getOrNull(mediaIndex) ?: pages.peek(mediaIndex)
                    MorphThumbnailCell(
                        item = item,
                    )
                },
            )
        }

        AnimatedVisibility(
            visible = indicatorVisible,
            enter = fadeIn(spring(stiffness = 380f, dampingRatio = 0.8f)) + scaleIn(initialScale = 0.8f, animationSpec = spring(stiffness = 380f, dampingRatio = 0.8f)),
            exit = fadeOut(spring(stiffness = 380f, dampingRatio = 0.8f)) + scaleOut(targetScale = 0.8f, animationSpec = spring(stiffness = 380f, dampingRatio = 0.8f)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(percent = 50),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 4.dp,
                tonalElevation = 4.dp,
            ) {
                Text(
                    text = (if (isMorphing && morphDestMode != null && (if (isSettling) morphProgress.value else morphGestureProgress) >= 0.5f) morphDestMode!!.label else activeGridMode.label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        AlbumDateChrome(
            geometry = geometryFor(activeGridMode),
            scrollY = { contentScrollY() },
            selectionActive = selection.active,
            scrolling = when (activeGridMode) {
                GalleryLayoutMode.COMPACT_GRID -> gridState5.isScrollInProgress
                GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.isScrollInProgress
                GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.isScrollInProgress
                GalleryLayoutMode.RIVER_GRID -> listState.isScrollInProgress
            },
            viewportHeight = viewportHeight,
            today = today,
            grain = headerGrain,
            scrubTimes = scrubTimes,
            zone = zone,
            onScrub = { media ->
                val slot = geometryFor(activeGridMode).mediaSlot.getOrElse(media) { media }
                scope.launch {
                    when (activeGridMode) {
                        GalleryLayoutMode.COMPACT_GRID -> gridState5.scrollToItem(slot)
                        GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.scrollToItem(slot)
                        GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.scrollToItem(slot)
                        GalleryLayoutMode.RIVER_GRID -> listState.scrollToItem(slot)
                    }
                }
            },
        )
    }
}

private fun slotKey(slot: GridSlot): Any = when (slot) {
    is GridSlot.Header -> "h${slot.section}"
    is GridSlot.Cell -> "c${slot.mediaIndex}"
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
    onLongPressItem: ((Long) -> Unit)? = null,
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
    val bridge = LocalGalleryViewerBridge.current
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    DisposableEffect(item.id, bridge) {
        onDispose {
            bridge.removeThumbnailBounds(item.id)
        }
    }
    MediaGridCell(
        item = item,
        square = square,
        selectionActive = selection.active,
        clicksEnabled = clicksEnabled,
        onClick = {
            if (selection.active) {
                onToggleItem(item.id)
            } else {
                bridge.originBounds = coordinates?.takeIf { it.isAttached }?.boundsInRoot() ?: bridge.getThumbnailBounds(item.id)
                graph.repository.seedItem(item)
                onOpenItem(index, item.id)
            }
        },
        onLongClick = onLongPressItem?.let { fn -> { fn(item.id) } },
        selected = item.id in selection.ids,
        thumbnail = { thumb, itemModifier ->
            MediaThumbnail(
                thumb,
                itemModifier
                    .onGloballyPositioned { layoutCoordinates ->
                        coordinates = layoutCoordinates
                        if (layoutCoordinates.isAttached) {
                            bridge.setThumbnailBounds(thumb.id, layoutCoordinates.boundsInRoot())
                        }
                    }
                    .sharedTransitionKey(SeiriShare.media(thumb.id)),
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
                    val bridge = LocalGalleryViewerBridge.current
                    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                    DisposableEffect(item.id, bridge) {
                        onDispose {
                            bridge.removeThumbnailBounds(item.id)
                        }
                    }
                    MediaGridCell(
                        item = item,
                        onClick = {
                            bridge.originBounds = coordinates?.takeIf { it.isAttached }?.boundsInRoot() ?: bridge.getThumbnailBounds(item.id)
                            onOpenItem(index, item.id)
                        },
                        showUntaggedStatus = showUntaggedCounts,
                        showCountBadge = showTagCountBadges,
                        thumbnail = { thumb, itemModifier ->
                            thumbnail(
                                thumb,
                                itemModifier
                                    .onGloballyPositioned { layoutCoordinates ->
                                        coordinates = layoutCoordinates
                                        if (layoutCoordinates.isAttached) {
                                            bridge.setThumbnailBounds(thumb.id, layoutCoordinates.boundsInRoot())
                                        }
                                    }
                                    .sharedTransitionKey(SeiriShare.media(thumb.id)),
                            )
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
    titleAlpha: Float = 1f,
    titleTranslationY: Float = 0f,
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
                    modifier = Modifier.graphicsLayer {
                        alpha = titleAlpha
                        translationY = titleTranslationY
                    },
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
