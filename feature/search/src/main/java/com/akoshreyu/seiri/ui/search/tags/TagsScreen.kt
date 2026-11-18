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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.SeiriMotion
import com.akoshreyu.seiri.ui.gridPlaceholderColor

private val TileShape = RoundedCornerShape(16.dp)
private val FieldShape = RoundedCornerShape(8.dp)
private val ChipShape = RoundedCornerShape(8.dp)
private val Short2 = tween<Float>(durationMillis = SeiriMotion.Short2, easing = SeiriMotion.Standard)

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
    val repository = LocalSeiriGraph.current.repository
    val viewModel: TagsViewModel = viewModel(factory = TagsViewModel.factory(repository))
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val selecting = state.selected.isNotEmpty()
    LaunchedEffect(selecting) { onSelectionActiveChange(selecting) }
    DisposableEffect(onSelectionActiveChange) {
        onDispose { onSelectionActiveChange(false) }
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    TagsContent(
        state = state,
        onQuery = viewModel::setQuery,
        onToggleSort = viewModel::toggleSort,
        onToggle = viewModel::toggle,
        onClear = viewModel::clearSelection,
        onOpen = { key ->
            val query = viewModel.queryFor(key)
            if (query.isNotEmpty()) onOpenSearch(query)
        },
        onSearchSelection = {
            val query = viewModel.selectedQuery()
            if (query.isNotEmpty()) {
                viewModel.clearSelection()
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
    onToggle: (TagKey) -> Unit,
    onClear: () -> Unit,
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
                title = { Text(stringResource(UiR.string.app_display_name)) },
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
            if (selecting) {
                SelectionRow(
                    count = state.selected.size,
                    onSearch = onSearchSelection,
                    onClear = onClear,
                )
            }
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.tiles.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.tags_empty),
                        style = BodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> TagGrid(
                    chips = state.chips,
                    tiles = state.tiles,
                    selected = state.selected,
                    selecting = selecting,
                    onToggle = onToggle,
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
        TextButton(onClick = onToggleSort) {
            AnimatedContent(
                targetState = sort,
                transitionSpec = { fadeIn(Short2) togetherWith fadeOut(Short2) },
                label = "tag-sort",
            ) { mode ->
                Text(
                    text = stringResource(
                        if (mode == TagSort.Count) R.string.tags_sort_count else R.string.tags_sort_name,
                    ),
                    style = LabelMedium,
                )
            }
        }
    }
}

@Composable
private fun SelectionRow(
    count: Int,
    onSearch: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = pluralStringResource(UiR.plurals.selection_count, count, count),
            style = TitleSmall,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClear) {
            Text(stringResource(UiR.string.selection_clear), style = LabelMedium)
        }
        TextButton(onClick = onSearch) {
            Text(stringResource(R.string.tags_search_selected), style = LabelMedium)
        }
    }
}

@Composable
private fun TagGrid(
    chips: List<TagTile>,
    tiles: List<TagTile>,
    selected: Set<TagKey>,
    selecting: Boolean,
    onToggle: (TagKey) -> Unit,
    onOpen: (TagKey) -> Unit,
    bottomContentPadding: Dp,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp + bottomContentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (chips.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    chips.forEach { tag ->
                        FilterChip(
                            selected = tag.key in selected,
                            onClick = { onToggle(tag.key) },
                            label = {
                                Text(
                                    tag.displayName,
                                    style = LabelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 160.dp),
                                )
                            },
                            shape = ChipShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        }
        items(
            count = tiles.size,
            key = { tiles[it].key.let { key -> "${key.category}:${key.name}" } },
            contentType = { "tile" },
        ) { index ->
            val tag = tiles[index]
            TagTileCard(
                tag = tag,
                selected = tag.key in selected,
                onClick = {
                    if (selecting) onToggle(tag.key) else onOpen(tag.key)
                },
                onLongClick = { onToggle(tag.key) },
            )
        }
    }
}

@Composable
private fun TagTileCard(
    tag: TagTile,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val view = LocalView.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.selected = selected }
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onLongClick()
                },
            ),
        shape = TileShape,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Column {
            Box {
                val cover = tag.cover
                if (cover == null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .background(gridPlaceholderColor()),
                    )
                } else {
                    MediaThumbnail(
                        item = cover,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .size(24.dp),
                    )
                }
            }
            Text(
                text = tag.displayName,
                style = TitleSmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 7.dp),
            )
            Text(
                text = TagCategoryLabel(tag.category),
                style = LabelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp),
            )
            Text(
                text = tag.count.toString(),
                style = LabelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun TagCategoryLabel(category: String): String = when (category) {
    TagCategory.CHARACTER -> stringResource(R.string.tag_category_character)
    TagCategory.GENERAL -> stringResource(R.string.tag_category_general)
    TagCategory.RATING -> stringResource(R.string.tag_category_rating)
    else -> category
}
