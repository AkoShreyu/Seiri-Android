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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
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
import com.akoshreyu.seiri.ui.MediaPagesGrid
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
import com.akoshreyu.seiri.ui.SeiriBrandHeader
import com.akoshreyu.seiri.ui.SeiriLoadingIndicator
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
import com.akoshreyu.seiri.ui.AlbumGrouping
import com.akoshreyu.seiri.ui.albumGroupingFromKey
import com.akoshreyu.seiri.ui.SortGroupMenu
import kotlinx.coroutines.flow.combine
import com.akoshreyu.seiri.ui.layoutComfortableSections
import com.akoshreyu.seiri.ui.layoutSquareSections
import com.akoshreyu.seiri.ui.scrollFraction
import com.akoshreyu.seiri.ui.sectionGrain
import com.akoshreyu.seiri.ui.verifiedSpanIds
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


class AlbumViewModel(
    private val repository: MediaRepository,
    private val preferences: UserPreferences,
    private val albumKey: String,
) : ViewModel() {
    val header: StateFlow<AlbumHeaderState> = repository.browse
        .map { albumHeader(albumKey, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), albumHeader(albumKey, repository.browse.value))

    private val sortState = MutableStateFlow(SearchSort.Newest)
    val sort: StateFlow<SearchSort> = sortState.asStateFlow()

    private val randomSeedState = MutableStateFlow(0L)
    val randomSeed: StateFlow<Long> = randomSeedState.asStateFlow()

    private val userGrouping = MutableStateFlow<AlbumGrouping?>(null)
    val grouping: StateFlow<AlbumGrouping> = combine(preferences.albumGrouping, userGrouping) { pref, user ->
        user ?: albumGroupingFromKey(pref)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AlbumGrouping.Day)

    @OptIn(ExperimentalCoroutinesApi::class)
    val pages = combine(sortState, randomSeedState) { sortOrder, seed -> sortOrder to seed }
        .flatMapLatest { (sortOrder, seed) ->
            repository.albumPages(albumKey, sortOrder, seed)
        }.cachedIn(viewModelScope)

    fun setSort(newSort: SearchSort) {
        if (newSort == SearchSort.Random) {
            randomSeedState.value = kotlin.random.Random.Default.nextLong()
        }
        sortState.value = newSort
    }

    fun setGrouping(newGrouping: AlbumGrouping) {
        userGrouping.value = newGrouping
    }

    val badges: StateFlow<Map<Long, TagBadge>> = repository.tagBadges

    private val selectionState = MutableStateFlow(ItemSelection())
    val selection: StateFlow<ItemSelection> = selectionState.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val scrubTimes: StateFlow<LongArray> = sortState.flatMapLatest { sortOrder ->
        repository.albumSortTimes(albumKey, sortOrder)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LongArray(0))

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

    fun enterSelection() {
        selectionState.update { it.enter() }
    }

    fun dragTo(order: List<Long>, underId: Long) {
        selectionState.update { it.dragTo(order, underId) }
    }

    fun endDrag() {
        selectionState.update { it.endDrag() }
    }

    /** Header tap selects every id in that day or month, or clears them when they are all in. */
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

    fun libraryGeneration(): Long = repository.libraryGeneration().toLong()

    /**
     * Header tap when the paging snapshot does not already prove the section.
     * Loads the album once and keeps the slice only when it is still the tapped sequence.
     */
    fun selectSpan(
        start: Int,
        endExclusive: Int,
        pageCount: Int,
        timesAtTap: LongArray,
        generationAtTap: Long,
    ) {
        if (endExclusive <= start || start < 0 || pageCount <= 0) return
        if (timesAtTap.size != pageCount) return
        val capturedTimes = timesAtTap.copyOf()
        val sortAtTap = sortState.value
        viewModelScope.launch {
            if (sortState.value != sortAtTap) return@launch
            if (repository.libraryGeneration().toLong() != generationAtTap) return@launch
            val items = repository.loadAlbum(albumKey, sortAtTap)
            if (sortState.value != sortAtTap) return@launch
            val ids = verifiedSpanIds(
                start = start,
                endExclusive = endExclusive,
                pageCountAtTap = pageCount,
                generationAtTap = generationAtTap,
                generationNow = repository.libraryGeneration().toLong(),
                capturedTimes = capturedTimes,
                loadedIds = LongArray(items.size) { items[it].id },
                loadedTimes = LongArray(items.size) { items[it].sortTimeMillis() },
            )
            if (ids.isEmpty()) return@launch
            selectSection(ids)
        }
    }

    suspend fun mediaForSelection(ids: Set<Long>): List<MediaItem> {
        if (ids.isEmpty()) return emptyList()
        return repository.loadAlbum(albumKey, sortState.value, randomSeedState.value).filter { it.id in ids }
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

    fun selectAll() {
        viewModelScope.launch {
            val ids = repository.allIdsInAlbum(albumKey).toSet()
            selectionState.update { state ->
                if (!state.active) state else state.select(ids)
            }
        }
    }

    fun restoreAll() {
        if (!inTrash) return
        viewModelScope.launch {
            val ids = repository.trashItemIds()
            if (ids.isNotEmpty()) actions.trash(ids, trashed = false)
        }
    }

    fun deleteAll() {
        if (!inTrash) return
        viewModelScope.launch {
            val ids = repository.trashItemIds()
            if (ids.isNotEmpty()) actions.delete(ids)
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

    fun requestTagOnPc(albumName: String) {
        val ids = selectionState.value.ids
        if (ids.isEmpty()) return
        val albumPath = AlbumSources.folderPath(albumKey).orEmpty()
        actions.requestTagOnPc(ids, albumPath, albumName)
    }

    fun tagUntaggedOnPc(albumName: String) {
        val scope = SearchScope.fromKey(albumKey)
        val albumPath = AlbumSources.folderPath(albumKey).orEmpty()
        viewModelScope.launch {
            val ids = repository.untaggedIds(scope)
            if (ids.isEmpty()) {
                repository.publishJobMessage("No untagged photos in $albumName")
                return@launch
            }
            selectionState.value = ItemSelection(active = true, ids = ids.toSet())
            actions.requestTagOnPc(ids, albumPath, albumName)
        }
    }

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
        fun factory(repository: MediaRepository, preferences: UserPreferences, albumKey: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { AlbumViewModel(repository, preferences, albumKey) }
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
    initialZoomedInLayout: String? = null,
    onOpenItemSeeded: ((Int, Long, String, Long) -> Unit)? = null,
) {
    val graph = LocalSeiriGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = graph.preferences
    val showUntagged by preferences.showUntaggedCounts.collectAsStateWithLifecycle(false)
    val showCountBadges by preferences.showTagCountBadges.collectAsStateWithLifecycle(false)
    val gridSpacing by preferences.gridSpacingDp.collectAsStateWithLifecycle(3)
    val holdToSelect by preferences.holdToSelect.collectAsStateWithLifecycle(true)
    val copiedMessage = stringResource(UiR.string.copied_to_clipboard)
    val viewModel: AlbumViewModel = viewModel(
        key = albumKey,
        factory = AlbumViewModel.factory(graph.repository, graph.preferences, albumKey),
    )
    val currentSort by viewModel.sort.collectAsStateWithLifecycle()
    val currentRandomSeed by viewModel.randomSeed.collectAsStateWithLifecycle()
    val currentGrouping by viewModel.grouping.collectAsStateWithLifecycle()
    val header by viewModel.header.collectAsStateWithLifecycle()
    val pages = viewModel.pages.collectAsLazyPagingItems()
    val badges by viewModel.badges.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val scrubTimes by viewModel.scrubTimes.collectAsStateWithLifecycle()
    val observedZoomedInLayout by preferences.zoomedInLayout.collectAsStateWithLifecycle(
        initialValue = initialZoomedInLayout ?: UserPreferences.ZOOMED_IN_RIVER,
    )
    val zoomedInLayout = observedZoomedInLayout
    LaunchedEffect(selection.active) { onSelectionActiveChange(selection.active) }
    DisposableEffect(Unit) {
        onDispose { onSelectionActiveChange(false) }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmTrashOpen by remember { mutableStateOf(false) }
    var confirmRestoreAll by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    val confirmTrash by graph.preferences.confirmTrash.collectAsStateWithLifecycle(false)
    val savedGridCellDp by graph.preferences.gridCellDp.collectAsStateWithLifecycle(null)
    val zoomLevel = rememberGridZoomLevel(graph.preferences, savedGridCellDp)
    val bridgeEnabled by graph.bridge.bridgeEnabled.collectAsStateWithLifecycle()
    val hasPairedPc by graph.bridge.hasPairedPc.collectAsStateWithLifecycle()
    val canTagOnPc = bridgeEnabled && hasPairedPc && !viewModel.inTrash
    val albumTitleText = header.title.text()
    FileActionHost(
        prompts = viewModel.actionPrompts,
        snackbarHostState = snackbarHostState,
        onLaunchFinished = viewModel::onLaunchFinished,
        onRename = viewModel::rename,
        onRelocate = viewModel::relocate,
        onTagOnPcStarted = viewModel::clearSelection,
    )
    if (confirmRestoreAll) {
        val totalCount = header.fileCount.coerceAtLeast(pages.itemCount)
        AlertDialog(
            onDismissRequest = { confirmRestoreAll = false },
            title = { Text(stringResource(R.string.trash_restore_all_title)) },
            text = { Text(stringResource(R.string.trash_restore_all_body, totalCount)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmRestoreAll = false
                        viewModel.restoreAll()
                    },
                ) {
                    Text(stringResource(R.string.trash_restore_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestoreAll = false }) {
                    Text(stringResource(UiR.string.action_cancel))
                }
            },
        )
    }
    if (confirmDeleteAll) {
        val totalCount = header.fileCount.coerceAtLeast(pages.itemCount)
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(stringResource(R.string.trash_delete_all_title)) },
            text = { Text(stringResource(R.string.trash_delete_all_body, totalCount)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteAll = false
                        viewModel.deleteAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.trash_delete_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) {
                    Text(stringResource(UiR.string.action_cancel))
                }
            },
        )
    }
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
        onOpenItem = { index, itemId ->
            if (onOpenItemSeeded != null) {
                onOpenItemSeeded(index, itemId, currentSort.key, currentRandomSeed)
            } else {
                onOpenItem(index, itemId, currentSort.key)
            }
        },
        onSearch = onSearch,
        onLongPressItem = viewModel::longPressItem,
        onDrag = viewModel::dragTo,
        onDragEnd = viewModel::endDrag,
        onSelectSection = viewModel::selectSection,
        onSelectSpan = { start, end, _ ->
            viewModel.selectSpan(
                start,
                end,
                pages.itemCount,
                scrubTimes,
                viewModel.libraryGeneration(),
            )
        },
        onToggleItem = viewModel::toggleItem,
        onClearSelection = viewModel::clearSelection,
        onSelectUntagged = viewModel::selectUntagged,
        onSelectAll = viewModel::selectAll,
        onRestoreAll = { confirmRestoreAll = true },
        onDeleteAll = { confirmDeleteAll = true },
        snackbarHostState = snackbarHostState,
        inTrash = viewModel.inTrash,
        onFavourite = viewModel::favouriteSelection,
        onRename = if (selection.ids.size == 1) viewModel::requestRename else null,
        onMove = viewModel::requestMove,
        onCopy = {
            val selected = selection.ids
            scope.launch {
                val items = ClipboardCopy.itemsForClipboard(selected, viewModel.mediaForSelection(selected)) ?: return@launch
                if (!ClipboardCopy.copyMediaList(context, items)) return@launch
                viewModel.clearSelection()
                snackbarHostState.showSnackbar(copiedMessage)
            }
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
        onTagOnPc = if (canTagOnPc) {
            { viewModel.requestTagOnPc(albumTitleText) }
        } else {
            null
        },
        onTagUntaggedOnPc = if (canTagOnPc && showBack) {
            { viewModel.tagUntaggedOnPc(albumTitleText) }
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
        holdToSelect = holdToSelect,
        onEnterSelection = viewModel::enterSelection,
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
    onSelectSpan: (Int, Int, SectionGrain) -> Unit,
    onToggleItem: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onSelectUntagged: () -> Unit,
    onSelectAll: () -> Unit,
    onRestoreAll: () -> Unit,
    onDeleteAll: () -> Unit,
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
    onTagOnPc: (() -> Unit)? = null,
    onTagUntaggedOnPc: (() -> Unit)? = null,
    level: GridZoomLevel,
    onLevel: (GridZoomLevel) -> Unit,
    showBack: Boolean = true,
    showCoverHeader: Boolean = true,
    bottomContentPadding: Dp = 0.dp,
    onOpenSettings: (() -> Unit)? = null,
    showUntagged: Boolean = false,
    showCountBadges: Boolean = false,
    gridSpacing: Int = 3,
    holdToSelect: Boolean = true,
    onEnterSelection: () -> Unit = {},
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
                    SeiriLoadingIndicator(Modifier.semantics { contentDescription = loadingDescription })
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
                    onSelectAll = onSelectAll,
                    onFavourite = onFavourite,
                    onRename = onRename,
                    onMove = onMove,
                    onCopy = onCopy,
                    onTrash = onTrash,
                    onDelete = onDelete,
                    onShare = onShare,
                    inTrash = inTrash,
                    onSetBackdrop = onSetBackdrop,
                    onTagOnPc = onTagOnPc,
                )
            } else {
                val titleAlpha = if (showBack) ((collapseFraction - 0.35f) / 0.65f).coerceIn(0f, 1f) else 1f
                val titleTranslationY = if (showBack) (1f - collapseFraction) * with(density) { 16.dp.toPx() } else 0f
                var albumOverflowOpen by remember { mutableStateOf(false) }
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
                        if (!holdToSelect) {
                            Box {
                                IconButton(onClick = { albumOverflowOpen = true }) {
                                    Icon(
                                        Icons.Filled.MoreVert,
                                        contentDescription = stringResource(UiR.string.action_more),
                                    )
                                }
                                DropdownMenu(
                                    expanded = albumOverflowOpen,
                                    onDismissRequest = { albumOverflowOpen = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(UiR.string.action_select)) },
                                        onClick = {
                                            albumOverflowOpen = false
                                            onEnterSelection()
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        IconButton(onClick = onSearch) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(UiR.string.search))
                        }
                        if (!holdToSelect || onTagUntaggedOnPc != null) {
                            Box {
                                IconButton(onClick = { albumOverflowOpen = true }) {
                                    Icon(
                                        Icons.Filled.MoreVert,
                                        contentDescription = stringResource(R.string.album_more),
                                    )
                                }
                                DropdownMenu(
                                    expanded = albumOverflowOpen,
                                    onDismissRequest = { albumOverflowOpen = false },
                                ) {
                                    if (!holdToSelect) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(UiR.string.action_select)) },
                                            onClick = {
                                                albumOverflowOpen = false
                                                onEnterSelection()
                                            },
                                        )
                                    }
                                    if (onTagUntaggedOnPc != null) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(UiR.string.action_tag_untagged_on_pc)) },
                                            onClick = {
                                                albumOverflowOpen = false
                                                onTagUntaggedOnPc()
                                            },
                                        )
                                    }
                                }
                            }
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
                            if (size.height > 0 && (headerHeightPx == 0f || scrollOffset == 0f)) {
                                headerHeightPx = size.height.toFloat()
                            }
                        },
                    )
                }
            }
            if (!selection.active && inTrash && header.fileCount.coerceAtLeast(pages.itemCount) > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onRestoreAll,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.Filled.RestoreFromTrash,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.trash_restore_all))
                    }
                    OutlinedButton(
                        onClick = onDeleteAll,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.Filled.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.trash_delete_all))
                    }
                }
            }
            MediaPagesGrid(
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
                onSelectSpan = onSelectSpan,
                bottomContentPadding = bottomContentPadding,
                showUntagged = showUntagged,
                showCountBadges = showCountBadges,
                gridSpacing = gridSpacing,
                holdToSelect = holdToSelect,
                zoomedInLayout = zoomedInLayout,
                grouping = currentGrouping,
                onGrouping = onGrouping,
                onScrollOffsetChange = { scrollOffset = it },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

@Composable
fun AlbumContent(
    state: AlbumUiState,
    onBack: () -> Unit,
    onOpenItem: (Int, Long) -> Unit,
    onSearch: () -> Unit = {},
    modifier: Modifier = Modifier,
    columns: Int? = null,
    showBack: Boolean = true,
    showTagCountBadges: Boolean = false,
    showUntaggedCounts: Boolean = false,
    gridSpacing: Int = 3,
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
                    title = if (!showBack) stringResource(UiR.string.app_display_name) else state.title.text(),
                    onBack = if (showBack) onBack else null,
                ) {
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(UiR.string.search))
                    }
                }
            },
        ) { innerPadding ->
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                if (state.loading) {
                    SeiriLoadingIndicator(Modifier.semantics { contentDescription = loadingDescription })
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
                horizontalArrangement = Arrangement.spacedBy(gridSpacing.dp),
                verticalArrangement = Arrangement.spacedBy(gridSpacing.dp),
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
                val isBrand = onBack == null && title == stringResource(UiR.string.app_display_name)
                if (isBrand) {
                    SeiriBrandHeader(
                        title = title,
                        modifier = Modifier.graphicsLayer {
                            alpha = titleAlpha
                            translationY = titleTranslationY
                        },
                    )
                } else {
                    Text(
                        text = title,
                        fontFamily = if (onBack != null) Lora else null,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        lineHeight = 28.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            alpha = titleAlpha
                            translationY = titleTranslationY
                        },
                    )
                }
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
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Text(
            text = title,
            fontFamily = Lora,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 24.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
