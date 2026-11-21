/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import com.akoshreyu.seiri.ui.LocalGalleryViewerBridge
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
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
import java.time.ZoneId
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.data.ItemSelection
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.TagBadge
import com.akoshreyu.seiri.search.R
import com.akoshreyu.seiri.tags.search.ChipPolarity
import com.akoshreyu.seiri.tags.search.SearchChip
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.SearchState
import com.akoshreyu.seiri.tags.search.withPolarity
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.ClearSelectionOnBack
import com.akoshreyu.seiri.ui.DeleteConfirmDialog
import com.akoshreyu.seiri.ui.FileActionHost
import com.akoshreyu.seiri.ui.TrashConfirmDialog
import com.akoshreyu.seiri.ui.GridZoomLevel
import com.akoshreyu.seiri.ui.GridZoomMotion
import com.akoshreyu.seiri.ui.gridPlaceholderColor
import com.akoshreyu.seiri.ui.photoDragSelect
import com.akoshreyu.seiri.ui.rememberSquareColumns
import com.akoshreyu.seiri.ui.trashNeedsConfirm
import com.akoshreyu.seiri.ui.MediaGridCell
import com.akoshreyu.seiri.ui.SelectionBar
import com.akoshreyu.seiri.ui.displayedBadge
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.SeiriShare
import com.akoshreyu.seiri.ui.rememberPagingRevealState
import com.akoshreyu.seiri.ui.sharedTransitionKey
import com.akoshreyu.seiri.ui.text

@Composable
fun SearchScreen(
    initialScope: String,
    albumKey: String,
    initialQuery: String,
    initialSort: String,
    revealed: Pair<String, Long>?,
    onBack: () -> Unit,
    onOpenItem: (index: Int, scopeKey: String, query: String, sortKey: String, itemId: Long) -> Unit,
    initialOpenFilters: Boolean = false,
) {
    val graph = LocalSeiriGraph.current
    val repository = graph.repository
    val viewModel: SearchViewModel = viewModel(
        key = "$initialScope:$albumKey:$initialQuery:$initialSort",
        factory = SearchViewModel.factory(repository, albumKey, initialScope, initialQuery, initialSort),
    )
    if (initialOpenFilters) {
        LaunchedEffect(Unit) {
            viewModel.openFilters()
        }
    }
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val scope by viewModel.scopeState.collectAsStateWithLifecycle()
    val sort by viewModel.sortState.collectAsStateWithLifecycle()
    val lexicon by viewModel.lexiconState.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestionState.collectAsStateWithLifecycle()
    val sheetSuggestions by viewModel.sheetSuggestions.collectAsStateWithLifecycle()
    val formats by viewModel.formatState.collectAsStateWithLifecycle()
    val contradictions by viewModel.contradictions.collectAsStateWithLifecycle()
    val count by viewModel.count.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmTrashOpen by remember { mutableStateOf(false) }
    val confirmTrash by graph.preferences.confirmTrash.collectAsStateWithLifecycle(false)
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
    val index by viewModel.index.collectAsStateWithLifecycle()
    val pages = viewModel.pages.collectAsLazyPagingItems()
    val badges by repository.tagBadges.collectAsStateWithLifecycle()
    val blocking = contradictions.firstOrNull()
        ?: editor.chips.filterIsInstance<SearchChip.Invalid>().firstOrNull()?.reason
    val runnable = blocking == null && editor.chips.isNotEmpty()
    val liveKey = SearchScope.revealKey(SearchScope.keyOf(scope), viewModel.canonicalQuery(), SearchSort.keyOf(sort))
    val recentSearches by graph.preferences.searchHistory.collectAsStateWithLifecycle(emptyList())
    val saveHistory by graph.preferences.searchSaveHistory.collectAsStateWithLifecycle(true)
    val showUntagged by graph.preferences.showUntaggedCounts.collectAsStateWithLifecycle(false)
    val showCountBadges by graph.preferences.showTagCountBadges.collectAsStateWithLifecycle(false)

    LaunchedEffect(editor.chips) {
        if (saveHistory && runnable) {
            val q = viewModel.canonicalQuery()
            if (q.isNotBlank()) graph.preferences.addSearchHistory(q)
        }
    }

    SearchContent(
        editor = editor,
        scope = scope,
        sort = sort,
        albumKey = viewModel.albumKey,
        suggestions = suggestions.map { SuggestionRow(it.name, it.category, it.usageCount) },
        count = count,
        blocking = blocking,
        runnable = runnable,
        indexing = index.running,
        showIndexLine = index.showLine,
        indexed = index.indexed,
        indexTotal = index.total,
        pages = pages,
        badges = badges,
        revealItemId = revealed?.takeIf { it.first == liveKey }?.second,
        lexicon = lexicon,
        focusOnStart = initialQuery.isBlank(),
        onBack = onBack,
        onDraft = viewModel::replaceDraft,
        onEnter = viewModel::commitDraft,
        onBackspace = viewModel::backspace,
        onPick = viewModel::pickSuggestion,
        onPolarity = viewModel::setPolarity,
        onRemove = viewModel::removeChip,
        onScope = viewModel::setScope,
        onSort = viewModel::setSort,
        formats = formats,
        sheetSuggestions = sheetSuggestions.map { SuggestionRow(it.name, it.category, it.usageCount) },
        onReplaceChips = viewModel::replaceChips,
        onSheetDraft = viewModel::suggestForSheet,
        onOpenFilters = viewModel::openFilters,
        selection = selection,
        onLongPressItem = viewModel::longPressItem,
        onDrag = viewModel::dragTo,
        onDragEnd = viewModel::endDrag,
        onToggleItem = viewModel::toggleItem,
        onClearSelection = viewModel::clearSelection,
        onSelectUntagged = viewModel::selectUntagged,
        snackbarHostState = snackbarHostState,
        inTrash = scope is SearchScope.Trash,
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
        onOpenItem = { indexInGrid, itemId ->
            onOpenItem(indexInGrid, SearchScope.keyOf(scope), viewModel.canonicalQuery(), SearchSort.keyOf(sort), itemId)
        },
        recentSearches = recentSearches,
        onApplyHistory = viewModel::applyQuery,
        showUntagged = showUntagged,
        showCountBadges = showCountBadges,
    )
}

data class SuggestionRow(val name: String, val category: String, val count: Int)

@OptIn(ExperimentalLayoutApi::class)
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
    revealItemId: Long?,
    lexicon: SearchLexicon = SearchLexicon.EMPTY,
    focusOnStart: Boolean = false,
    onBack: () -> Unit,
    onDraft: (String) -> Unit,
    onEnter: () -> Unit = {},
    onBackspace: () -> Unit,
    onPick: (String, String) -> Unit,
    onPolarity: (Int, ChipPolarity) -> Unit,
    onRemove: (Int) -> Unit,
    onScope: (SearchScope) -> Unit,
    onSort: (SearchSort) -> Unit,
    onOpenItem: (Int, Long) -> Unit,
    formats: List<String> = emptyList(),
    sheetSuggestions: List<SuggestionRow> = emptyList(),
    onReplaceChips: (List<SearchChip>) -> Unit = {},
    onSheetDraft: (String) -> Unit = {},
    onOpenFilters: () -> Unit = {},
    selection: ItemSelection = ItemSelection(),
    onLongPressItem: (Long) -> Unit = {},
    onToggleItem: (Long) -> Unit = {},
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
    var filtersOpen by remember { mutableStateOf(false) }
    val albumScope = albumScopeOf(albumKey)
    ClearSelectionOnBack(selection.active, onClearSelection)
    if (filtersOpen) {
        SearchFilterSheet(
            chips = editor.chips,
            lexicon = lexicon,
            formats = formats,
            suggestions = sheetSuggestions,
            onChips = onReplaceChips,
            onDraft = onSheetDraft,
            onDismiss = { filtersOpen = false },
        )
    }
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
                )
            } else {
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
                        IconButton(
                            onClick = {
                                onOpenFilters()
                                filtersOpen = true
                            },
                            modifier = Modifier.testTag("search-filters"),
                        ) {
                            Icon(Icons.Filled.FilterList, contentDescription = stringResource(R.string.search_filters))
                        }
                        SortMenu(sort, onSort)
                    },
                )
            }
        },
        snackbarHost = { if (snackbarHostState != null) SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (albumScope != null) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = scope is SearchScope.Global,
                            onClick = { onScope(SearchScope.Global) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text(stringResource(R.string.search_everywhere), maxLines = 1) }
                        SegmentedButton(
                            selected = scope !is SearchScope.Global,
                            onClick = { onScope(albumScope) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text(albumScope.title(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                SearchDraftField(
                    draft = editor.draft,
                    onDraft = onDraft,
                    onBackspace = onBackspace,
                    onEnter = onEnter,
                    focusOnStart = focusOnStart,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (editor.chips.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        editor.chips.forEachIndexed { index, chip ->
                            QueryChip(
                                chip = chip,
                                lexicon = lexicon,
                                selected = editor.selected == index,
                                onPolarity = { onPolarity(index, it) },
                                onRemove = { onRemove(index) },
                            )
                        }
                    }
                }
                suggestions.forEach { row ->
                    TextButton(onClick = { onPick(row.name, row.category) }, modifier = Modifier.fillMaxWidth()) {
                        Text("${row.name} · ${row.category} · ${row.count}", modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (showIndexLine) {
                Text(
                    stringResource(R.string.index_progress, FileSize.grouped(indexed), FileSize.grouped(indexTotal)),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (sort.usesRoomIndex && indexing) {
                Text(
                    stringResource(R.string.search_unindexed),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                blocking != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(blocking, style = MaterialTheme.typography.bodyLarge)
                }
                !runnable -> {
                    if (recentSearches.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.recent_searches),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                recentSearches.forEach { query ->
                                    SuggestionChip(
                                        onClick = { onApplyHistory(query) },
                                        label = { Text(query) },
                                    )
                                }
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.search_prompt), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                pages == null -> Unit
                pages.itemCount == 0 && pages.loadState.refresh is LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                pages.itemCount == 0 -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.search_none),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                else -> {
                    val gridState = rememberPagingRevealState(revealItemId, pages)
                    val dayColumns = rememberSquareColumns(GridZoomLevel.Day)
                    var viewportHeight by remember { mutableFloatStateOf(0f) }
                    val order = pages.itemSnapshotList.mapNotNull { it?.id }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(dayColumns.coerceAtLeast(1)),
                        state = gridState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("search-grid")
                            .onSizeChanged { viewportHeight = it.height.toFloat() }
                            .photoDragSelect(
                                itemAt = { position ->
                                    val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                        position.x >= info.offset.x &&
                                            position.x < info.offset.x + info.size.width &&
                                            position.y >= info.offset.y &&
                                            position.y < info.offset.y + info.size.height
                                    } ?: return@photoDragSelect null
                                    pages.itemSnapshotList.getOrNull(hit.index)?.id
                                },
                                viewportHeightPx = { viewportHeight },
                                scrollBy = { gridState.scrollBy(it) },
                                onLongPress = onLongPressItem,
                                onMove = { onDrag(order, it) },
                                onEnd = onDragEnd,
                            ),
                        contentPadding = PaddingValues(0.dp),
                        horizontalArrangement = Arrangement.spacedBy(GridZoomMotion.GUTTER_DP.dp),
                        verticalArrangement = Arrangement.spacedBy(GridZoomMotion.GUTTER_DP.dp),
                    ) {
                        items(
                            count = pages.itemCount,
                            key = pages.itemKey { it.id },
                            contentType = { "cell" },
                        ) { index ->
                            val item = pages[index]
                            if (item == null) {
                                Box(Modifier.aspectRatio(1f).background(gridPlaceholderColor()))
                            } else {
                                val shown = displayedBadge(item, badges[item.id])
                                val bridge = LocalGalleryViewerBridge.current
                                var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                                DisposableEffect(item.id, bridge) {
                                    onDispose {
                                        bridge.removeThumbnailBounds(item.id)
                                    }
                                }
                                MediaGridCell(
                                    item = item,
                                    selectionActive = selection.active,
                                    onClick = {
                                        if (selection.active) {
                                            onToggleItem(item.id)
                                        } else {
                                            bridge.originBounds = coordinates?.takeIf { it.isAttached }?.boundsInRoot() ?: bridge.getThumbnailBounds(item.id)
                                            onOpenItem(index, item.id)
                                        }
                                    },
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
                                    badge = shown,
                                    showTags = shown != null,
                                    showUntaggedStatus = showUntagged,
                                    showCountBadge = showCountBadges,
                                )
                            }
                        }
                    }
                }
            }
        }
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
            .height(48.dp)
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
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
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
private fun QueryChip(
    chip: SearchChip,
    lexicon: SearchLexicon,
    selected: Boolean,
    onPolarity: (ChipPolarity) -> Unit,
    onRemove: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val invalid = chip as? SearchChip.Invalid
    val colors = when (chip.polarity) {
        ChipPolarity.Exclude -> AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        )
        ChipPolarity.AnyOf -> AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        )
        ChipPolarity.Include -> AssistChipDefaults.assistChipColors()
    }
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text(SearchGrammar.label(chip, lexicon, ZoneId.systemDefault())) },
            colors = if (invalid != null) {
                AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            } else {
                colors
            },
            border = if (selected) AssistChipDefaults.assistChipBorder(enabled = true, borderColor = MaterialTheme.colorScheme.secondary) else AssistChipDefaults.assistChipBorder(enabled = true),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (invalid != null) {
                DropdownMenuItem(text = { Text(invalid.reason) }, onClick = {}, enabled = false)
            } else {
                DropdownMenuItem(text = { Text(stringResource(R.string.chip_include)) }, onClick = { open = false; onPolarity(ChipPolarity.Include) })
                if (chip.withPolarity(ChipPolarity.Exclude) != null) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.chip_exclude)) }, onClick = { open = false; onPolarity(ChipPolarity.Exclude) })
                }
                if (chip is SearchChip.Tag) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.chip_any)) }, onClick = { open = false; onPolarity(ChipPolarity.AnyOf) })
                }
            }
            DropdownMenuItem(text = { Text(stringResource(R.string.chip_remove)) }, onClick = { open = false; onRemove() })
        }
    }
}

@Composable
private fun SortMenu(sort: SearchSort, onSort: (SearchSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text(sortLabel(sort)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SearchSort.entries.forEach { entry ->
                DropdownMenuItem(
                    text = { Text(sortLabel(entry)) },
                    onClick = {
                        open = false
                        onSort(entry)
                    },
                )
            }
        }
    }
}

@Composable
private fun sortLabel(sort: SearchSort): String = when (sort) {
    SearchSort.Newest -> stringResource(R.string.sort_newest)
    SearchSort.Oldest -> stringResource(R.string.sort_oldest)
    SearchSort.Name -> stringResource(R.string.sort_name)
    SearchSort.Size -> stringResource(R.string.sort_size)
    SearchSort.TagCount -> stringResource(R.string.sort_tag_count)
    SearchSort.Rating -> stringResource(R.string.sort_rating)
}

@Composable
private fun SearchScope.title(): String = when (this) {
    SearchScope.Global -> stringResource(R.string.search_everywhere)
    SearchScope.All -> AlbumTitle.All.text()
    SearchScope.Favorites -> AlbumTitle.Favorites.text()
    SearchScope.Trash -> AlbumTitle.Trash.text()
    is SearchScope.Folder -> AlbumTitle.Folder(path.substringAfterLast('/')).text()
}

private fun albumScopeOf(albumKey: String): SearchScope? =
    albumKey.takeIf { it.isNotEmpty() }?.let { SearchScope.fromKey(it) }.takeIf { it !is SearchScope.Global }
