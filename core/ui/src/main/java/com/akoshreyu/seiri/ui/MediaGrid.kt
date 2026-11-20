/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.LabelOff
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.TagBadge
import kotlinx.coroutines.flow.first

/** Square thumbnail used by the album grid and the search grid. */
@Composable
fun MediaGridCell(
    item: MediaItem,
    onClick: () -> Unit,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit,
    badge: TagBadge? = TagBadge(item.tagCount, item.hasSidecar),
    showTags: Boolean = true,
    showUntaggedStatus: Boolean = false,
    showCountBadge: Boolean = false,
    selected: Boolean = false,
    selectionActive: Boolean = false,
    square: Boolean = true,
    clicksEnabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    val description = if (item.isVideo) {
        stringResource(R.string.cd_video_item, item.displayName, formatDuration(item.durationMillis))
    } else {
        stringResource(R.string.cd_photo_item, item.displayName)
    }
    val view = LocalView.current
    val gestures = if (onLongClick == null) {
        Modifier.clickable(enabled = clicksEnabled, onClick = onClick)
    } else {
        Modifier.combinedClickable(
            enabled = clicksEnabled,
            onClick = onClick,
            onLongClick = {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onLongClick()
            },
        )
    }
    val corner = if (selected) GridZoomMotion.SELECTED_CORNER_DP.dp else 0.dp
    val inset = if (selected) GridZoomMotion.SELECTED_INSET_DP.dp else 0.dp
    Box(
        modifier = Modifier
            .then(if (square) Modifier.aspectRatio(1f) else Modifier.fillMaxSize())
            .semantics { contentDescription = description }
            .then(gestures),
    ) {
        thumbnail(
            item,
            Modifier
                .fillMaxSize()
                .padding(inset)
                .clip(RoundedCornerShape(corner)),
        )
        if (selectionActive) {
            SelectionMark(
                selected = selected,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(GridZoomMotion.CHECK_INSET_DP.dp),
            )
        }
        val tags = if (showTags) badge ?: TagBadge(item.tagCount, item.hasSidecar) else null
        if (tags != null) {
            if (showUntaggedStatus) {
                StatusBadge(
                    icon = if (tags.hasSidecar) Icons.AutoMirrored.Filled.Label else Icons.AutoMirrored.Filled.LabelOff,
                    description = stringResource(if (tags.hasSidecar) R.string.cd_tagged else R.string.cd_untagged),
                    modifier = Modifier
                        .align(if (selectionActive) Alignment.TopEnd else Alignment.TopStart)
                        .padding(4.dp),
                )
            }
            if (showCountBadge && tags.tagCount > 0) {
                CountBadge(
                    text = tags.tagCount.toString(),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp),
                )
            }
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

/**
 * Keeps the grid where it was when [revealItemId] is already on screen.
 * An off-screen id moves the smallest distance that shows that row.
 * A missing page is loaded by walking forward, then the same rule runs once.
 */
@Composable
fun rememberPagingRevealState(
    revealItemId: Long?,
    pages: LazyPagingItems<MediaItem>,
    indexOf: (Int) -> Int = { it },
): LazyGridState {
    val gridState = rememberLazyGridState()
    val gate = remember { RevealGate() }
    val indexOfState = rememberUpdatedState(indexOf)
    LaunchedEffect(revealItemId) {
        val id = revealItemId ?: return@LaunchedEffect
        if (!gate.allow(id)) return@LaunchedEffect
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
            gridState.scrollToItem(indexOfState.value(count - 1).coerceAtLeast(0))
            snapshotFlow { pages.itemCount to pages.loadState.append }.first { (newCount, state) ->
                newCount > count ||
                    pages.itemSnapshotList.any { it?.id == id } ||
                    state is LoadState.Error ||
                    (state is LoadState.NotLoading && state.endOfPaginationReached)
            }
        }
        val index = pages.itemSnapshotList.indexOfFirst { it?.id == id }
        if (index < 0) return@LaunchedEffect
        gridState.revealLoaded(indexOfState.value(index).coerceAtLeast(0))
    }
    return gridState
}

@Composable
fun rememberPagingStaggeredGridRevealState(
    revealItemId: Long?,
    pages: LazyPagingItems<MediaItem>,
    indexOf: (Int) -> Int = { it },
): LazyStaggeredGridState {
    val gridState = rememberLazyStaggeredGridState()
    val gate = remember { RevealGate() }
    val indexOfState = rememberUpdatedState(indexOf)
    LaunchedEffect(revealItemId) {
        val id = revealItemId ?: return@LaunchedEffect
        if (!gate.allow(id)) return@LaunchedEffect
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
            gridState.scrollToItem(indexOfState.value(count - 1).coerceAtLeast(0))
            snapshotFlow { pages.itemCount to pages.loadState.append }.first { (newCount, state) ->
                newCount > count ||
                    pages.itemSnapshotList.any { it?.id == id } ||
                    state is LoadState.Error ||
                    (state is LoadState.NotLoading && state.endOfPaginationReached)
            }
        }
        val index = pages.itemSnapshotList.indexOfFirst { it?.id == id }
        if (index < 0) return@LaunchedEffect
        gridState.revealLoaded(indexOfState.value(index).coerceAtLeast(0))
    }
    return gridState
}

@Composable
fun rememberPagingListRevealState(
    revealItemId: Long?,
    pages: LazyPagingItems<MediaItem>,
    indexOf: (Int) -> Int = { it },
): LazyListState {
    val listState = rememberLazyListState()
    val gate = remember { RevealGate() }
    val indexOfState = rememberUpdatedState(indexOf)
    LaunchedEffect(revealItemId) {
        val id = revealItemId ?: return@LaunchedEffect
        if (!gate.allow(id)) return@LaunchedEffect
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
            listState.scrollToItem(indexOfState.value(count - 1).coerceAtLeast(0))
            snapshotFlow { pages.itemCount to pages.loadState.append }.first { (newCount, state) ->
                newCount > count ||
                    pages.itemSnapshotList.any { it?.id == id } ||
                    state is LoadState.Error ||
                    (state is LoadState.NotLoading && state.endOfPaginationReached)
            }
        }
        val index = pages.itemSnapshotList.indexOfFirst { it?.id == id }
        if (index < 0) return@LaunchedEffect
        listState.revealLoaded(indexOfState.value(index).coerceAtLeast(0))
    }
    return listState
}

private suspend fun LazyGridState.revealLoaded(index: Int) {
    snapshotFlow { layoutInfo.viewportEndOffset to layoutInfo.visibleItemsInfo.size }
        .first { (end, count) -> end > 0 && count > 0 }
    val info = layoutInfo
    val visible = info.visibleItemsInfo
    if (visible.isEmpty() || visible.any { it.index == index }) return
    val first = visible.minOf { it.index }
    val last = visible.maxOf { it.index }
    val rowTop = visible.minOf { it.offset.y }
    val columns = visible.count { it.offset.y == rowTop }.coerceAtLeast(1)
    val stride = visible.first().size.height + info.mainAxisItemSpacing
    when (
        val motion = revealMotion(
            targetIndex = index,
            firstVisibleIndex = first,
            lastVisibleIndex = last,
            columns = columns,
            rowStridePx = stride,
            targetTopPx = null,
            targetBottomPx = null,
            viewportStartPx = info.viewportStartOffset,
            viewportEndPx = info.viewportEndOffset,
        )
    ) {
        RevealMotion.Stay -> Unit
        is RevealMotion.AlignToStart -> scrollToItem(motion.index)
        is RevealMotion.ScrollBy -> if (motion.deltaPx > 0) scroll { scrollBy(motion.deltaPx.toFloat()) }
    }
}

private suspend fun LazyStaggeredGridState.revealLoaded(index: Int) {
    snapshotFlow { layoutInfo.viewportEndOffset to layoutInfo.visibleItemsInfo.size }
        .first { (end, count) -> end > 0 && count > 0 }
    val info = layoutInfo
    val visible = info.visibleItemsInfo
    if (visible.isEmpty() || visible.any { it.index == index }) return
    val first = visible.minOf { it.index }
    val last = visible.maxOf { it.index }
    val stride = (visible.firstOrNull()?.size?.height ?: 200) + 6
    when (
        val motion = revealMotion(
            targetIndex = index,
            firstVisibleIndex = first,
            lastVisibleIndex = last,
            columns = 2,
            rowStridePx = stride,
            targetTopPx = null,
            targetBottomPx = null,
            viewportStartPx = info.viewportStartOffset,
            viewportEndPx = info.viewportEndOffset,
        )
    ) {
        RevealMotion.Stay -> Unit
        is RevealMotion.AlignToStart -> scrollToItem(motion.index)
        is RevealMotion.ScrollBy -> if (motion.deltaPx > 0) scroll { scrollBy(motion.deltaPx.toFloat()) }
    }
}

private suspend fun LazyListState.revealLoaded(index: Int) {
    snapshotFlow { layoutInfo.viewportEndOffset to layoutInfo.visibleItemsInfo.size }
        .first { (end, count) -> end > 0 && count > 0 }
    val info = layoutInfo
    val visible = info.visibleItemsInfo
    if (visible.isEmpty() || visible.any { it.index == index }) return
    val first = visible.minOf { it.index }
    val last = visible.maxOf { it.index }
    val stride = (visible.firstOrNull()?.size ?: 200) + info.mainAxisItemSpacing
    when (
        val motion = revealMotion(
            targetIndex = index,
            firstVisibleIndex = first,
            lastVisibleIndex = last,
            columns = 1,
            rowStridePx = stride,
            targetTopPx = null,
            targetBottomPx = null,
            viewportStartPx = info.viewportStartOffset,
            viewportEndPx = info.viewportEndOffset,
        )
    ) {
        RevealMotion.Stay -> Unit
        is RevealMotion.AlignToStart -> scrollToItem(motion.index)
        is RevealMotion.ScrollBy -> if (motion.deltaPx > 0) scroll { scrollBy(motion.deltaPx.toFloat()) }
    }
}

private fun formatDuration(durationMillis: Long): String {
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
private fun SelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
    val mark = GridZoomMotion.CHECK_DP.dp
    Box(
        modifier
            .size(mark)
            .graphicsLayer { alpha = if (selected) 1f else GridZoomMotion.UNCHECKED_ALPHA },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(Modifier.fillMaxSize().background(Color.White, CircleShape))
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(16.dp),
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(1.5.dp, Color.White, CircleShape),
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

/** Loading tile colour, following the light or dark scheme in use. */
@Composable
fun gridPlaceholderColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
        Color(GridZoomMotion.PLACEHOLDER_NIGHT)
    } else {
        Color(GridZoomMotion.PLACEHOLDER)
    }
