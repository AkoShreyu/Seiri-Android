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
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.akoshreyu.seiri.album.R
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.data.LibraryBrowse
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.TagBadge
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.SeiriShare
import com.akoshreyu.seiri.ui.sharedTransitionKey
import com.akoshreyu.seiri.ui.text
import kotlinx.coroutines.flow.first
import androidx.paging.cachedIn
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

data class AlbumHeaderState(
    val title: AlbumTitle,
    val loading: Boolean,
    val fileCount: Int,
    val totalSizeBytes: Long,
    val cover: MediaItem?,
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
            AlbumHeaderState(title, browse.loading, 0, 0L, null)
        } else {
            AlbumHeaderState(title, loading = false, album.count, album.totalSizeBytes, album.cover)
        }
    }
}

class AlbumViewModel(
    repository: MediaRepository,
    private val albumKey: String,
) : ViewModel() {
    val header: StateFlow<AlbumHeaderState> = repository.browse
        .map { albumHeader(albumKey, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), albumHeader(albumKey, repository.browse.value))

    val pages = repository.albumPages(albumKey).cachedIn(viewModelScope)

    val badges: StateFlow<Map<Long, TagBadge>> = repository.tagBadges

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
    revealItemId: Long? = null,
) {
    val graph = LocalSeiriGraph.current
    val viewModel: AlbumViewModel = viewModel(
        key = albumKey,
        factory = AlbumViewModel.factory(graph.repository, albumKey),
    )
    val header by viewModel.header.collectAsStateWithLifecycle()
    val pages = viewModel.pages.collectAsLazyPagingItems()
    val badges by viewModel.badges.collectAsStateWithLifecycle()
    AlbumBrowseContent(
        albumKey = albumKey,
        header = header,
        pages = pages,
        badges = badges,
        revealItemId = revealItemId,
        onBack = onBack,
        onOpenItem = onOpenItem,
    )
}

@Composable
private fun AlbumBrowseContent(
    albumKey: String,
    header: AlbumHeaderState,
    pages: androidx.paging.compose.LazyPagingItems<MediaItem>,
    badges: Map<Long, TagBadge>,
    revealItemId: Long?,
    onBack: () -> Unit,
    onOpenItem: (Int) -> Unit,
) {
    val cover = header.cover
    val waiting = header.loading && header.fileCount == 0 && pages.itemCount == 0
    val empty = !waiting && header.fileCount == 0 && pages.itemCount == 0 && pages.loadState.refresh !is LoadState.Loading
    if (cover == null && pages.itemCount == 0 && (waiting || empty || pages.loadState.refresh is LoadState.Loading)) {
        val loadingDescription = stringResource(UiR.string.loading)
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            Column(Modifier.fillMaxSize().padding(innerPadding)) {
                TopAppBar(
                    title = { Text(header.title.text()) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                        }
                    },
                )
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
        }
        return
    }
    val countLabel = pluralStringResource(UiR.plurals.item_count, header.fileCount.coerceAtLeast(pages.itemCount), header.fileCount.coerceAtLeast(pages.itemCount))
    val summary = stringResource(R.string.album_summary, FileSize.format(header.totalSizeBytes), countLabel)
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (cover != null) {
                AlbumHeader(
                    title = header.title.text(),
                    summary = summary,
                    cover = cover,
                    onBack = onBack,
                    thumbnail = { item, itemModifier -> MediaThumbnail(item, itemModifier) },
                    shareKey = SeiriShare.album(albumKey),
                )
            } else {
                TopAppBar(
                    title = { Text(header.title.text()) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                        }
                    },
                )
            }
            if (pages.itemCount == 0 && pages.loadState.refresh is LoadState.Loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val gridState = rememberRevealGridState(revealItemId, pages)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(100.dp),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(
                        count = pages.itemCount,
                        key = pages.itemKey { it.id },
                    ) { index ->
                        val item = pages[index]
                        if (item == null) {
                            Box(
                                Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                        } else {
                            val badge = badges[item.id]
                            ThumbnailCell(
                                item = item,
                                onClick = { onOpenItem(index) },
                                thumbnail = { thumb, itemModifier ->
                                    MediaThumbnail(
                                        thumb,
                                        itemModifier.sharedTransitionKey(SeiriShare.media(thumb.id)),
                                    )
                                },
                                badge = badge,
                                showTags = badge != null,
                            )
                        }
                    }
                }
            }
        }
    }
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
                shareKey = null,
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
                        thumbnail = { thumb, itemModifier ->
                            thumbnail(thumb, itemModifier.sharedTransitionKey(SeiriShare.media(thumb.id)))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberRevealGridState(
    revealItemId: Long?,
    pages: androidx.paging.compose.LazyPagingItems<MediaItem>,
): LazyGridState {
    val gridState = rememberLazyGridState()
    var consumed by remember { mutableStateOf<Long?>(null) }
    val reveal = revealItemId
    val index = if (reveal != null && consumed != reveal) {
        pages.itemSnapshotList.indexOfFirst { it?.id == reveal }.takeIf { it >= 0 }
    } else {
        null
    }
    if (index != null) gridState.requestScrollToItem(index)
    SideEffect {
        if (index != null && reveal != null) consumed = reveal
    }
    LaunchedEffect(reveal) {
        val id = reveal ?: return@LaunchedEffect
        var steps = 0
        while (steps++ < 200 && pages.itemSnapshotList.none { it?.id == id }) {
            val append = pages.loadState.append
            if (append is LoadState.Error) return@LaunchedEffect
            val count = pages.itemCount
            if (count == 0) {
                snapshotFlow { pages.itemCount to pages.loadState.refresh }.first { (newCount, refresh) ->
                    newCount > 0 || refresh is LoadState.Error
                }
                continue
            }
            if (append is LoadState.NotLoading && append.endOfPaginationReached) return@LaunchedEffect
            gridState.scrollToItem(count - 1)
            snapshotFlow { pages.itemCount to pages.loadState.append }.first { (newCount, state) ->
                newCount > count ||
                    pages.itemSnapshotList.any { it?.id == id } ||
                    state is LoadState.Error ||
                    (state is LoadState.NotLoading && state.endOfPaginationReached)
            }
        }
    }
    return gridState
}

@Composable
private fun AlbumHeader(
    title: String,
    summary: String,
    cover: MediaItem,
    onBack: () -> Unit,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit,
    shareKey: String? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(188.dp),
    ) {
        thumbnail(cover, Modifier.fillMaxSize().sharedTransitionKey(shareKey))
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
    badge: TagBadge? = TagBadge(item.tagCount, item.hasSidecar),
    showTags: Boolean = true,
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
        val tags = if (showTags) badge ?: TagBadge(item.tagCount, item.hasSidecar) else null
        if (tags != null) {
            StatusBadge(
                icon = if (tags.hasSidecar) Icons.AutoMirrored.Filled.Label else Icons.AutoMirrored.Filled.LabelOff,
                description = stringResource(if (tags.hasSidecar) R.string.cd_tagged else R.string.cd_untagged),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp),
            )
            CountBadge(
                text = tags.tagCount.toString(),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp),
            )
        }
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
