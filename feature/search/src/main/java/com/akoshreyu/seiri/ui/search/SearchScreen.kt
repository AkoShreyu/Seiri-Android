/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.akoshreyu.seiri.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import com.akoshreyu.seiri.ui.SeiriLoadingIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.data.ItemSelection
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.TagBadge
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.db.TagSuggestion
import com.akoshreyu.seiri.search.R
import com.akoshreyu.seiri.tags.search.ChipPolarity
import com.akoshreyu.seiri.tags.search.FilterSheet
import com.akoshreyu.seiri.tags.search.SearchChip
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.SearchState
import com.akoshreyu.seiri.tags.search.ValueBounds
import com.akoshreyu.seiri.tags.search.effectiveFavorite
import com.akoshreyu.seiri.tags.search.effectiveTagged
import com.akoshreyu.seiri.tags.search.withPolarity
import com.akoshreyu.seiri.ui.AlbumGrouping
import com.akoshreyu.seiri.ui.DeleteConfirmDialog
import com.akoshreyu.seiri.ui.FileActionHost
import com.akoshreyu.seiri.ui.GridZoomLevel
import com.akoshreyu.seiri.ui.GridZoomLevelSaver
import com.akoshreyu.seiri.ui.GridZoomMotion
import com.akoshreyu.seiri.ui.LocalGalleryViewerBridge
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.Lora
import com.akoshreyu.seiri.ui.MediaGridCell
import com.akoshreyu.seiri.ui.MediaPagesGrid
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.SeiriShare
import com.akoshreyu.seiri.ui.SelectionBar
import com.akoshreyu.seiri.ui.SortGroupMenu
import com.akoshreyu.seiri.ui.SectionGrain
import com.akoshreyu.seiri.ui.displayedBadge
import com.akoshreyu.seiri.ui.gridPlaceholderColor
import com.akoshreyu.seiri.ui.photoDragSelect
import com.akoshreyu.seiri.ui.rememberGridZoomLevel
import com.akoshreyu.seiri.ui.rememberPagingRevealState
import com.akoshreyu.seiri.ui.rememberSquareColumns
import com.akoshreyu.seiri.ui.sharedTransitionKey
import com.akoshreyu.seiri.ui.trashNeedsConfirm
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun SearchScreen(
    initialScope: String,
    albumKey: String,
    initialQuery: String,
    initialSort: String,
    revealed: Pair<String, Long>?,
    onBack: () -> Unit,
    onOpenItem: (index: Int, scopeKey: String, query: String, sortKey: String, itemId: Long) -> Unit,
    onOpenItemSeeded: ((index: Int, scopeKey: String, query: String, sortKey: String, itemId: Long, seed: Long) -> Unit)? = null,
    initialOpenFilters: Boolean = false,
) {
    val graph = LocalSeiriGraph.current
    val repository = graph.repository
    val preferences = graph.preferences
    val viewModel: SearchViewModel = viewModel(
        key = "$initialScope:$albumKey:$initialQuery:$initialSort",
        factory = SearchViewModel.factory(repository, preferences, albumKey, initialScope, initialQuery, initialSort),
    )

    val mode by viewModel.modeState.collectAsStateWithLifecycle()
    val randomSeed by viewModel.randomSeed.collectAsStateWithLifecycle()
    val grouping by viewModel.groupingState.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val scope by viewModel.scopeState.collectAsStateWithLifecycle()
    val sort by viewModel.sortState.collectAsStateWithLifecycle()
    val lexicon by viewModel.lexiconState.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestionState.collectAsStateWithLifecycle()
    val formats by viewModel.formatState.collectAsStateWithLifecycle()
    val contradictions by viewModel.contradictions.collectAsStateWithLifecycle()
    val count by viewModel.count.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val pinnedSearches by viewModel.pinnedSearches.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmTrashOpen by remember { mutableStateOf(false) }
    val confirmTrash by graph.preferences.confirmTrash.collectAsStateWithLifecycle(false)
    val bridgeEnabled by graph.bridge.bridgeEnabled.collectAsStateWithLifecycle()
    val hasPairedPc by graph.bridge.hasPairedPc.collectAsStateWithLifecycle()

    FileActionHost(
        prompts = viewModel.actionPrompts,
        snackbarHostState = snackbarHostState,
        onLaunchFinished = viewModel::onLaunchFinished,
        onRename = viewModel::rename,
        onRelocate = viewModel::relocate,
        onTagOnPcStarted = viewModel::clearSelection,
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
        com.akoshreyu.seiri.ui.TrashConfirmDialog(
            count = selection.ids.size.coerceAtLeast(1),
            onDismiss = { confirmTrashOpen = false },
            onConfirm = {
                confirmTrashOpen = false
                viewModel.trashSelection()
            },
        )
    }

    val index by viewModel.index.collectAsStateWithLifecycle()
    val pages = viewModel.pages.collectAsLazyPagingItems()
    val badges by repository.tagBadges.collectAsStateWithLifecycle()
    val blocking = contradictions.firstOrNull()
        ?: editor.chips.filterIsInstance<SearchChip.Invalid>().firstOrNull()?.reason
    val runnable = blocking == null && editor.chips.isNotEmpty()
    val liveKey = SearchScope.revealKey(SearchScope.keyOf(scope), viewModel.canonicalQuery(), SearchSort.keyOf(sort))
    val showUntagged by graph.preferences.showUntaggedCounts.collectAsStateWithLifecycle(false)
    val showCountBadges by graph.preferences.showTagCountBadges.collectAsStateWithLifecycle(false)
    val observedZoomedInLayout by graph.preferences.zoomedInLayout.collectAsStateWithLifecycle(initialValue = null)
    var cachedZoomedInLayout by rememberSaveable { mutableStateOf<String?>(null) }
    val zoomedInLayout = observedZoomedInLayout ?: cachedZoomedInLayout ?: UserPreferences.ZOOMED_IN_RIVER
    if (observedZoomedInLayout != null && observedZoomedInLayout != cachedZoomedInLayout) {
        cachedZoomedInLayout = observedZoomedInLayout
    }
    val gridSpacing by graph.preferences.gridSpacingDp.collectAsStateWithLifecycle(3)
    val holdToSelect by graph.preferences.holdToSelect.collectAsStateWithLifecycle(true)

    BackHandler(enabled = true) {
        if (selection.active) {
            viewModel.clearSelection()
        } else if (mode == SearchScreenMode.Builder && pages.itemCount > 0) {
            viewModel.setMode(SearchScreenMode.Results)
        } else {
            onBack()
        }
    }

    if (mode == SearchScreenMode.Builder) {
        SearchBuilderScreen(
            editor = editor,
            lexicon = lexicon,
            formats = formats,
            suggestions = suggestions.map { SuggestionRow(it.name, it.category, it.usageCount) },
            pinnedSearches = pinnedSearches,
            recentSearches = recentSearches,
            count = count,
            blocking = blocking,
            runnable = runnable,
            indexing = index.running,
            showIndexLine = index.showLine,
            indexed = index.indexed,
            indexTotal = index.total,
            onBack = { if (pages.itemCount > 0) viewModel.setMode(SearchScreenMode.Results) else onBack() },
            onSearch = { viewModel.executeSearch() },
            onDraft = viewModel::replaceDraft,
            onEnter = viewModel::commitDraft,
            onBackspace = viewModel::backspace,
            onPickSuggestion = viewModel::pickSuggestion,
            onSetPolarity = viewModel::setPolarity,
            onRemoveChip = viewModel::removeChip,
            onExecuteQuery = { viewModel.executeSearch(it) },
            onPinSearch = viewModel::pinSearch,
            onUnpinSearch = viewModel::unpinSearch,
            onDeleteSearch = viewModel::deleteSearch,
            onSetType = viewModel::setType,
            onCycleFormat = viewModel::cycleFormat,
            onCycleFolder = viewModel::cycleFolder,
            onSetSize = viewModel::setSize,
            onSetModified = viewModel::setModified,
            onSetTaken = viewModel::setTaken,
            onSetStatus = viewModel::setStatus,
            onSetFavorite = viewModel::setFavorite,
            onSetTagCount = viewModel::setTagCount,
            snackbarHostState = snackbarHostState,
        )
    } else {
        SearchResultsScreen(
            editor = editor,
            scope = scope,
            sort = sort,
            grouping = grouping,
            count = count,
            blocking = blocking,
            pages = pages,
            badges = badges,
            selection = selection,
            revealItemId = revealed?.takeIf { it.first == liveKey }?.second,
            showUntagged = showUntagged,
            showCountBadges = showCountBadges,
            zoomedInLayout = zoomedInLayout,
            gridSpacingDp = gridSpacing,
            holdToSelect = holdToSelect,
            onEnterSelection = viewModel::enterSelection,
            preferences = graph.preferences,
            lexicon = lexicon,
            zone = remember { ZoneId.systemDefault() },
            onBack = onBack,
            onOpenBuilder = { viewModel.setMode(SearchScreenMode.Builder) },
            onSort = viewModel::setSort,
            onGrouping = viewModel::setGrouping,
            onOpenItem = { indexInGrid, itemId ->
                if (onOpenItemSeeded != null) {
                    onOpenItemSeeded(indexInGrid, SearchScope.keyOf(scope), viewModel.canonicalQuery(), SearchSort.keyOf(sort), itemId, randomSeed)
                } else {
                    onOpenItem(indexInGrid, SearchScope.keyOf(scope), viewModel.canonicalQuery(), SearchSort.keyOf(sort), itemId)
                }
            },
            onLongPressItem = viewModel::longPressItem,
            onToggleItem = viewModel::toggleItem,
            onSelectSection = viewModel::selectSection,
            onSelectSpan = { start, end, grain ->
                val count = pages.itemCount
                val snapshot = pages.itemSnapshotList
                val seen = List(count) { index -> snapshot.getOrNull(index)?.id }
                viewModel.selectSpan(start, end, count, seen, grain)
            },
            onClearSelection = viewModel::clearSelection,
            onSelectUntagged = viewModel::selectUntagged,
            onSelectAll = viewModel::selectAll,
            onDrag = viewModel::dragTo,
            onDragEnd = viewModel::endDrag,
            onFavourite = viewModel::favouriteSelection,
            onRename = if (selection.ids.size == 1) viewModel::requestRename else null,
            onMove = viewModel::requestMove,
            onCopy = viewModel::requestCopy,
            onTrash = {
                if (trashNeedsConfirm(confirmTrash, restoring = scope is SearchScope.Trash)) {
                    confirmTrashOpen = true
                } else {
                    viewModel.trashSelection()
                }
            },
            onDelete = { confirmDelete = true },
            onShare = viewModel::shareSelection,
            onTagOnPc = if (bridgeEnabled && hasPairedPc && scope !is SearchScope.Trash) {
                viewModel::requestTagOnPc
            } else {
                null
            },
            inTrash = scope is SearchScope.Trash,
            snackbarHostState = snackbarHostState,
        )
    }
}

@Composable
private fun SearchBuilderScreen(
    editor: SearchState,
    lexicon: SearchLexicon,
    formats: List<String>,
    suggestions: List<SuggestionRow>,
    pinnedSearches: List<String>,
    recentSearches: List<String>,
    count: Int?,
    blocking: String?,
    runnable: Boolean,
    indexing: Boolean,
    showIndexLine: Boolean,
    indexed: Int,
    indexTotal: Int,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onDraft: (String) -> Unit,
    onEnter: () -> Unit,
    onBackspace: () -> Unit,
    onPickSuggestion: (name: String, category: String) -> Unit,
    onSetPolarity: (Int, ChipPolarity) -> Unit,
    onRemoveChip: (Int) -> Unit,
    onExecuteQuery: (String) -> Unit,
    onPinSearch: (String) -> Unit,
    onUnpinSearch: (String) -> Unit,
    onDeleteSearch: (String) -> Unit,
    onSetType: (String?) -> Unit,
    onCycleFormat: (String) -> Unit,
    onCycleFolder: (String) -> Unit,
    onSetSize: (ValueBounds?) -> Unit,
    onSetModified: (ValueBounds?) -> Unit,
    onSetTaken: (ValueBounds?) -> Unit,
    onSetStatus: (Boolean?) -> Unit,
    onSetFavorite: (Boolean?) -> Unit = {},
    onSetTagCount: (ValueBounds?) -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val zone = remember { ZoneId.systemDefault() }
    var pinnedExpanded by remember { mutableStateOf(false) }
    var recentExpanded by remember { mutableStateOf(false) }
    var foldersExpanded by remember { mutableStateOf(false) }
    var showModifiedPicker by remember { mutableStateOf(false) }
    var showTakenPicker by remember { mutableStateOf(false) }

    if (showModifiedPicker) {
        DateRangePickerDialog(
            onDismiss = { showModifiedPicker = false },
            onConfirm = { start, end ->
                onSetModified(SearchGrammar.pickerDateBounds(start, end, zone))
            },
        )
    }
    if (showTakenPicker) {
        DateRangePickerDialog(
            onDismiss = { showTakenPicker = false },
            onConfirm = { start, end ->
                onSetTaken(SearchGrammar.pickerDateBounds(start, end, zone))
            },
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                expandedHeight = 64.dp,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                    }
                },
                title = {
                    Text(
                        text = stringResource(UiR.string.search),
                        fontFamily = Lora,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                actions = {
                    Button(
                        onClick = onSearch,
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .testTag("search-button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = count?.let { "$it" } ?: stringResource(UiR.string.search),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Search Draft Field
            SearchDraftField(
                draft = editor.draft,
                onDraft = onDraft,
                onBackspace = onBackspace,
                onEnter = onEnter,
                focusOnStart = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (blocking != null) {
                Text(
                    text = blocking,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            // Autocomplete suggestions
            if (suggestions.isNotEmpty() && editor.draft.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        suggestions.take(6).forEach { row ->
                            TextButton(
                                onClick = { onPickSuggestion(row.name, row.category) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = row.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${row.category} · ${row.count}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (editor.draft.isEmpty() && editor.chips.isEmpty() && blocking == null) {
                Text(
                    text = stringResource(R.string.search_prompt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            // 2. Selected Chips Block (Tags & Filters)
            if (editor.chips.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        editor.chips.forEachIndexed { index, chip ->
                            SelectedChipItem(
                                chip = chip,
                                lexicon = lexicon,
                                zone = zone,
                                onSetPolarity = { onSetPolarity(index, it) },
                                onRemove = { onRemoveChip(index) },
                            )
                        }
                    }
                }
            }

            // 3. Pinned Searches Block
            if (pinnedSearches.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pinnedExpanded = !pinnedExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.pinned_searches),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp).weight(1f),
                        )
                        Icon(
                            imageVector = if (pinnedExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AnimatedVisibility(
                        visible = pinnedExpanded,
                        enter = expandVertically(),
                        exit = shrinkVertically(),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        ) {
                            pinnedSearches.forEach { query ->
                                SearchQueryChip(
                                    query = query,
                                    isPinned = true,
                                    onClick = { onExecuteQuery(query) },
                                    onPin = { onPinSearch(query) },
                                    onUnpin = { onUnpinSearch(query) },
                                    onDelete = { onDeleteSearch(query) },
                                )
                            }
                        }
                    }
                }
            }

            // 4. Recent Searches Block
            if (recentSearches.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { recentExpanded = !recentExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.recent_searches),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp).weight(1f),
                        )
                        Icon(
                            imageVector = if (recentExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AnimatedVisibility(
                        visible = recentExpanded,
                        enter = expandVertically(),
                        exit = shrinkVertically(),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        ) {
                            recentSearches.forEach { query ->
                                SearchQueryChip(
                                    query = query,
                                    isPinned = false,
                                    onClick = { onExecuteQuery(query) },
                                    onPin = { onPinSearch(query) },
                                    onUnpin = { onUnpinSearch(query) },
                                    onDelete = { onDeleteSearch(query) },
                                )
                            }
                        }
                    }
                }
            }

            // 5. Integrated Filters Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.search_filters),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )

                // (a) Type: Both | Images | Videos
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.filter_type), style = MaterialTheme.typography.labelLarge)
                    val activeType = editor.chips.filterIsInstance<SearchChip.Type>().firstOrNull()?.type
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = activeType == null,
                            onClick = { onSetType(null) },
                            shape = SegmentedButtonDefaults.itemShape(0, 3),
                        ) { Text(stringResource(R.string.filter_both)) }
                        SegmentedButton(
                            selected = activeType == "image",
                            onClick = { onSetType("image") },
                            shape = SegmentedButtonDefaults.itemShape(1, 3),
                        ) { Text(stringResource(R.string.filter_images)) }
                        SegmentedButton(
                            selected = activeType == "video",
                            onClick = { onSetType("video") },
                            shape = SegmentedButtonDefaults.itemShape(2, 3),
                        ) { Text(stringResource(R.string.filter_videos)) }
                    }
                }

                // (b) Formats: tri-state chips
                val choices = FilterSheet.formatChoices(formats, editor.chips)
                if (choices.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.filter_format), style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            choices.forEach { ext ->
                                val chip = editor.chips.filterIsInstance<SearchChip.Format>().firstOrNull { it.extension == ext }
                                TriStateChip(
                                    label = ext,
                                    polarity = chip?.polarity,
                                    onClick = { onCycleFormat(ext) },
                                )
                            }
                        }
                    }
                }

                // (c) Size: quick presets + bounds field
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.filter_size), style = MaterialTheme.typography.labelLarge)
                    val activeSize = editor.chips.filterIsInstance<SearchChip.Size>().firstOrNull()?.bounds
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SizePresetChip(
                            label = stringResource(R.string.size_less_1mb),
                            bounds = ValueBounds(upper = 1048576L),
                            active = activeSize,
                            onSelect = onSetSize,
                        )
                        SizePresetChip(
                            label = stringResource(R.string.size_1_5mb),
                            bounds = ValueBounds(lower = 1048576L, upper = 5242880L),
                            active = activeSize,
                            onSelect = onSetSize,
                        )
                        SizePresetChip(
                            label = stringResource(R.string.size_5_20mb),
                            bounds = ValueBounds(lower = 5242880L, upper = 20971520L),
                            active = activeSize,
                            onSelect = onSetSize,
                        )
                        SizePresetChip(
                            label = stringResource(R.string.size_more_20mb),
                            bounds = ValueBounds(lower = 20971520L),
                            active = activeSize,
                            onSelect = onSetSize,
                        )
                    }
                    BoundsField(
                        value = activeSize?.let { FilterSheet.fieldText(SearchChip.Size(it), zone) }.orEmpty(),
                        hint = stringResource(R.string.filter_size_hint),
                        onText = { text ->
                            when (val edit = FilterSheet.sizeField(text)) {
                                FilterSheet.FieldEdit.Clear -> onSetSize(null)
                                is FilterSheet.FieldEdit.Value -> onSetSize(edit.bounds)
                                FilterSheet.FieldEdit.Typing -> Unit
                            }
                        },
                    )
                }

                // (d) Date Modified: presets + DateRangePicker dialog trigger + field
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.filter_modified), style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = { showModifiedPicker = true }) {
                            Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(stringResource(R.string.date_custom), modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                    val activeModified = editor.chips.filterIsInstance<SearchChip.Modified>().firstOrNull()?.bounds
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val now = remember { System.currentTimeMillis() }
                        DatePresetChip(
                            label = stringResource(R.string.date_past_7_days),
                            bounds = ValueBounds(lower = now - 7L * 86400000L, upper = now),
                            active = activeModified,
                            onSelect = onSetModified,
                        )
                        DatePresetChip(
                            label = stringResource(R.string.date_past_30_days),
                            bounds = ValueBounds(lower = now - 30L * 86400000L, upper = now),
                            active = activeModified,
                            onSelect = onSetModified,
                        )
                        val startOfYear = remember(zone) {
                            LocalDate.now(zone).withDayOfYear(1).atStartOfDay(zone).toInstant().toEpochMilli()
                        }
                        DatePresetChip(
                            label = stringResource(R.string.date_this_year),
                            bounds = ValueBounds(lower = startOfYear, upper = now),
                            active = activeModified,
                            onSelect = onSetModified,
                        )
                    }
                    BoundsField(
                        value = activeModified?.let { FilterSheet.fieldText(SearchChip.Modified(it), zone) }.orEmpty(),
                        hint = stringResource(R.string.filter_date_hint),
                        onText = { text ->
                            when (val edit = FilterSheet.modifiedField(text, zone)) {
                                FilterSheet.FieldEdit.Clear -> onSetModified(null)
                                is FilterSheet.FieldEdit.Value -> onSetModified(edit.bounds)
                                FilterSheet.FieldEdit.Typing -> Unit
                            }
                        },
                    )
                }

                // (e) Date Taken: presets + DateRangePicker dialog trigger + field
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.filter_taken), style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = { showTakenPicker = true }) {
                            Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(stringResource(R.string.date_custom), modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                    val activeTaken = editor.chips.filterIsInstance<SearchChip.Taken>().firstOrNull()?.bounds
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val now = remember { System.currentTimeMillis() }
                        DatePresetChip(
                            label = stringResource(R.string.date_past_7_days),
                            bounds = ValueBounds(lower = now - 7L * 86400000L, upper = now),
                            active = activeTaken,
                            onSelect = onSetTaken,
                        )
                        DatePresetChip(
                            label = stringResource(R.string.date_past_30_days),
                            bounds = ValueBounds(lower = now - 30L * 86400000L, upper = now),
                            active = activeTaken,
                            onSelect = onSetTaken,
                        )
                        val startOfYear = remember(zone) {
                            LocalDate.now(zone).withDayOfYear(1).atStartOfDay(zone).toInstant().toEpochMilli()
                        }
                        DatePresetChip(
                            label = stringResource(R.string.date_this_year),
                            bounds = ValueBounds(lower = startOfYear, upper = now),
                            active = activeTaken,
                            onSelect = onSetTaken,
                        )
                    }
                    BoundsField(
                        value = activeTaken?.let { FilterSheet.fieldText(SearchChip.Taken(it), zone) }.orEmpty(),
                        hint = stringResource(R.string.filter_date_hint),
                        onText = { text ->
                            when (val edit = FilterSheet.takenField(text, zone)) {
                                FilterSheet.FieldEdit.Clear -> onSetTaken(null)
                                is FilterSheet.FieldEdit.Value -> onSetTaken(edit.bounds)
                                FilterSheet.FieldEdit.Typing -> Unit
                            }
                        },
                    )
                }

                // (f) Folders: 1 row collapsed (LazyRow) + Show all toggle + tri-state chips
                if (lexicon.folders().isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.filter_folders), style = MaterialTheme.typography.labelLarge)
                            if (lexicon.folders().size > 3) {
                                TextButton(onClick = { foldersExpanded = !foldersExpanded }) {
                                    Text(if (foldersExpanded) stringResource(R.string.show_less_folders) else stringResource(R.string.show_all_folders))
                                }
                            }
                        }
                        if (foldersExpanded) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                lexicon.folders().forEach { name ->
                                    val chip = editor.chips.filterIsInstance<SearchChip.Folder>().firstOrNull { it.name.equals(name, ignoreCase = true) }
                                    TriStateChip(
                                        label = lexicon.folderLabel(name),
                                        polarity = chip?.polarity,
                                        onClick = { onCycleFolder(name) },
                                    )
                                }
                            }
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(lexicon.folders()) { name ->
                                    val chip = editor.chips.filterIsInstance<SearchChip.Folder>().firstOrNull { it.name.equals(name, ignoreCase = true) }
                                    TriStateChip(
                                        label = lexicon.folderLabel(name),
                                        polarity = chip?.polarity,
                                        onClick = { onCycleFolder(name) },
                                    )
                                }
                            }
                        }
                    }
                }

                // (g) Tag Status: All | Tagged | Untagged
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.filter_status), style = MaterialTheme.typography.labelLarge)
                    val statusChip = editor.chips.filterIsInstance<SearchChip.TagStatus>().firstOrNull()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = statusChip == null,
                            onClick = { onSetStatus(null) },
                            label = { Text(stringResource(R.string.filter_all)) },
                        )
                        FilterChip(
                            selected = statusChip?.tagged == true && statusChip.polarity == ChipPolarity.Include,
                            onClick = { onSetStatus(if (statusChip?.tagged == true) null else true) },
                            label = { Text(stringResource(R.string.filter_tagged)) },
                        )
                        FilterChip(
                            selected = statusChip?.tagged == false && statusChip.polarity == ChipPolarity.Include,
                            onClick = { onSetStatus(if (statusChip?.tagged == false) null else false) },
                            label = { Text(stringResource(R.string.filter_untagged)) },
                        )
                    }
                }

                // (g2) Favorites: All | Favorites only | Not favorites
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.filter_favorites), style = MaterialTheme.typography.labelLarge)
                    val favChip = editor.chips.filterIsInstance<SearchChip.Favorite>().firstOrNull()
                    val favState = favChip?.effectiveFavorite()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = favState == null,
                            onClick = { onSetFavorite(null) },
                            label = { Text(stringResource(R.string.filter_all)) },
                        )
                        FilterChip(
                            selected = favState == true,
                            onClick = { onSetFavorite(if (favState == true) null else true) },
                            label = { Text(stringResource(R.string.filter_favorites_only)) },
                        )
                        FilterChip(
                            selected = favState == false,
                            onClick = { onSetFavorite(if (favState == false) null else false) },
                            label = { Text(stringResource(R.string.filter_not_favorites)) },
                        )
                    }
                }

                // (h) Tag Count: presets + bounds field
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.filter_count), style = MaterialTheme.typography.labelLarge)
                    val activeCount = editor.chips.filterIsInstance<SearchChip.TagCount>().firstOrNull()?.bounds
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CountPresetChip(
                            label = stringResource(R.string.tag_count_0),
                            bounds = ValueBounds(lower = 0L, upper = 0L),
                            active = activeCount,
                            onSelect = onSetTagCount,
                        )
                        CountPresetChip(
                            label = stringResource(R.string.tag_count_1_plus),
                            bounds = ValueBounds(lower = 1L),
                            active = activeCount,
                            onSelect = onSetTagCount,
                        )
                        CountPresetChip(
                            label = stringResource(R.string.tag_count_2_5),
                            bounds = ValueBounds(lower = 2L, upper = 5L),
                            active = activeCount,
                            onSelect = onSetTagCount,
                        )
                        CountPresetChip(
                            label = stringResource(R.string.tag_count_10_plus),
                            bounds = ValueBounds(lower = 10L),
                            active = activeCount,
                            onSelect = onSetTagCount,
                        )
                        CountPresetChip(
                            label = stringResource(R.string.tag_count_50_plus),
                            bounds = ValueBounds(lower = 50L),
                            active = activeCount,
                            onSelect = onSetTagCount,
                        )
                        CountPresetChip(
                            label = stringResource(R.string.tag_count_100_plus),
                            bounds = ValueBounds(lower = 100L),
                            active = activeCount,
                            onSelect = onSetTagCount,
                        )
                    }
                    BoundsField(
                        value = activeCount?.let { FilterSheet.fieldText(SearchChip.TagCount(it), zone) }.orEmpty(),
                        hint = stringResource(R.string.filter_count_hint),
                        onText = { text ->
                            when (val edit = FilterSheet.countField(text)) {
                                FilterSheet.FieldEdit.Clear -> onSetTagCount(null)
                                is FilterSheet.FieldEdit.Value -> onSetTagCount(edit.bounds)
                                FilterSheet.FieldEdit.Typing -> Unit
                            }
                        },
                    )
                }
            }

            if (showIndexLine) {
                Text(
                    stringResource(R.string.index_progress, FileSize.grouped(indexed), FileSize.grouped(indexTotal)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SearchResultsScreen(
    editor: SearchState,
    scope: SearchScope,
    sort: SearchSort,
    grouping: AlbumGrouping,
    count: Int?,
    blocking: String?,
    pages: androidx.paging.compose.LazyPagingItems<MediaItem>?,
    badges: Map<Long, TagBadge>,
    selection: ItemSelection,
    revealItemId: Long?,
    showUntagged: Boolean,
    showCountBadges: Boolean,
    onBack: () -> Unit,
    onOpenBuilder: () -> Unit,
    onSort: (SearchSort) -> Unit,
    onGrouping: (AlbumGrouping) -> Unit,
    onOpenItem: (Int, Long) -> Unit,
    onLongPressItem: (Long) -> Unit,
    onToggleItem: (Long) -> Unit,
    onSelectSection: (List<Long>) -> Unit,
    onSelectSpan: ((Int, Int, SectionGrain) -> Unit)? = null,
    onClearSelection: () -> Unit,
    onSelectUntagged: () -> Unit,
    onSelectAll: (() -> Unit)? = null,
    onDrag: (List<Long>, Long) -> Unit,
    onDragEnd: () -> Unit,
    onFavourite: () -> Unit,
    onRename: (() -> Unit)?,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onTrash: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    inTrash: Boolean,
    snackbarHostState: SnackbarHostState,
    onTagOnPc: (() -> Unit)? = null,
    zoomedInLayout: String = UserPreferences.ZOOMED_IN_RIVER,
    gridSpacingDp: Int = 3,
    holdToSelect: Boolean = true,
    onEnterSelection: () -> Unit = {},
    preferences: UserPreferences? = null,
    lexicon: SearchLexicon = SearchLexicon.EMPTY,
    zone: ZoneId = remember { ZoneId.systemDefault() },
) {
    val zoomLevel = if (preferences != null) {
        val savedGridCellDp by preferences.gridCellDp.collectAsStateWithLifecycle(null)
        rememberGridZoomLevel(preferences, savedGridCellDp)
    } else {
        rememberSaveable(saver = GridZoomLevelSaver) { mutableStateOf(GridZoomLevel.Day) }
    }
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
                    onTagOnPc = onTagOnPc,
                )
            } else {
                Column {
                    TopAppBar(
                        expandedHeight = 64.dp,
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        title = {
                            Text(
                                text = count?.let { pluralStringResource(UiR.plurals.item_count, it, it) } ?: stringResource(UiR.string.search),
                                fontSize = 20.sp,
                                lineHeight = 28.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                            }
                        },
                        actions = {
                            IconButton(onClick = onOpenBuilder) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = stringResource(R.string.edit_search),
                                )
                            }
                            SortGroupMenu(
                                currentSort = sort,
                                currentGrouping = grouping,
                                onSort = onSort,
                                onGrouping = onGrouping,
                            )
                            if (!holdToSelect) {
                                var searchOverflowOpen by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(onClick = { searchOverflowOpen = true }) {
                                        Icon(
                                            Icons.Filled.MoreVert,
                                            contentDescription = stringResource(UiR.string.action_more),
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = searchOverflowOpen,
                                        onDismissRequest = { searchOverflowOpen = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(UiR.string.action_select)) },
                                            onClick = {
                                                searchOverflowOpen = false
                                                onEnterSelection()
                                            },
                                        )
                                    }
                                }
                            }
                        },
                    )
                    if (editor.chips.isNotEmpty()) {
                        ActiveSearchChipsRow(
                            chips = editor.chips,
                            lexicon = lexicon,
                            zone = zone,
                            onClick = onOpenBuilder,
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                blocking != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(blocking, style = MaterialTheme.typography.bodyLarge)
                        OutlinedButton(onClick = onOpenBuilder) {
                            Text(stringResource(R.string.search_filters))
                        }
                    }
                }
                pages == null -> Unit
                pages.itemCount == 0 && pages.loadState.refresh is LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SeiriLoadingIndicator()
                }
                pages.itemCount == 0 -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.search_none), style = MaterialTheme.typography.bodyLarge)
                        OutlinedButton(onClick = onOpenBuilder) {
                            Text(stringResource(R.string.search_filters))
                        }
                    }
                }
                else -> {
                    MediaPagesGrid(
                        pages = pages,
                        badges = badges,
                        revealItemId = revealItemId,
                        selection = selection,
                        level = zoomLevel.value,
                        onLevel = { zoomLevel.value = it },
                        onOpenItem = onOpenItem,
                        onToggleItem = onToggleItem,
                        onLongPressItem = onLongPressItem,
                        onDrag = onDrag,
                        onDragEnd = onDragEnd,
                        onSelectSection = onSelectSection,
                        onSelectSpan = onSelectSpan,
                        showUntagged = showUntagged,
                        showCountBadges = showCountBadges,
                        zoomedInLayout = zoomedInLayout,
                        gridSpacing = gridSpacingDp,
                        holdToSelect = holdToSelect,
                        grouping = grouping,
                        onGrouping = onGrouping,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("search-grid"),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveSearchChipsRow(
    chips: List<SearchChip>,
    lexicon: SearchLexicon,
    zone: ZoneId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(chips.size) { index ->
            val chip = chips[index]
            val label = chipDisplayLabel(chip, lexicon, zone)
            val (containerColor, contentColor, icon) = when (chip.polarity) {
                ChipPolarity.Include -> Triple(
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                    Icons.Filled.Check,
                )
                ChipPolarity.Exclude -> Triple(
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                    Icons.Filled.Close,
                )
                ChipPolarity.AnyOf -> Triple(
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                    null,
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = containerColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClick),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = contentColor,
                        )
                    } else if (chip.polarity == ChipPolarity.AnyOf) {
                        Text(
                            text = "~",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = contentColor,
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = contentColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

data class SuggestionRow(val name: String, val category: String, val count: Int)

@Composable
internal fun SearchContent(
    editor: SearchState,
    scope: SearchScope,
    sort: SearchSort,
    albumKey: String,
    suggestions: List<SuggestionRow>,
    count: Int?,
    blocking: String?,
    runnable: Boolean,
    indexing: Boolean,
    showIndexLine: Boolean,
    indexed: Int,
    indexTotal: Int,
    pages: androidx.paging.compose.LazyPagingItems<MediaItem>?,
    badges: Map<Long, TagBadge> = emptyMap(),
    revealItemId: Long? = null,
    lexicon: SearchLexicon = SearchLexicon.EMPTY,
    focusOnStart: Boolean = false,
    onBack: () -> Unit,
    onDraft: (String) -> Unit,
    onEnter: () -> Unit = {},
    onBackspace: () -> Unit,
    onPick: (String, String) -> Unit,
    onPolarity: (Int, ChipPolarity) -> Unit,
    onRemove: (Int) -> Unit,
    onScope: (SearchScope) -> Unit = {},
    onSort: (SearchSort) -> Unit = {},
    onOpenItem: (Int, Long) -> Unit = { _, _ -> },
    formats: List<String> = emptyList(),
    sheetSuggestions: List<SuggestionRow> = emptyList(),
    onReplaceChips: (List<SearchChip>) -> Unit = {},
    onSheetDraft: (String) -> Unit = {},
    onOpenFilters: () -> Unit = {},
    selection: ItemSelection = ItemSelection(),
    onLongPressItem: (Long) -> Unit = {},
    onToggleItem: (Long) -> Unit = {},
    onSelectSection: (List<Long>) -> Unit = {},
    onClearSelection: () -> Unit = {},
    onSelectUntagged: () -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    inTrash: Boolean = false,
    onFavourite: () -> Unit = {},
    onRename: (() -> Unit)? = null,
    onMove: () -> Unit = {},
    onCopy: () -> Unit = {},
    onTrash: () -> Unit = {},
    onDelete: () -> Unit = {},
    onShare: () -> Unit = {},
    onDrag: (List<Long>, Long) -> Unit = { _, _ -> },
    onDragEnd: () -> Unit = {},
    recentSearches: List<String> = emptyList(),
    onApplyHistory: (String) -> Unit = {},
    showUntagged: Boolean = false,
    showCountBadges: Boolean = false,
) {
    var mode by remember {
        mutableStateOf(
            if (selection.active || (pages != null && pages.itemCount > 0)) {
                SearchScreenMode.Results
            } else {
                SearchScreenMode.Builder
            }
        )
    }
    LaunchedEffect(selection.active) {
        if (selection.active && mode != SearchScreenMode.Results) {
            mode = SearchScreenMode.Results
        }
    }
    var currentGrouping by remember { mutableStateOf(AlbumGrouping.Day) }

    if (mode == SearchScreenMode.Builder) {
        SearchBuilderScreen(
            editor = editor,
            lexicon = lexicon,
            formats = formats,
            suggestions = suggestions,
            pinnedSearches = emptyList(),
            recentSearches = recentSearches,
            count = count,
            blocking = blocking,
            runnable = runnable,
            indexing = indexing,
            showIndexLine = showIndexLine,
            indexed = indexed,
            indexTotal = indexTotal,
            onBack = onBack,
            onSearch = { mode = SearchScreenMode.Results },
            onDraft = onDraft,
            onEnter = onEnter,
            onBackspace = onBackspace,
            onPickSuggestion = onPick,
            onSetPolarity = onPolarity,
            onRemoveChip = onRemove,
            onExecuteQuery = { onApplyHistory(it); mode = SearchScreenMode.Results },
            onPinSearch = {},
            onUnpinSearch = {},
            onDeleteSearch = {},
            onSetType = { type ->
                val current = editor.chips.filterNot { it is SearchChip.Type }
                val next = if (type == null) current else current + SearchChip.Type(type, ChipPolarity.Include)
                onReplaceChips(next)
            },
            onCycleFormat = { ext ->
                onReplaceChips(FilterSheet.cycleFormat(editor.chips, ext))
            },
            onCycleFolder = { name ->
                onReplaceChips(FilterSheet.cycleFolder(editor.chips, name))
            },
            onSetSize = { bounds ->
                onReplaceChips(FilterSheet.setSize(editor.chips, bounds))
            },
            onSetModified = { bounds ->
                onReplaceChips(FilterSheet.setModified(editor.chips, bounds))
            },
            onSetTaken = { bounds ->
                onReplaceChips(FilterSheet.setTaken(editor.chips, bounds))
            },
            onSetStatus = { tagged ->
                onReplaceChips(FilterSheet.setStatus(editor.chips, tagged))
            },
            onSetTagCount = { bounds ->
                onReplaceChips(FilterSheet.setCount(editor.chips, bounds))
            },
            snackbarHostState = snackbarHostState ?: remember { SnackbarHostState() },
        )
    } else {
        SearchResultsScreen(
            editor = editor,
            scope = scope,
            sort = sort,
            grouping = currentGrouping,
            count = count,
            blocking = blocking,
            pages = pages,
            badges = badges,
            selection = selection,
            revealItemId = revealItemId,
            showUntagged = showUntagged,
            showCountBadges = showCountBadges,
            lexicon = lexicon,
            zone = remember { ZoneId.systemDefault() },
            onBack = onBack,
            onOpenBuilder = { mode = SearchScreenMode.Builder },
            onSort = onSort,
            onGrouping = { currentGrouping = it },
            onOpenItem = onOpenItem,
            onLongPressItem = onLongPressItem,
            onToggleItem = onToggleItem,
            onSelectSection = onSelectSection,
            onClearSelection = onClearSelection,
            onSelectUntagged = onSelectUntagged,
            onDrag = onDrag,
            onDragEnd = onDragEnd,
            onFavourite = onFavourite,
            onRename = onRename,
            onMove = onMove,
            onCopy = onCopy,
            onTrash = onTrash,
            onDelete = onDelete,
            onShare = onShare,
            inTrash = inTrash,
            snackbarHostState = snackbarHostState ?: remember { SnackbarHostState() },
        )
    }
}

private fun chipDisplayLabel(chip: SearchChip, lexicon: SearchLexicon, zone: ZoneId): String = when (chip) {
    is SearchChip.Tag -> SearchGrammar.label(chip, lexicon, zone)
    is SearchChip.Type -> "type: ${chip.type}"
    is SearchChip.Format -> "format: ${chip.extension}"
    is SearchChip.Folder -> "folder: \"${lexicon.folderLabel(chip.name)}\""
    is SearchChip.TagStatus -> "status: ${if (chip.effectiveTagged()) "tagged" else "untagged"}"
    is SearchChip.Favorite -> if (chip.effectiveFavorite()) "is: fav" else "-is: fav"
    is SearchChip.Size -> "size: ${FilterSheet.fieldText(chip, zone)}"
    is SearchChip.Modified -> "modified: ${FilterSheet.fieldText(chip, zone)}"
    is SearchChip.Taken -> "taken: ${FilterSheet.fieldText(chip, zone)}"
    is SearchChip.TagCount -> "tag count: ${FilterSheet.fieldText(chip, zone)}"
    is SearchChip.FileName -> "file: ${chip.text}"
    is SearchChip.Rating -> "rating: ${chip.rating}"
    is SearchChip.Invalid -> chip.text
}

@Composable
private fun SelectedChipItem(
    chip: SearchChip,
    lexicon: SearchLexicon,
    zone: ZoneId,
    onSetPolarity: (ChipPolarity) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val invalid = chip as? SearchChip.Invalid
    val label = chipDisplayLabel(chip, lexicon, zone)

    val (containerColor, contentColor, icon) = when (chip.polarity) {
        ChipPolarity.Include -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Filled.Check,
        )
        ChipPolarity.Exclude -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Filled.Close,
        )
        ChipPolarity.AnyOf -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            null,
        )
    }

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (invalid != null) MaterialTheme.colorScheme.errorContainer else containerColor,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { menuExpanded = true },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (icon != null && invalid == null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = contentColor,
                    )
                } else if (chip.polarity == ChipPolarity.AnyOf) {
                    Text(
                        text = "~",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = contentColor,
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (invalid != null) MaterialTheme.colorScheme.onErrorContainer else contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 200.dp),
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            if (invalid != null) {
                DropdownMenuItem(text = { Text(invalid.reason) }, onClick = {}, enabled = false)
            } else {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chip_include)) },
                    leadingIcon = { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = {
                        onSetPolarity(ChipPolarity.Include)
                        menuExpanded = false
                    },
                )
                if (chip.withPolarity(ChipPolarity.Exclude) != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chip_exclude)) },
                        leadingIcon = { Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                            onSetPolarity(ChipPolarity.Exclude)
                            menuExpanded = false
                        },
                    )
                }
                if (chip is SearchChip.Tag) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chip_any)) },
                        leadingIcon = { Text("~", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.tertiary) },
                        onClick = {
                            onSetPolarity(ChipPolarity.AnyOf)
                            menuExpanded = false
                        },
                    )
                }
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chip_remove)) },
                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                onClick = {
                    onRemove()
                    menuExpanded = false
                },
            )
        }
    }
}

@Composable
private fun TriStateChip(
    label: String,
    polarity: ChipPolarity?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (containerColor, contentColor, icon) = when (polarity) {
        null -> Triple(
            MaterialTheme.colorScheme.surfaceContainerLow,
            MaterialTheme.colorScheme.onSurface,
            null,
        )
        ChipPolarity.Include -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Filled.Check,
        )
        ChipPolarity.Exclude -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Filled.Close,
        )
        ChipPolarity.AnyOf -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            null,
        )
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        border = if (polarity == null) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = contentColor,
                )
            } else if (polarity == ChipPolarity.AnyOf) {
                Text(
                    text = "~",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = contentColor,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SizePresetChip(
    label: String,
    bounds: ValueBounds,
    active: ValueBounds?,
    onSelect: (ValueBounds?) -> Unit,
) {
    val selected = active == bounds
    FilterChip(
        selected = selected,
        onClick = { onSelect(if (selected) null else bounds) },
        label = { Text(label) },
    )
}

@Composable
private fun DatePresetChip(
    label: String,
    bounds: ValueBounds,
    active: ValueBounds?,
    onSelect: (ValueBounds?) -> Unit,
) {
    val selected = active != null && active.lower != null && active.lower in (bounds.lower!! - 86400000L)..(bounds.lower!! + 86400000L)
    FilterChip(
        selected = selected,
        onClick = { onSelect(if (selected) null else bounds) },
        label = { Text(label) },
    )
}

@Composable
private fun CountPresetChip(
    label: String,
    bounds: ValueBounds,
    active: ValueBounds?,
    onSelect: (ValueBounds?) -> Unit,
) {
    val selected = active == bounds
    FilterChip(
        selected = selected,
        onClick = { onSelect(if (selected) null else bounds) },
        label = { Text(label) },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchQueryChip(
    query: String,
    isPinned: Boolean,
    onClick: () -> Unit,
    onPin: () -> Unit,
    onUnpin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuOpen = true },
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isPinned) {
                    Icon(
                        Icons.Filled.PushPin,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = query,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 240.dp),
                )
            }
        }

        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (isPinned) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.unpin_search)) },
                    leadingIcon = { Icon(Icons.Outlined.PushPin, null) },
                    onClick = {
                        onUnpin()
                        menuOpen = false
                    },
                )
            } else {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.pin_search)) },
                    leadingIcon = { Icon(Icons.Filled.PushPin, null) },
                    onClick = {
                        onPin()
                        menuOpen = false
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete_search)) },
                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                onClick = {
                    onDelete()
                    menuOpen = false
                },
            )
        }
    }
}

@Composable
private fun DateRangePickerDialog(
    onDismiss: () -> Unit,
    onConfirm: (startMillis: Long, endMillis: Long) -> Unit,
) {
    val dateRangePickerState = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = dateRangePickerState.selectedStartDateMillis
                    val end = dateRangePickerState.selectedEndDateMillis ?: start
                    if (start != null && end != null) {
                        onConfirm(start, end)
                    }
                    onDismiss()
                },
                enabled = dateRangePickerState.selectedStartDateMillis != null,
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    ) {
        DateRangePicker(
            state = dateRangePickerState,
            modifier = Modifier.fillMaxWidth().height(480.dp),
        )
    }
}

/** Soft-keyboard backspace deletes this when the draft is empty, which a key callback never sees. */
private const val DRAFT_SENTINEL = "\u200B"

@Composable
internal fun SearchDraftField(
    draft: String,
    onDraft: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit = {},
    focusOnStart: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusOnStart) {
        if (!focusOnStart) return@LaunchedEffect
        focusRequester.requestFocus()
        keyboard?.show()
    }
    val shown = DRAFT_SENTINEL + draft
    var cursor by remember { mutableIntStateOf(shown.length) }
    val safeCursor = cursor.coerceIn(DRAFT_SENTINEL.length, shown.length)
    BasicTextField(
        value = TextFieldValue(shown, TextRange(safeCursor)),
        onValueChange = { next ->
            val raw = next.text
            val stripped = raw.replace(DRAFT_SENTINEL, "")
            cursor = (if (raw.contains(DRAFT_SENTINEL)) next.selection.end else next.selection.end + DRAFT_SENTINEL.length)
                .coerceIn(DRAFT_SENTINEL.length, stripped.length + DRAFT_SENTINEL.length)
            if (!raw.contains(DRAFT_SENTINEL) && stripped == draft) {
                if (draft.isEmpty()) onBackspace()
                return@BasicTextField
            }
            if (stripped != draft) onDraft(stripped)
        },
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .focusRequester(focusRequester)
            .testTag("search-draft")
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Enter, Key.NumPadEnter -> {
                        onEnter()
                        true
                    }
                    Key.Backspace, Key.Delete -> if (draft.isEmpty()) {
                        onBackspace()
                        true
                    } else {
                        false
                    }
                    else -> false
                }
            },
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 16.sp,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onEnter() }, onDone = { onEnter() }),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 8.dp).size(24.dp),
                )
                Box(Modifier.weight(1f).padding(end = 8.dp)) {
                    if (draft.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_field_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 16.sp,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            }
        },
    )
}

@Composable
private fun BoundsField(
    value: String,
    hint: String,
    onText: (String) -> Unit,
) {
    var text by remember { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (!focused) text = value
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onText(it)
        },
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { state ->
                focused = state.isFocused
                if (!state.isFocused) text = value
            },
        singleLine = true,
        placeholder = { Text(hint) },
    )
}
