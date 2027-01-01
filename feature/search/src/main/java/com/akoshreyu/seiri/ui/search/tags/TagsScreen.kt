/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search.tags

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SortByAlpha
import com.akoshreyu.seiri.ui.SeiriLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akoshreyu.seiri.search.R
import com.akoshreyu.seiri.tags.TagCategory
import com.akoshreyu.seiri.tags.search.ChipPolarity
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.SeiriBrandHeader

private val FieldShape = RoundedCornerShape(8.dp)

private val TitleSmall = TextStyle(
    fontSize = 14.sp,
    lineHeight = 20.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = 0.sp,
)
private val LabelMedium = TextStyle(
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = 0.1.sp,
)
private val BodyLarge = TextStyle(
    fontSize = 16.sp,
    lineHeight = 24.sp,
    letterSpacing = 0.sp,
)

@Composable
fun TagsScreen(
    onOpenSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 0.dp,
    onSelectionActiveChange: (Boolean) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val graph = LocalSeiriGraph.current
    val viewModel: TagsViewModel = viewModel(factory = TagsViewModel.factory(graph.repository, graph.preferences))
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val selecting = state.selected.isNotEmpty()
    LaunchedEffect(selecting) { onSelectionActiveChange(selecting) }
    DisposableEffect(onSelectionActiveChange) {
        onDispose { onSelectionActiveChange(false) }
    }
    LifecycleResumeEffect(viewModel) {
        if (state.tiles.isEmpty() && !state.loading && state.query.isEmpty()) {
            viewModel.refresh()
        }
        onPauseOrDispose { }
    }
    TagsContent(
        state = state,
        onQuery = viewModel::setQuery,
        onToggleSort = viewModel::toggleSort,
        onCycle = viewModel::cycle,
        onSetPolarity = viewModel::setPolarity,
        onRemoveSelection = viewModel::removeSelection,
        onClear = viewModel::clearSelection,
        onToggleCategoryCollapsed = viewModel::toggleCategoryCollapsed,
        onOpen = { key ->
            val query = viewModel.queryFor(key)
            if (query.isNotEmpty()) onOpenSearch(query)
        },
        onSearchSelection = {
            val query = viewModel.selectedQuery()
            if (query.isNotEmpty()) {
                // Keep selections so returning back preserves terms!
                onOpenSearch(query)
            }
        },
        modifier = modifier,
        bottomContentPadding = bottomContentPadding,
        onOpenSettings = onOpenSettings,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TagsContent(
    state: TagsUiState,
    onQuery: (String) -> Unit,
    onToggleSort: () -> Unit,
    onCycle: (TagKey) -> Unit,
    onSetPolarity: (TagKey, ChipPolarity) -> Unit,
    onRemoveSelection: (TagKey) -> Unit,
    onClear: () -> Unit,
    onToggleCategoryCollapsed: (String) -> Unit,
    onOpen: (TagKey) -> Unit,
    onSearchSelection: () -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 0.dp,
    onOpenSettings: () -> Unit = {},
) {
    val selecting = state.selected.isNotEmpty()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { SeiriBrandHeader() },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = stringResource(UiR.string.settings),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surface),
        ) {
            FilterRow(
                query = state.query,
                sort = state.sort,
                onQuery = onQuery,
                onToggleSort = onToggleSort,
            )
            // Sticky Active Selection Bar: shown only when tags are selected, stays at top during scrolling
            if (selecting) {
                StickySelectionBar(
                    selected = state.selected,
                    selectedLabels = state.selectedLabels,
                    tiles = state.tiles,
                    onSetPolarity = onSetPolarity,
                    onRemove = onRemoveSelection,
                    onSearch = onSearchSelection,
                    onClear = onClear,
                )
            }
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SeiriLoadingIndicator()
                }
                state.tiles.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.tags_empty),
                        style = BodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> TagGrid(
                    tiles = state.tiles,
                    ratingTiles = state.ratingTiles,
                    artistTiles = state.artistTiles,
                    franchiseTiles = state.franchiseTiles,
                    characterTiles = state.characterTiles,
                    metaTiles = state.metaTiles,
                    generalTiles = state.generalTiles,
                    selected = state.selected,
                    selecting = selecting,
                    collapsedCategories = state.collapsedCategories,
                    showCounts = state.showCounts,
                    groupByCategory = state.groupByCategory,
                    onToggleCategoryCollapsed = onToggleCategoryCollapsed,
                    onCycle = onCycle,
                    onOpen = onOpen,
                    bottomContentPadding = bottomContentPadding,
                )
            }
        }
    }
}

@Composable
private fun FilterRow(
    query: String,
    sort: TagSort,
    onQuery: (String) -> Unit,
    onToggleSort: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            shape = FieldShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    textStyle = BodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    singleLine = true,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.tags_filter_hint),
                                    style = BodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
        }
        IconButton(onClick = onToggleSort) {
            Icon(
                imageVector = if (sort == TagSort.Count) Icons.Outlined.Numbers else Icons.Outlined.SortByAlpha,
                contentDescription = stringResource(
                    if (sort == TagSort.Count) R.string.tags_sort_count else R.string.tags_sort_name,
                ),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun StickySelectionBar(
    selected: Map<TagKey, ChipPolarity>,
    selectedLabels: Map<TagKey, String>,
    tiles: List<TagTile>,
    onSetPolarity: (TagKey, ChipPolarity) -> Unit,
    onRemove: (TagKey) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
) {
    val fallbackLabels = remember(selectedLabels, selected, tiles) {
        if (selectedLabels.size >= selected.size) emptyMap() else tiles.associateBy { it.key }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = pluralStringResource(UiR.plurals.selection_count, selected.size, selected.size),
                    style = TitleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(UiR.string.selection_clear), style = LabelMedium)
                    }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = onSearch) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.tags_search_selected), style = LabelMedium)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                selected.forEach { (key, polarity) ->
                    val displayName = selectedLabels[key] ?: fallbackLabels[key]?.displayName ?: key.name
                    SelectedChipWithMenu(
                        key = key,
                        displayName = displayName,
                        polarity = polarity,
                        onSetPolarity = { p -> onSetPolarity(key, p) },
                        onRemove = { onRemove(key) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedChipWithMenu(
    key: TagKey,
    displayName: String,
    polarity: ChipPolarity,
    onSetPolarity: (ChipPolarity) -> Unit,
    onRemove: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val (containerColor, contentColor, icon) = when (polarity) {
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

    Box {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = containerColor,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { menuExpanded = true },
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
                } else {
                    Text(
                        text = "~",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = contentColor,
                    )
                }
                Text(
                    text = displayName,
                    style = LabelMedium.copy(fontWeight = FontWeight.Medium),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp),
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("Include (AND)") },
                leadingIcon = {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                onClick = {
                    onSetPolarity(ChipPolarity.Include)
                    menuExpanded = false
                },
            )
            DropdownMenuItem(
                text = { Text("Exclude (NOT)") },
                leadingIcon = {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                onClick = {
                    onSetPolarity(ChipPolarity.Exclude)
                    menuExpanded = false
                },
            )
            DropdownMenuItem(
                text = { Text("Any of (OR)") },
                leadingIcon = {
                    Text("~", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.tertiary)
                },
                onClick = {
                    onSetPolarity(ChipPolarity.AnyOf)
                    menuExpanded = false
                },
            )
            DropdownMenuItem(
                text = { Text("Remove") },
                leadingIcon = {
                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                },
                onClick = {
                    onRemove()
                    menuExpanded = false
                },
            )
        }
    }
}

@Composable
private fun CategoryHeader(
    title: String,
    count: Int,
    collapsible: Boolean = false,
    collapsed: Boolean = false,
    onToggleCollapse: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (collapsible) {
                    Modifier.clickable(onClick = onToggleCollapse)
                } else {
                    Modifier
                },
            )
            .padding(top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "$title ($count)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 0.5.sp,
        )
        if (collapsible) {
            IconButton(
                onClick = onToggleCollapse,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = if (collapsed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                    contentDescription = if (collapsed) "Expand" else "Collapse",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun TagGrid(
    tiles: List<TagTile>,
    ratingTiles: List<TagTile>,
    artistTiles: List<TagTile>,
    franchiseTiles: List<TagTile>,
    characterTiles: List<TagTile>,
    metaTiles: List<TagTile>,
    generalTiles: List<TagTile>,
    selected: Map<TagKey, ChipPolarity>,
    selecting: Boolean,
    collapsedCategories: Set<String>,
    showCounts: Boolean,
    groupByCategory: Boolean,
    onToggleCategoryCollapsed: (String) -> Unit,
    onCycle: (TagKey) -> Unit,
    onOpen: (TagKey) -> Unit,
    bottomContentPadding: Dp,
) {
    val hasPreSplit = ratingTiles.isNotEmpty() || artistTiles.isNotEmpty() ||
        franchiseTiles.isNotEmpty() || characterTiles.isNotEmpty() ||
        metaTiles.isNotEmpty() || generalTiles.isNotEmpty()
    val ratingTags = remember(hasPreSplit, ratingTiles, tiles) {
        if (hasPreSplit) ratingTiles else tiles.filter { it.category == TagCategory.RATING }
    }
    val artistTags = remember(hasPreSplit, artistTiles, tiles) {
        if (hasPreSplit) artistTiles else tiles.filter { it.category == TagCategory.ARTIST }
    }
    val franchiseTags = remember(hasPreSplit, franchiseTiles, tiles) {
        if (hasPreSplit) franchiseTiles else tiles.filter { it.category == TagCategory.FRANCHISE }
    }
    val characterTags = remember(hasPreSplit, characterTiles, tiles) {
        if (hasPreSplit) characterTiles else tiles.filter { it.category == TagCategory.CHARACTER }
    }
    val metaTags = remember(hasPreSplit, metaTiles, tiles) {
        if (hasPreSplit) metaTiles else tiles.filter { it.category == TagCategory.META }
    }
    val generalTags = remember(hasPreSplit, generalTiles, tiles) {
        if (hasPreSplit) generalTiles else tiles.filter {
            it.category != TagCategory.RATING &&
                it.category != TagCategory.ARTIST &&
                it.category != TagCategory.FRANCHISE &&
                it.category != TagCategory.CHARACTER &&
                it.category != TagCategory.META
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 130.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp + bottomContentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (!groupByCategory) {
            items(
                count = tiles.size,
                key = { tiles[it].key.let { k -> "${k.category}:${k.name}" } },
                contentType = { "chip" },
            ) { index ->
                val tag = tiles[index]
                TagChipItem(
                    tag = tag,
                    polarity = selected[tag.key],
                    showCount = showCounts,
                    onClick = {
                        if (selecting) onCycle(tag.key) else onOpen(tag.key)
                    },
                    onLongClick = { onCycle(tag.key) },
                )
            }
        } else {
            // 1. Rating Category
            if (ratingTags.isNotEmpty()) {
                val collapsed = TagCategory.RATING in collapsedCategories
                item(span = { GridItemSpan(maxLineSpan) }, key = "header_rating") {
                    CategoryHeader(
                        title = "RATING",
                        count = ratingTags.size,
                        collapsible = true,
                        collapsed = collapsed,
                        onToggleCollapse = { onToggleCategoryCollapsed(TagCategory.RATING) },
                    )
                }
                if (!collapsed) {
                    items(
                        count = ratingTags.size,
                        key = { ratingTags[it].key.let { k -> "${k.category}:${k.name}" } },
                        contentType = { "chip" },
                    ) { index ->
                        val tag = ratingTags[index]
                        TagChipItem(
                            tag = tag,
                            polarity = selected[tag.key],
                            showCount = showCounts,
                            onClick = {
                                if (selecting) onCycle(tag.key) else onOpen(tag.key)
                            },
                            onLongClick = { onCycle(tag.key) },
                        )
                    }
                }
            }

            // 2. Artist Category
            if (artistTags.isNotEmpty()) {
                val collapsed = TagCategory.ARTIST in collapsedCategories
                item(span = { GridItemSpan(maxLineSpan) }, key = "header_artist") {
                    CategoryHeader(
                        title = "ARTISTS",
                        count = artistTags.size,
                        collapsible = true,
                        collapsed = collapsed,
                        onToggleCollapse = { onToggleCategoryCollapsed(TagCategory.ARTIST) },
                    )
                }
                if (!collapsed) {
                    items(
                        count = artistTags.size,
                        key = { artistTags[it].key.let { k -> "${k.category}:${k.name}" } },
                        contentType = { "chip" },
                    ) { index ->
                        val tag = artistTags[index]
                        TagChipItem(
                            tag = tag,
                            polarity = selected[tag.key],
                            showCount = showCounts,
                            onClick = {
                                if (selecting) onCycle(tag.key) else onOpen(tag.key)
                            },
                            onLongClick = { onCycle(tag.key) },
                        )
                    }
                }
            }

            // 3. Franchise Category
            if (franchiseTags.isNotEmpty()) {
                val collapsed = TagCategory.FRANCHISE in collapsedCategories
                item(span = { GridItemSpan(maxLineSpan) }, key = "header_franchise") {
                    CategoryHeader(
                        title = "FRANCHISE",
                        count = franchiseTags.size,
                        collapsible = true,
                        collapsed = collapsed,
                        onToggleCollapse = { onToggleCategoryCollapsed(TagCategory.FRANCHISE) },
                    )
                }
                if (!collapsed) {
                    items(
                        count = franchiseTags.size,
                        key = { franchiseTags[it].key.let { k -> "${k.category}:${k.name}" } },
                        contentType = { "chip" },
                    ) { index ->
                        val tag = franchiseTags[index]
                        TagChipItem(
                            tag = tag,
                            polarity = selected[tag.key],
                            showCount = showCounts,
                            onClick = {
                                if (selecting) onCycle(tag.key) else onOpen(tag.key)
                            },
                            onLongClick = { onCycle(tag.key) },
                        )
                    }
                }
            }

            // 4. Characters Category
            if (characterTags.isNotEmpty()) {
                val collapsed = TagCategory.CHARACTER in collapsedCategories
                item(span = { GridItemSpan(maxLineSpan) }, key = "header_characters") {
                    CategoryHeader(
                        title = "CHARACTERS",
                        count = characterTags.size,
                        collapsible = true,
                        collapsed = collapsed,
                        onToggleCollapse = { onToggleCategoryCollapsed(TagCategory.CHARACTER) },
                    )
                }
                if (!collapsed) {
                    items(
                        count = characterTags.size,
                        key = { characterTags[it].key.let { k -> "${k.category}:${k.name}" } },
                        contentType = { "chip" },
                    ) { index ->
                        val tag = characterTags[index]
                        TagChipItem(
                            tag = tag,
                            polarity = selected[tag.key],
                            showCount = showCounts,
                            onClick = {
                                if (selecting) onCycle(tag.key) else onOpen(tag.key)
                            },
                            onLongClick = { onCycle(tag.key) },
                        )
                    }
                }
            }

            // 5. Meta Category
            if (metaTags.isNotEmpty()) {
                val collapsed = TagCategory.META in collapsedCategories
                item(span = { GridItemSpan(maxLineSpan) }, key = "header_meta") {
                    CategoryHeader(
                        title = "META",
                        count = metaTags.size,
                        collapsible = true,
                        collapsed = collapsed,
                        onToggleCollapse = { onToggleCategoryCollapsed(TagCategory.META) },
                    )
                }
                if (!collapsed) {
                    items(
                        count = metaTags.size,
                        key = { metaTags[it].key.let { k -> "${k.category}:${k.name}" } },
                        contentType = { "chip" },
                    ) { index ->
                        val tag = metaTags[index]
                        TagChipItem(
                            tag = tag,
                            polarity = selected[tag.key],
                            showCount = showCounts,
                            onClick = {
                                if (selecting) onCycle(tag.key) else onOpen(tag.key)
                            },
                            onLongClick = { onCycle(tag.key) },
                        )
                    }
                }
            }

            // 6. General Tags Category
            if (generalTags.isNotEmpty()) {
                val collapsed = TagCategory.GENERAL in collapsedCategories
                item(span = { GridItemSpan(maxLineSpan) }, key = "header_general") {
                    CategoryHeader(
                        title = "TAGS",
                        count = generalTags.size,
                        collapsible = true,
                        collapsed = collapsed,
                        onToggleCollapse = { onToggleCategoryCollapsed(TagCategory.GENERAL) },
                    )
                }
                if (!collapsed) {
                    items(
                        count = generalTags.size,
                        key = { generalTags[it].key.let { k -> "${k.category}:${k.name}" } },
                        contentType = { "chip" },
                    ) { index ->
                        val tag = generalTags[index]
                        TagChipItem(
                            tag = tag,
                            polarity = selected[tag.key],
                            showCount = showCounts,
                            onClick = {
                                if (selecting) onCycle(tag.key) else onOpen(tag.key)
                            },
                            onLongClick = { onCycle(tag.key) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TagChipItem(
    tag: TagTile,
    polarity: ChipPolarity?,
    showCount: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val isSelected = polarity != null
    val (containerColor, contentColor, icon) = when (polarity) {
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
        null -> Triple(
            MaterialTheme.colorScheme.surfaceContainerLow,
            MaterialTheme.colorScheme.onSurface,
            null,
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .semantics { this.selected = isSelected }
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onLongClick()
                },
            ),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier
                            .size(16.dp)
                            .padding(end = 4.dp),
                    )
                } else if (polarity == ChipPolarity.AnyOf) {
                    Text(
                        text = "~ ",
                        fontWeight = FontWeight.Bold,
                        color = contentColor,
                        fontSize = 14.sp,
                    )
                }
                Text(
                    text = tag.displayName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showCount) {
                Spacer(Modifier.size(4.dp))
                Text(
                    text = tag.count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
