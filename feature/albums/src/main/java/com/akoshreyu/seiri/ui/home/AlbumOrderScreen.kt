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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akoshreyu.seiri.albums.R
import com.akoshreyu.seiri.data.AlbumSort
import com.akoshreyu.seiri.data.orderedBy
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.ReorderableListItem

@Composable
fun AlbumOrderScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = LocalSeiriGraph.current
    val viewModel: AlbumsViewModel = viewModel(
        factory = AlbumsViewModel.factory(graph.repository, graph.preferences, graph.bridge),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ordered = state.albums.orderedBy(state.albumSort, state.albumManualOrder)
    var dropdownExpanded by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.album_order_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(UiR.string.back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            item(key = "order-dropdown") {
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = it },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = albumSortLabel(state.albumSort),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.album_order_mode_section)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                    ) {
                        AlbumSort.entries.forEach { sort ->
                            DropdownMenuItem(
                                text = { Text(albumSortLabel(sort)) },
                                leadingIcon = if (state.albumSort == sort) {
                                    { Icon(Icons.Filled.Check, contentDescription = null) }
                                } else null,
                                onClick = {
                                    dropdownExpanded = false
                                    if (sort == AlbumSort.Manual && state.albumManualOrder.isEmpty()) {
                                        viewModel.setAlbumManualOrder(ordered.map { it.path })
                                    }
                                    viewModel.setAlbumSort(sort)
                                },
                            )
                        }
                    }
                }
            }
            item(key = "order-section-header") {
                Column(modifier = Modifier.padding(top = 20.dp, bottom = 8.dp, start = 4.dp, end = 4.dp)) {
                    Text(
                        text = stringResource(R.string.album_order_manual_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Drag the handle on any album to reorder. Moving an album switches to Manual order.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (ordered.isEmpty()) {
                item(key = "order-empty") {
                    Text(
                        text = stringResource(R.string.empty_albums),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                item(key = "order-list-card") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            ordered.forEachIndexed { index, album ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    )
                                }
                                ReorderableListItem(
                                    canMoveUp = index > 0,
                                    canMoveDown = index < ordered.lastIndex,
                                    rowHeight = 60.dp,
                                    onMoveUp = {
                                        val next = ordered.map { it.path }.toMutableList()
                                        val moved = next.removeAt(index)
                                        next.add(index - 1, moved)
                                        viewModel.setAlbumManualOrder(next)
                                        viewModel.setAlbumSort(AlbumSort.Manual)
                                    },
                                    onMoveDown = {
                                        val next = ordered.map { it.path }.toMutableList()
                                        val moved = next.removeAt(index)
                                        next.add(index + 1, moved)
                                        viewModel.setAlbumManualOrder(next)
                                        viewModel.setAlbumSort(AlbumSort.Manual)
                                    },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val cover = album.backdrop ?: album.cover
                                        MediaThumbnail(cover, Modifier.fillMaxSize())
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = pluralStringResource(UiR.plurals.item_count, album.count, album.count),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item(key = "bottom-space") {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
internal fun albumSortLabel(sort: AlbumSort): String = stringResource(
    when (sort) {
        AlbumSort.LastEdited -> R.string.album_sort_last_edited
        AlbumSort.Oldest -> R.string.album_sort_oldest
        AlbumSort.NameAsc -> R.string.album_sort_name_asc
        AlbumSort.NameDesc -> R.string.album_sort_name_desc
        AlbumSort.SizeDesc -> R.string.album_sort_size_desc
        AlbumSort.SizeAsc -> R.string.album_sort_size_asc
        AlbumSort.CountDesc -> R.string.album_sort_count_desc
        AlbumSort.CountAsc -> R.string.album_sort_count_asc
        AlbumSort.Manual -> R.string.album_sort_manual
    },
)
