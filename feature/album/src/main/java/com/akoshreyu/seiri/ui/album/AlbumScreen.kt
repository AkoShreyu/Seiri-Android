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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.LabelOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.album.R
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.text
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class AlbumUiState(
    val title: AlbumTitle,
    val loading: Boolean,
    val items: List<MediaItem>,
    val totalSizeBytes: Long,
)

class AlbumViewModel(
    repository: MediaRepository,
    private val albumKey: String,
) : ViewModel() {
    val uiState: StateFlow<AlbumUiState> = repository.library
        .map { library ->
            val items = AlbumSources.items(albumKey, library.items)
            AlbumUiState(
                title = AlbumSources.titleOf(albumKey, library.volumeRoots, library.internalStorageLabel),
                loading = library.loading,
                items = items,
                totalSizeBytes = items.sumOf { it.sizeBytes },
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            AlbumUiState(
                title = AlbumSources.titleOf(
                    albumKey,
                    repository.library.value.volumeRoots,
                    repository.library.value.internalStorageLabel,
                ),
                loading = true,
                items = emptyList(),
                totalSizeBytes = 0L,
            ),
        )

    companion object {
        fun factory(repository: MediaRepository, albumKey: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { AlbumViewModel(repository, albumKey) }
        }
    }
}

internal fun formatDuration(durationMillis: Long): String {
    val totalSeconds = (durationMillis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

@Composable
fun AlbumScreen(
    albumKey: String,
    onBack: () -> Unit,
    onOpenItem: (Int) -> Unit,
) {
    val graph = LocalSeiriGraph.current
    val viewModel: AlbumViewModel = viewModel(
        key = albumKey,
        factory = AlbumViewModel.factory(graph.repository, albumKey),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AlbumContent(state = state, onBack = onBack, onOpenItem = onOpenItem)
}

@Composable
fun AlbumContent(
    state: AlbumUiState,
    onBack: () -> Unit,
    onOpenItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit = { item, itemModifier ->
        MediaThumbnail(item, itemModifier)
    },
) {
    val loadingDescription = stringResource(UiR.string.loading)
    if (state.items.isEmpty()) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = { Text(state.title.text()) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                        }
                    },
                )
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
                thumbnail = thumbnail,
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(100.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(state.items, key = { _, item -> item.id }) { index, item ->
                    ThumbnailCell(
                        item = item,
                        onClick = { onOpenItem(index) },
                        thumbnail = thumbnail,
                    )
                }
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
    thumbnail: @Composable (MediaItem, Modifier) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(188.dp),
    ) {
        thumbnail(cover, Modifier.fillMaxSize())
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                    ),
                ),
        )
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(UiR.string.back),
                tint = Color.White,
            )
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

@Composable
private fun ThumbnailCell(
    item: MediaItem,
    onClick: () -> Unit,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit,
) {
    val description = if (item.isVideo) {
        stringResource(R.string.cd_video_item, item.displayName, formatDuration(item.durationMillis))
    } else {
        stringResource(R.string.cd_photo_item, item.displayName)
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(4.dp))
            .semantics { contentDescription = description }
            .clickable(onClick = onClick),
    ) {
        thumbnail(item, Modifier.fillMaxSize())
        StatusBadge(
            icon = if (item.hasSidecar) Icons.AutoMirrored.Filled.Label else Icons.AutoMirrored.Filled.LabelOff,
            description = stringResource(if (item.hasSidecar) R.string.cd_tagged else R.string.cd_untagged),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp),
        )
        CountBadge(
            text = item.tagCount.toString(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp),
        )
        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = formatDuration(item.durationMillis),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun StatusBadge(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(22.dp)
            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun CountBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp),
    )
}
