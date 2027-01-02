/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.akoshreyu.seiri.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akoshreyu.seiri.albums.R
import com.akoshreyu.seiri.data.AlbumSort
import com.akoshreyu.seiri.data.orderedBy
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.R as UiR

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
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "order-mode-title") {
                Text(
                    text = stringResource(R.string.album_order_mode_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            item(key = "order-chips") {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AlbumSort.entries.forEach { sort ->
                        FilterChip(
                            selected = state.albumSort == sort,
                            onClick = {
                                if (sort == AlbumSort.Manual && state.albumManualOrder.isEmpty()) {
                                    viewModel.setAlbumManualOrder(ordered.map { it.path })
                                }
                                viewModel.setAlbumSort(sort)
                            },
                            label = { Text(albumSortLabel(sort)) },
                        )
                    }
                }
            }
            item(key = "order-divider") {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(
                        text = stringResource(R.string.album_order_manual_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.album_order_manual_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
            itemsIndexed(
                items = ordered,
                key = { _, album -> album.path },
                contentType = { _, _ -> "album_order_row" },
            ) { index, album ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp),
                    ) {
                        Text(
                            text = album.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = pluralStringResource(UiR.plurals.item_count, album.count, album.count),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        enabled = index > 0,
                        onClick = {
                            val next = ordered.map { it.path }.toMutableList()
                            val moved = next.removeAt(index)
                            next.add(index - 1, moved)
                            viewModel.setAlbumManualOrder(next)
                            viewModel.setAlbumSort(AlbumSort.Manual)
                        },
                    ) {
                        Icon(
                            Icons.Filled.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.pin_move_up),
                        )
                    }
                    IconButton(
                        enabled = index < ordered.lastIndex,
                        onClick = {
                            val next = ordered.map { it.path }.toMutableList()
                            val moved = next.removeAt(index)
                            next.add(index + 1, moved)
                            viewModel.setAlbumManualOrder(next)
                            viewModel.setAlbumSort(AlbumSort.Manual)
                        },
                    ) {
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.pin_move_down),
                        )
                    }
                }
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
