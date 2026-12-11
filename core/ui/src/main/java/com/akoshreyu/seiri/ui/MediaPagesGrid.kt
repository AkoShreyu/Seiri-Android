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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.akoshreyu.seiri.data.ItemSelection
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.TagBadge
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.ui.justified.comfortableAspect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

private data class ActiveGridSnapshot(
    val anchorMediaIndex: Int,
    val anchorViewportY: Float,
    val visibleMediaIndices: List<Int>,
    val scrollY: Float,
)

@Composable
fun MediaPagesGrid(
    pages: LazyPagingItems<MediaItem>,
    badges: Map<Long, TagBadge>,
    selection: ItemSelection,
    revealItemId: Long? = null,
    scrubTimes: LongArray = LongArray(0),
    level: GridZoomLevel = GridZoomLevel.Day,
    fixedColumns: Int? = null,
    onLevel: (GridZoomLevel) -> Unit = {},
    onOpenItem: (Int, Long) -> Unit,
    onToggleItem: (Long) -> Unit,
    onLongPressItem: (Long) -> Unit = {},
    onDrag: (List<Long>, Long) -> Unit = { _, _ -> },
    onDragEnd: () -> Unit = {},
    onSelectSection: (List<Long>) -> Unit = {},
    onSelectSpan: ((Int, Int, SectionGrain) -> Unit)? = null,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 0.dp,
    showUntagged: Boolean = false,
    showCountBadges: Boolean = false,
    gridSpacing: Int = 3,
    zoomedInLayout: String = UserPreferences.ZOOMED_IN_RIVER,
    grouping: AlbumGrouping = AlbumGrouping.Day,
    onGrouping: (AlbumGrouping) -> Unit = {},
    onScrollOffsetChange: (Float) -> Unit = {},
) {
    val view = LocalView.current
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val bridge = LocalGalleryViewerBridge.current
    val graph = LocalSeiriGraph.current
    val widthPx = with(density) { config.screenWidthDp.dp.roundToPx() }
    val heightPx = with(density) { config.screenHeightDp.dp.roundToPx() }
    val mapped = gridLevelForAlbumColumns(fixedColumns, config.smallestScreenWidthDp)
    val shown = mapped ?: level
    val squareColumns = rememberSquareColumns(shown)
    val columns = fixedColumns ?: squareColumns
    var pinchScale by remember { mutableFloatStateOf(1f) }
    var pinchCentroid by remember { mutableStateOf(Offset.Zero) }
    var isPinching by remember { mutableStateOf(false) }
    var multiTouchLock by remember { mutableStateOf(false) }
    var indicatorVisible by remember { mutableStateOf(false) }
    val animatedPinchScale by animateFloatAsState(
        targetValue = if (isPinching) pinchScale else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
        label = "pinchScale",
    )
    var activeGridMode by rememberSaveable { mutableStateOf(shown.toLayoutMode(zoomedInLayout)) }
    var morphAnchorViewportY by remember { mutableFloatStateOf(0f) }
    var morphVisibleIndices by remember { mutableStateOf<List<Int>>(emptyList()) }
    var isMorphing by remember { mutableStateOf(false) }
    var isSettling by remember { mutableStateOf(false) }
    var morphGestureProgress by remember { mutableFloatStateOf(0f) }
    var morphSourceMode by remember { mutableStateOf(GalleryLayoutMode.COMFORTABLE_GRID) }
    var morphDestMode by remember { mutableStateOf<GalleryLayoutMode?>(null) }
    var morphAnchorIndex by remember { mutableIntStateOf(0) }
    var morphSourceScrollY by remember { mutableFloatStateOf(0f) }
    val morphProgress = remember { Animatable(0f) }
    var morphPanOffset by remember { mutableStateOf(Offset.Zero) }
    var morphRubberScale by remember { mutableFloatStateOf(1f) }
    var morphSourceGeometry by remember { mutableStateOf(SectionGeometry.Empty) }
    var morphDestGeometry by remember { mutableStateOf<SectionGeometry?>(null) }
    var skipNextModeScroll by remember { mutableStateOf(false) }
    var isGrabOpening by remember { mutableStateOf(false) }
    var grabbedItem by remember { mutableStateOf<MediaItem?>(null) }
    var grabbedLocalRect by remember { mutableStateOf<Rect?>(null) }
    var grabbedScale by remember { mutableFloatStateOf(1f) }
    var grabbedCornerDp by remember { mutableFloatStateOf(0f) }
    var gridRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var viewportWidth by remember { mutableFloatStateOf(widthPx.toFloat()) }
    var viewportHeight by remember { mutableFloatStateOf(heightPx.toFloat()) }
    val gapPx = with(density) { gridSpacing.dp.toPx() }
    val zone = remember { java.time.ZoneId.systemDefault() }
    val today = remember(zone) { java.time.LocalDate.now(zone) }
    val headerPx = with(density) { GridHeaderMotion.HEIGHT_DP.dp.toPx() }
    val snapshot = pages.itemSnapshotList
    val pageCount = pages.itemCount
    val listComplete = pages.loadState.append.endOfPaginationReached &&
        pages.loadState.prepend.endOfPaginationReached &&
        pages.loadState.refresh is LoadState.NotLoading
    fun buckets(grain: SectionGrain): List<Long?> {
        if (scrubTimes.size == pageCount && pageCount > 0) {
            return List(pageCount) { index -> timeBucket(scrubTimes[index], grain, zone) }
        }
        return fillBuckets(
            List(pageCount) { index ->
                snapshot.getOrNull(index)?.sortTimeMillis()?.let { timeBucket(it, grain, zone) }
            },
        )
    }
    val hasScrubTimes = scrubTimes.size == pageCount && pageCount > 0
    val daySpans = remember(if (hasScrubTimes) Unit else snapshot, scrubTimes, zone, pageCount) {
        if (hasScrubTimes) {
            sectionSpansFromTimes(scrubTimes, SectionGrain.Day, zone)
        } else {
            sectionSpans(buckets(SectionGrain.Day))
        }
    }
    val monthSpans = remember(if (hasScrubTimes) Unit else snapshot, scrubTimes, zone, pageCount) {
        if (hasScrubTimes) {
            sectionSpansFromTimes(scrubTimes, SectionGrain.Month, zone)
        } else {
            sectionSpans(buckets(SectionGrain.Month))
        }
    }
    fun spansFor(mode: GalleryLayoutMode): List<SectionSpan> = when (grouping) {
        AlbumGrouping.None -> if (pageCount > 0) listOf(SectionSpan(bucket = null, start = 0, endExclusive = pageCount)) else emptyList()
        AlbumGrouping.Month -> monthSpans
        AlbumGrouping.Day -> if (mode == GalleryLayoutMode.COMPACT_GRID) monthSpans else daySpans
    }
    fun spanGrain(mode: GalleryLayoutMode): SectionGrain = when (grouping) {
        AlbumGrouping.Month -> SectionGrain.Month
        AlbumGrouping.None -> SectionGrain.Day
        AlbumGrouping.Day -> if (mode == GalleryLayoutMode.COMPACT_GRID) SectionGrain.Month else SectionGrain.Day
    }
    val spans = spansFor(activeGridMode)
    val headerGrain = if (grouping == AlbumGrouping.Month || shown == GridZoomLevel.Month) SectionGrain.Month else SectionGrain.Day
    val currentMode = activeGridMode
    val isRiver = currentMode == GalleryLayoutMode.RIVER_GRID
    val aspects = remember(snapshot, pageCount) {
        if (pageCount <= 0) return@remember emptyList()
        object : AbstractList<Float>() {
            override val size: Int get() = pageCount
            override fun get(index: Int): Float {
                val item = snapshot.getOrNull(index)
                return if (item == null) 1f else item.comfortableAspect()
            }
        }
    }
    val comfortableGap = with(density) { GridZoomMotion.COMFORTABLE_GUTTER_DP.dp.roundToPx() }
    val zoomedInMode = remember(zoomedInLayout) {
        GridZoomLevel.Comfortable.toLayoutMode(zoomedInLayout)
    }

    fun computeGeometry(mode: GalleryLayoutMode): SectionGeometry {
        if (pageCount <= 0 || viewportWidth <= 0f) return SectionGeometry.Empty
        val modeSpans = spansFor(mode)
        return when (mode) {
            GalleryLayoutMode.COMPACT_GRID -> {
                val colsCompact = fixedColumns ?: 5
                layoutSquareSections(
                    spans = modeSpans,
                    columns = colsCompact.coerceAtLeast(1),
                    cellPx = squareCellSize(viewportWidth, colsCompact, gapPx),
                    gapPx = gapPx,
                    headerPx = headerPx,
                )
            }
            GalleryLayoutMode.COMFORTABLE_GRID -> {
                val colsComfortable = fixedColumns ?: 3
                layoutSquareSections(
                    spans = modeSpans,
                    columns = colsComfortable.coerceAtLeast(1),
                    cellPx = squareCellSize(viewportWidth, colsComfortable, gapPx),
                    gapPx = gapPx,
                    headerPx = headerPx,
                )
            }
            GalleryLayoutMode.MASONRY_GRID -> {
                val colsMasonry = fixedColumns ?: 2
                val masonryGap = with(density) { 6.dp.toPx() }
                layoutMasonrySections(
                    spans = modeSpans,
                    aspects = aspects,
                    columns = colsMasonry.coerceAtLeast(1),
                    viewportWidthPx = viewportWidth,
                    gapPx = masonryGap,
                    headerPx = headerPx,
                )
            }
            GalleryLayoutMode.RIVER_GRID -> {
                layoutComfortableSections(
                    spans = modeSpans,
                    aspects = aspects,
                    widthPx = viewportWidth.toInt().coerceAtLeast(1),
                    gapPx = comfortableGap,
                    headerPx = headerPx,
                    targetRowPx = with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.TARGET_ROW_HEIGHT_DP.dp.roundToPx() },
                    minRowPx = with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.MIN_ROW_HEIGHT_DP.dp.roundToPx() },
                    maxRowPx = with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.MAX_ROW_HEIGHT_DP.dp.roundToPx() },
                    minHorizontalGapPx = with(density) { com.akoshreyu.seiri.ui.justified.ComfortableRows.MIN_HORIZONTAL_GAP_DP.dp.roundToPx() },
                )
            }
        }
    }

    val layoutSignature = remember(
        pageCount,
        scrubTimes,
        daySpans,
        monthSpans,
        viewportWidth,
        gapPx,
        headerPx,
        fixedColumns,
        aspects,
        density,
        zoomedInMode,
        grouping,
    ) { Any() }
    val localGeometries = remember { HashMap<GalleryLayoutMode, Pair<Any, SectionGeometry>>() }
    var bgGeometryTick by remember { mutableIntStateOf(0) }
    val currentLayoutSignature by rememberUpdatedState(layoutSignature)

    fun geometryFor(mode: GalleryLayoutMode): SectionGeometry {
        if (pageCount <= 0 || viewportWidth <= 0f) return SectionGeometry.Empty
        val sig = currentLayoutSignature
        val cached = localGeometries[mode]
        if (cached != null && cached.first === sig) return cached.second
        val computed = computeGeometry(mode)
        if (computed.slots.isNotEmpty()) {
            localGeometries[mode] = sig to computed
        }
        return computed
    }

    LaunchedEffect(currentMode, layoutSignature) {
        if (pageCount <= 0 || viewportWidth <= 0f) return@LaunchedEffect
        val cached = localGeometries[currentMode]
        if (cached != null && cached.first === layoutSignature) return@LaunchedEffect
        val computed = withContext(Dispatchers.Default) {
            computeGeometry(currentMode)
        }
        if (computed.slots.isNotEmpty()) {
            localGeometries[currentMode] = layoutSignature to computed
            bgGeometryTick++
        }
    }

    val geometry = remember(currentMode, layoutSignature, bgGeometryTick) {
        if (pageCount <= 0 || viewportWidth <= 0f) {
            SectionGeometry.Empty
        } else {
            val cached = localGeometries[currentMode]
            if (cached != null && cached.first === layoutSignature) {
                cached.second
            } else if (cached == null || cached.second.cellRects.isEmpty() || pageCount <= 400) {
                computeGeometry(currentMode).also { localGeometries[currentMode] = layoutSignature to it }
            } else {
                cached.second
            }
        }
    }
    val currentShown by rememberUpdatedState(shown)
    val currentOnLevel by rememberUpdatedState(onLevel)
    val currentOnGrouping by rememberUpdatedState(onGrouping)
    val currentOnOpenItem by rememberUpdatedState(onOpenItem)
    val currentGeometry by rememberUpdatedState(geometry)
    val currentActiveGridMode by rememberUpdatedState(activeGridMode)
    val currentZoomedInLayout by rememberUpdatedState(zoomedInLayout)
    val currentItemCount by rememberUpdatedState(pages.itemCount)
    val currentItemSnapshot by rememberUpdatedState(pages.itemSnapshotList)
    val currentSpansFor by rememberUpdatedState(::spansFor)
    val gridState5 = rememberPagingRevealState(
        revealItemId = if (currentMode == GalleryLayoutMode.COMPACT_GRID) revealItemId else null,
        pages = pages,
    ) { media -> geometry.mediaSlot.getOrElse(media) { media } }
    val gridState3 = rememberPagingRevealState(
        revealItemId = if (currentMode == GalleryLayoutMode.COMFORTABLE_GRID) revealItemId else null,
        pages = pages,
    ) { media -> geometry.mediaSlot.getOrElse(media) { media } }
    val staggeredGridState = rememberPagingStaggeredGridRevealState(
        revealItemId = if (currentMode == GalleryLayoutMode.MASONRY_GRID) revealItemId else null,
        pages = pages,
    ) { media -> geometry.mediaSlot.getOrElse(media) { media } }
    val listState = rememberPagingListRevealState(
        revealItemId = if (currentMode == GalleryLayoutMode.RIVER_GRID) revealItemId else null,
        pages = pages,
    ) { media -> geometry.mediaSlot.getOrElse(media) { media } }
    val scope = rememberCoroutineScope()

    fun snapshotActiveGrid(
        mode: GalleryLayoutMode,
        touchPosition: Offset? = null,
    ): ActiveGridSnapshot {
        val geom = geometryFor(mode)
        val fallbackTouch = touchPosition ?: Offset(viewportWidth / 2f, viewportHeight / 2f)

        when (mode) {
            GalleryLayoutMode.COMPACT_GRID -> {
                val visible = gridState5.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) return ActiveGridSnapshot(0, 0f, emptyList(), 0f)
                val first = visible.minBy { it.index }
                val top = geom.slotTops.getOrNull(first.index) ?: 0f
                val scrollY = top - first.offset.y

                val hitInfo = visible.firstOrNull { info ->
                    fallbackTouch.x >= info.offset.x && fallbackTouch.x < info.offset.x + info.size.width &&
                        fallbackTouch.y >= info.offset.y && fallbackTouch.y < info.offset.y + info.size.height
                } ?: visible.minBy { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = fallbackTouch.x - cx
                    val dy = fallbackTouch.y - cy
                    dx * dx + dy * dy
                }

                val anchorSlot = geom.slots.getOrNull(hitInfo.index)
                val anchorMedia = when (anchorSlot) {
                    is GridSlot.Cell -> anchorSlot.mediaIndex
                    is GridSlot.Header -> spansFor(mode).getOrNull(anchorSlot.section)?.start ?: 0
                    is GridSlot.Row -> anchorSlot.media.first
                    null -> 0
                }
                val anchorY = hitInfo.offset.y.toFloat()

                val visibleMedia = visible.mapNotNull { info ->
                    when (val slot = geom.slots.getOrNull(info.index)) {
                        is GridSlot.Cell -> slot.mediaIndex
                        else -> null
                    }
                }

                return ActiveGridSnapshot(anchorMedia, anchorY, visibleMedia, scrollY)
            }
            GalleryLayoutMode.COMFORTABLE_GRID -> {
                val visible = gridState3.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) return ActiveGridSnapshot(0, 0f, emptyList(), 0f)
                val first = visible.minBy { it.index }
                val top = geom.slotTops.getOrNull(first.index) ?: 0f
                val scrollY = top - first.offset.y

                val hitInfo = visible.firstOrNull { info ->
                    fallbackTouch.x >= info.offset.x && fallbackTouch.x < info.offset.x + info.size.width &&
                        fallbackTouch.y >= info.offset.y && fallbackTouch.y < info.offset.y + info.size.height
                } ?: visible.minBy { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = fallbackTouch.x - cx
                    val dy = fallbackTouch.y - cy
                    dx * dx + dy * dy
                }

                val anchorSlot = geom.slots.getOrNull(hitInfo.index)
                val anchorMedia = when (anchorSlot) {
                    is GridSlot.Cell -> anchorSlot.mediaIndex
                    is GridSlot.Header -> spansFor(mode).getOrNull(anchorSlot.section)?.start ?: 0
                    is GridSlot.Row -> anchorSlot.media.first
                    null -> 0
                }
                val anchorY = hitInfo.offset.y.toFloat()

                val visibleMedia = visible.mapNotNull { info ->
                    when (val slot = geom.slots.getOrNull(info.index)) {
                        is GridSlot.Cell -> slot.mediaIndex
                        else -> null
                    }
                }

                return ActiveGridSnapshot(anchorMedia, anchorY, visibleMedia, scrollY)
            }
            GalleryLayoutMode.MASONRY_GRID -> {
                val visible = staggeredGridState.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) return ActiveGridSnapshot(0, 0f, emptyList(), 0f)
                val first = visible.minBy { it.index }
                val top = geom.slotTops.getOrNull(first.index) ?: 0f
                val scrollY = top - first.offset.y

                val hitInfo = visible.firstOrNull { info ->
                    fallbackTouch.x >= info.offset.x && fallbackTouch.x < info.offset.x + info.size.width &&
                        fallbackTouch.y >= info.offset.y && fallbackTouch.y < info.offset.y + info.size.height
                } ?: visible.minBy { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = fallbackTouch.x - cx
                    val dy = fallbackTouch.y - cy
                    dx * dx + dy * dy
                }

                val anchorSlot = geom.slots.getOrNull(hitInfo.index)
                val anchorMedia = when (anchorSlot) {
                    is GridSlot.Cell -> anchorSlot.mediaIndex
                    is GridSlot.Header -> spansFor(mode).getOrNull(anchorSlot.section)?.start ?: 0
                    is GridSlot.Row -> anchorSlot.media.first
                    null -> 0
                }
                val anchorY = hitInfo.offset.y.toFloat()

                val visibleMedia = visible.mapNotNull { info ->
                    when (val slot = geom.slots.getOrNull(info.index)) {
                        is GridSlot.Cell -> slot.mediaIndex
                        else -> null
                    }
                }

                return ActiveGridSnapshot(anchorMedia, anchorY, visibleMedia, scrollY)
            }
            GalleryLayoutMode.RIVER_GRID -> {
                val visible = listState.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) return ActiveGridSnapshot(0, 0f, emptyList(), 0f)
                val first = visible.minBy { it.index }
                val top = geom.slotTops.getOrNull(first.index) ?: 0f
                val scrollY = top - first.offset

                val hitInfo = visible.firstOrNull { info: LazyListItemInfo ->
                    fallbackTouch.y >= info.offset.toFloat() && fallbackTouch.y < (info.offset + info.size).toFloat()
                } ?: visible.minBy { info: LazyListItemInfo ->
                    val cy = info.offset + info.size / 2f
                    kotlin.math.abs(fallbackTouch.y - cy)
                }

                val anchorSlot = geom.slots.getOrNull(hitInfo.index)
                val anchorMedia = when (anchorSlot) {
                    is GridSlot.Row -> {
                        var bestMedia = anchorSlot.media.first
                        var bestDist = Float.MAX_VALUE
                        for (m in anchorSlot.media) {
                            val rect = geom.cellRects.getOrNull(m) ?: continue
                            if (fallbackTouch.x >= rect.left && fallbackTouch.x < rect.right) {
                                bestMedia = m
                                break
                            }
                            val cx = rect.left + rect.width / 2f
                            val dist = kotlin.math.abs(fallbackTouch.x - cx)
                            if (dist < bestDist) {
                                bestDist = dist
                                bestMedia = m
                            }
                        }
                        bestMedia
                    }
                    is GridSlot.Header -> spansFor(mode).getOrNull(anchorSlot.section)?.start ?: 0
                    is GridSlot.Cell -> anchorSlot.mediaIndex
                    null -> 0
                }
                val anchorY = hitInfo.offset.toFloat()

                val visibleMedia = visible.flatMap { info ->
                    when (val slot = geom.slots.getOrNull(info.index)) {
                        is GridSlot.Row -> slot.media.toList()
                        is GridSlot.Cell -> listOf(slot.mediaIndex)
                        else -> emptyList()
                    }
                }

                return ActiveGridSnapshot(anchorMedia, anchorY, visibleMedia, scrollY)
            }
        }
    }

    val currentSnapshotActiveGrid by rememberUpdatedState(::snapshotActiveGrid)

    fun contentScrollY(): Float {
        val mode = activeGridMode
        val first = when (mode) {
            GalleryLayoutMode.COMPACT_GRID -> gridState5.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.let { it.index to it.offset.y.toFloat() }
            GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.let { it.index to it.offset.y.toFloat() }
            GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.let { it.index to it.offset.y.toFloat() }
            GalleryLayoutMode.RIVER_GRID -> listState.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.let { info: LazyListItemInfo -> info.index to info.offset.toFloat() }
        } ?: return 0f
        val top = geometryFor(mode).slotTops.getOrNull(first.first) ?: return 0f
        return top - first.second
    }

    fun hasVisibleSlots(mode: GalleryLayoutMode): Boolean = when (mode) {
        GalleryLayoutMode.COMPACT_GRID -> gridState5.layoutInfo.visibleItemsInfo.isNotEmpty()
        GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.layoutInfo.visibleItemsInfo.isNotEmpty()
        GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.layoutInfo.visibleItemsInfo.isNotEmpty()
        GalleryLayoutMode.RIVER_GRID -> listState.layoutInfo.visibleItemsInfo.isNotEmpty()
    }

    LaunchedEffect(shown, zoomedInLayout) {
        val targetMode = shown.toLayoutMode(zoomedInLayout)
        if (targetMode != activeGridMode) {
            if (skipNextModeScroll) {
                skipNextModeScroll = false
                activeGridMode = targetMode
                return@LaunchedEffect
            }
            val atTop = contentScrollY() <= 1f
            val snapshot = if (atTop) null else snapshotActiveGrid(activeGridMode)
            activeGridMode = targetMode
            if (atTop || snapshot == null || snapshot.visibleMediaIndices.isEmpty()) {
                when (targetMode) {
                    GalleryLayoutMode.COMPACT_GRID -> gridState5.scrollToItem(0, 0)
                    GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.scrollToItem(0, 0)
                    GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.scrollToItem(0, 0)
                    GalleryLayoutMode.RIVER_GRID -> listState.scrollToItem(0, 0)
                }
            } else {
                val anchorMedia = snapshot.anchorMediaIndex
                val targetGeometry = geometryFor(targetMode)
                val anchorDest = targetGeometry.cellRects.getOrNull(anchorMedia)
                val (anchorSlot, targetScrollOffset) = if (anchorDest == null) {
                    targetGeometry.mediaSlot.getOrElse(anchorMedia) { anchorMedia } to scrollOffsetForViewportTop(snapshot.anchorViewportY)
                } else {
                    val maxDestScroll = (targetGeometry.contentHeight - viewportHeight).coerceAtLeast(0f)
                    val destScrollY = (anchorDest.top - snapshot.anchorViewportY).coerceIn(0f, maxDestScroll)
                    slotPositionForScrollY(targetGeometry.slotTops, destScrollY)
                }
                when (targetMode) {
                    GalleryLayoutMode.COMPACT_GRID -> gridState5.scrollToItem(anchorSlot, targetScrollOffset)
                    GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.scrollToItem(anchorSlot, targetScrollOffset)
                    GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.scrollToItem(anchorSlot, targetScrollOffset)
                    GalleryLayoutMode.RIVER_GRID -> listState.scrollToItem(anchorSlot, targetScrollOffset)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { contentScrollY() }
            .distinctUntilChanged()
            .collect { onScrollOffsetChange(it) }
    }

    fun anchorIndex(): Int? = cellAt(
        currentGeometry.cellRects,
        pinchCentroid.x,
        pinchCentroid.y + contentScrollY(),
    )

    fun viewportTopOf(index: Int): Float {
        val rect = currentGeometry.cellRects.getOrNull(index) ?: return 0f
        return rect.top - contentScrollY()
    }

    fun mediaId(index: Int): Long? = pages.peek(index)?.id ?: snapshot.getOrNull(index)?.id

    fun itemAt(position: Offset): Long? {
        val mode = activeGridMode
        val hitIndex = when (mode) {
            GalleryLayoutMode.COMPACT_GRID -> {
                val hit = gridState5.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                    position.x >= info.offset.x &&
                        position.x < info.offset.x + info.size.width &&
                        position.y >= info.offset.y &&
                        position.y < info.offset.y + info.size.height
                } ?: gridState5.layoutInfo.visibleItemsInfo.minByOrNull { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy
                }?.takeIf { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val maxDistSq = (info.size.width * 1.5f) * (info.size.width * 1.5f)
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy <= maxDistSq
                }
                hit?.index
            }
            GalleryLayoutMode.COMFORTABLE_GRID -> {
                val hit = gridState3.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                    position.x >= info.offset.x &&
                        position.x < info.offset.x + info.size.width &&
                        position.y >= info.offset.y &&
                        position.y < info.offset.y + info.size.height
                } ?: gridState3.layoutInfo.visibleItemsInfo.minByOrNull { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy
                }?.takeIf { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val maxDistSq = (info.size.width * 1.5f) * (info.size.width * 1.5f)
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy <= maxDistSq
                }
                hit?.index
            }
            GalleryLayoutMode.MASONRY_GRID -> {
                val hit = staggeredGridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                    position.x >= info.offset.x &&
                        position.x < info.offset.x + info.size.width &&
                        position.y >= info.offset.y &&
                        position.y < info.offset.y + info.size.height
                } ?: staggeredGridState.layoutInfo.visibleItemsInfo.minByOrNull { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy
                }?.takeIf { info ->
                    val cx = info.offset.x + info.size.width / 2f
                    val cy = info.offset.y + info.size.height / 2f
                    val maxDistSq = (info.size.width * 1.5f) * (info.size.width * 1.5f)
                    val dx = position.x - cx
                    val dy = position.y - cy
                    dx * dx + dy * dy <= maxDistSq
                }
                hit?.index
            }
            GalleryLayoutMode.RIVER_GRID -> {
                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info: LazyListItemInfo ->
                    position.y >= info.offset.toFloat() && position.y < (info.offset + info.size).toFloat()
                }
                hit?.index
            }
        }
        val fromSlot = hitIndex?.let { cellMediaAt(currentGeometry.slots, it) }?.let { mediaId(it) }
        if (fromSlot != null) return fromSlot
        val media = cellAt(currentGeometry.cellRects, position.x, position.y + contentScrollY()) ?: return null
        return mediaId(media)
    }

    fun exactHitMediaAt(mode: GalleryLayoutMode, geom: SectionGeometry, position: Offset): Int? {
        return when (mode) {
            GalleryLayoutMode.MASONRY_GRID -> {
                val hit = staggeredGridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                    position.x >= info.offset.x &&
                        position.x < info.offset.x + info.size.width &&
                        position.y >= info.offset.y &&
                        position.y < info.offset.y + info.size.height
                }
                hit?.index?.let { cellMediaAt(geom.slots, it) }
            }
            GalleryLayoutMode.RIVER_GRID -> {
                val hitRow = listState.layoutInfo.visibleItemsInfo.firstOrNull { info: LazyListItemInfo ->
                    position.y >= info.offset.toFloat() && position.y < (info.offset + info.size).toFloat()
                }
                val slot = hitRow?.index?.let { geom.slots.getOrNull(it) } as? GridSlot.Row ?: return null
                for (m in slot.media) {
                    val rect = geom.cellRects.getOrNull(m) ?: continue
                    if (position.x >= rect.left && position.x < rect.right) return m
                }
                null
            }
            GalleryLayoutMode.COMPACT_GRID,
            GalleryLayoutMode.COMFORTABLE_GRID -> null
        }
    }

    fun nearestMediaAt(mode: GalleryLayoutMode, geom: SectionGeometry, position: Offset): Int? {
        return when (mode) {
            GalleryLayoutMode.MASONRY_GRID -> {
                staggeredGridState.layoutInfo.visibleItemsInfo
                    .mapNotNull { info ->
                        val media = cellMediaAt(geom.slots, info.index) ?: return@mapNotNull null
                        val cx = info.offset.x + info.size.width / 2f
                        val cy = info.offset.y + info.size.height / 2f
                        val dx = position.x - cx
                        val dy = position.y - cy
                        media to (dx * dx + dy * dy)
                    }
                    .minByOrNull { it.second }
                    ?.first
            }
            GalleryLayoutMode.RIVER_GRID -> {
                var bestMedia: Int? = null
                var bestDistSq = Float.MAX_VALUE
                for (info in listState.layoutInfo.visibleItemsInfo) {
                    val slot = geom.slots.getOrNull(info.index) as? GridSlot.Row ?: continue
                    val cy = info.offset + info.size / 2f
                    val dy = position.y - cy
                    for (m in slot.media) {
                        val rect = geom.cellRects.getOrNull(m) ?: continue
                        val cx = rect.left + rect.width / 2f
                        val dx = position.x - cx
                        val distSq = dx * dx + dy * dy
                        if (distSq < bestDistSq) {
                            bestDistSq = distSq
                            bestMedia = m
                        }
                    }
                }
                bestMedia
            }
            GalleryLayoutMode.COMPACT_GRID,
            GalleryLayoutMode.COMFORTABLE_GRID -> null
        }
    }

    fun resolveTileBounds(
        mode: GalleryLayoutMode,
        geom: SectionGeometry,
        mediaIndex: Int,
        item: MediaItem,
    ): Pair<Rect, Rect> {
        val rootOrigin = gridRootCoords?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
        val trackedRoot = bridge.getThumbnailBounds(item.id)
        if (trackedRoot != null) {
            val local = Rect(
                left = trackedRoot.left - rootOrigin.x,
                top = trackedRoot.top - rootOrigin.y,
                right = trackedRoot.right - rootOrigin.x,
                bottom = trackedRoot.bottom - rootOrigin.y,
            )
            return local to trackedRoot
        }
        val visibleRect = when (mode) {
            GalleryLayoutMode.MASONRY_GRID -> {
                val slot = geom.mediaSlot.getOrNull(mediaIndex)
                val info = slot?.let { s -> staggeredGridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == s } }
                info?.let {
                    Rect(
                        left = it.offset.x.toFloat(),
                        top = it.offset.y.toFloat(),
                        right = (it.offset.x + it.size.width).toFloat(),
                        bottom = (it.offset.y + it.size.height).toFloat(),
                    )
                }
            }
            GalleryLayoutMode.RIVER_GRID -> {
                val slot = geom.mediaSlot.getOrNull(mediaIndex)
                val rowInfo = slot?.let { s -> listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == s } }
                val cell = geom.cellRects.getOrNull(mediaIndex)
                if (rowInfo != null && cell != null) {
                    Rect(
                        left = cell.left,
                        top = rowInfo.offset.toFloat(),
                        right = cell.right,
                        bottom = rowInfo.offset.toFloat() + cell.height,
                    )
                } else {
                    null
                }
            }
            GalleryLayoutMode.COMPACT_GRID,
            GalleryLayoutMode.COMFORTABLE_GRID -> null
        }
        val fallbackLocal = visibleRect ?: run {
            val cell = geom.cellRects.getOrNull(mediaIndex) ?: GridRect(0f, 0f, viewportWidth / 2f, viewportWidth / 2f)
            val scrollY = contentScrollY()
            val top = cell.top - scrollY
            Rect(cell.left, top, cell.right, top + cell.height)
        }
        val rootRect = Rect(
            left = fallbackLocal.left + rootOrigin.x,
            top = fallbackLocal.top + rootOrigin.y,
            right = fallbackLocal.right + rootOrigin.x,
            bottom = fallbackLocal.bottom + rootOrigin.y,
        )
        return fallbackLocal to rootRect
    }

    fun commitGrabOpen(
        mediaIndex: Int,
        item: MediaItem,
        originRootRect: Rect,
        liveScale: Float,
        cornerDp: Float,
    ) {
        val cx = originRootRect.left + originRootRect.width / 2f
        val cy = originRootRect.top + originRootRect.height / 2f
        val halfW = originRootRect.width * liveScale / 2f
        val halfH = originRootRect.height * liveScale / 2f
        val liveRootRect = Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        bridge.originBounds = originRootRect
        bridge.enterBounds = liveRootRect
        bridge.originCornerDp = cornerDp
        graph.repository.seedItem(item)
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        currentOnOpenItem(mediaIndex, item.id)
        scope.launch {
            withFrameNanos { }
            withFrameNanos { }
            isGrabOpening = false
            grabbedItem = null
            grabbedLocalRect = null
            grabbedScale = 1f
        }
    }

    val dragModifier = Modifier.photoDragSelect(
        itemAt = ::itemAt,
        viewportHeightPx = { viewportHeight },
        scrollBy = { delta ->
            when (activeGridMode) {
                GalleryLayoutMode.COMPACT_GRID -> gridState5.scrollBy(delta)
                GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.scrollBy(delta)
                GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.scrollBy(delta)
                GalleryLayoutMode.RIVER_GRID -> listState.scrollBy(delta)
            }
        },
        onLongPress = onLongPressItem,
        onMove = { id -> onDrag(pages.itemSnapshotList.mapNotNull { it?.id }, id) },
        onEnd = onDragEnd,
        selectionActive = selection.active,
    )

    val gridModifier = modifier
        .onGloballyPositioned { gridRootCoords = it }
        .onSizeChanged {
            viewportWidth = it.width.toFloat()
            viewportHeight = it.height.toFloat()
        }
        .pointerInput(fixedColumns == null) {
            if (fixedColumns != null) return@pointerInput
            awaitEachGesture {
                val downPositions = HashMap<PointerId, Offset>()
                var startSpan = 0f
                var lastSpan = 0f
                var currentZoom = 1f
                var activePinch = false
                var hadMultiTouch = false
                var grabOpeningActive = false
                var grabCommitted = false
                var grabMediaIdx = -1
                var grabItemObj: MediaItem? = null
                var grabRootRectObj: Rect? = null
                var grabCorner = 0f
                var gestureCentroid = Offset.Zero
                var startCentroid = Offset.Zero
                val slop = viewConfiguration.touchSlop
                val maxGivePx = with(density) { GridZoomMotion.PINCH_VERTICAL_GIVE_DP.dp.toPx() }
                var currentSourceMode = activeGridMode
                var currentTargetMode: GalleryLayoutMode? = null
                var activeSourceGeom: SectionGeometry? = null
                var activeDestGeom: SectionGeometry? = null

                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        for (change in event.changes) {
                            if (change.pressed && !change.previousPressed) {
                                downPositions[change.id] = change.position
                            }
                        }
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size < 2) {
                            if (activePinch) break
                            if (pressed.isEmpty()) break
                            if (hadMultiTouch) {
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            startSpan = 0f
                            continue
                        }
                        hadMultiTouch = true
                        multiTouchLock = true
                        val points = pressed.map { it.position.x to it.position.y }
                        val span = pointerSpan(points)
                        gestureCentroid = Offset(
                            pressed.sumOf { it.position.x.toDouble() }.toFloat() / pressed.size,
                            pressed.sumOf { it.position.y.toDouble() }.toFloat() / pressed.size,
                        )
                        if (!activePinch) {
                            event.changes.forEach { it.consume() }
                            if (startSpan == 0f) startSpan = span
                            if (kotlin.math.abs(span - startSpan) >= slop) {
                                currentSourceMode = currentActiveGridMode
                                val sourceGeom = geometryFor(currentSourceMode)
                                if (sourceGeom.cellRects.isEmpty()) {
                                    break
                                }
                                activePinch = true
                                isPinching = true
                                lastSpan = span
                                currentZoom = if (startSpan > 0f) span / startSpan else 1f
                                startCentroid = gestureCentroid
                                val towardLarger = span >= startSpan

                                if (towardLarger && (currentSourceMode == GalleryLayoutMode.MASONRY_GRID || currentSourceMode == GalleryLayoutMode.RIVER_GRID)) {
                                    val p0 = pressed[0]
                                    val p1 = pressed[1]
                                    val d0 = downPositions[p0.id] ?: p0.position
                                    val d1 = downPositions[p1.id] ?: p1.position
                                    val move0 = (p0.position - d0).getDistance()
                                    val move1 = (p1.position - d1).getDistance()
                                    val hit0 = exactHitMediaAt(currentSourceMode, sourceGeom, d0)
                                        ?: exactHitMediaAt(currentSourceMode, sourceGeom, p0.position)
                                    val hit1 = exactHitMediaAt(currentSourceMode, sourceGeom, d1)
                                        ?: exactHitMediaAt(currentSourceMode, sourceGeom, p1.position)
                                    val near0 = if (hit0 == null) nearestMediaAt(currentSourceMode, sourceGeom, p0.position) else null
                                    val near1 = if (hit1 == null) nearestMediaAt(currentSourceMode, sourceGeom, p1.position) else null
                                    val chosenIndex = selectPinchOpenMediaIndex(
                                        firstHit = hit0,
                                        firstMovePx = move0,
                                        secondHit = hit1,
                                        secondMovePx = move1,
                                        fallbackFirstNearest = near0,
                                        fallbackSecondNearest = near1,
                                    )
                                    val chosenItem = chosenIndex?.let { pages.peek(it) ?: snapshot.getOrNull(it) }
                                    if (chosenIndex != null && chosenItem != null) {
                                        val (localRect, rootRect) = resolveTileBounds(currentSourceMode, sourceGeom, chosenIndex, chosenItem)
                                        grabOpeningActive = true
                                        grabMediaIdx = chosenIndex
                                        grabItemObj = chosenItem
                                        grabRootRectObj = rootRect
                                        grabCorner = if (currentSourceMode == GalleryLayoutMode.MASONRY_GRID) 12f else 0f
                                        grabbedItem = chosenItem
                                        grabbedLocalRect = localRect
                                        grabbedCornerDp = grabCorner
                                        grabbedScale = currentZoom.coerceAtLeast(1f)
                                        isGrabOpening = true
                                        if (grabbedScale >= GridZoomMotion.PINCH_GRAB_OPEN_SCALE) {
                                            grabCommitted = true
                                            commitGrabOpen(grabMediaIdx, chosenItem, rootRect, grabbedScale, grabCorner)
                                        }
                                        continue
                                    }
                                }

                                isMorphing = true
                                indicatorVisible = true
                                morphPanOffset = Offset.Zero
                                morphSourceMode = currentSourceMode

                                val targetLevel = gridLevelNeighbour(currentSourceMode.toZoomLevel(), towardLarger)
                                val targetLayout = targetLevel?.toLayoutMode(currentZoomedInLayout)
                                currentTargetMode = targetLayout
                                morphDestMode = targetLayout

                                val snapshot = snapshotActiveGrid(currentSourceMode, gestureCentroid)
                                morphAnchorIndex = snapshot.anchorMediaIndex
                                morphAnchorViewportY = snapshot.anchorViewportY
                                morphVisibleIndices = snapshot.visibleMediaIndices
                                morphSourceScrollY = snapshot.scrollY

                                activeSourceGeom = sourceGeom
                                morphSourceGeometry = activeSourceGeom

                                if (targetLayout != null) {
                                    activeDestGeom = geometryFor(targetLayout)
                                    morphDestGeometry = activeDestGeom
                                    val p = if (towardLarger) {
                                        ((currentZoom - 1f) / 0.5f).coerceIn(0f, 1f)
                                    } else {
                                        ((1f - currentZoom) / 0.4f).coerceIn(0f, 1f)
                                    }
                                    morphGestureProgress = p
                                    morphRubberScale = 1f
                                } else {
                                    activeDestGeom = null
                                    morphDestGeometry = null
                                    morphGestureProgress = 0f
                                    morphRubberScale = gridRubberBand(currentZoom)
                                }
                            }
                        } else if (lastSpan > 0f && span > 0f) {
                            currentZoom *= span / lastSpan
                            lastSpan = span
                            if (grabOpeningActive) {
                                if (!grabCommitted) {
                                    grabbedScale = currentZoom.coerceIn(0.92f, 1.35f)
                                    val itemObj = grabItemObj
                                    val rootRectObj = grabRootRectObj
                                    if (grabbedScale >= GridZoomMotion.PINCH_GRAB_OPEN_SCALE && itemObj != null && rootRectObj != null && grabMediaIdx >= 0) {
                                        grabCommitted = true
                                        commitGrabOpen(grabMediaIdx, itemObj, rootRectObj, grabbedScale, grabCorner)
                                    }
                                }
                            } else {
                                morphPanOffset = Offset(0f, dampPinchVerticalGive(gestureCentroid.y - startCentroid.y, maxGivePx))

                                val towardLarger = currentZoom >= 1f
                                val targetLevel = gridLevelNeighbour(currentSourceMode.toZoomLevel(), towardLarger)
                                val targetLayout = targetLevel?.toLayoutMode(currentZoomedInLayout)

                                if (targetLayout != currentTargetMode) {
                                    currentTargetMode = targetLayout
                                    morphDestMode = targetLayout
                                    if (targetLayout != null) {
                                        activeDestGeom = geometryFor(targetLayout)
                                        morphDestGeometry = activeDestGeom
                                    } else {
                                        activeDestGeom = null
                                        morphDestGeometry = null
                                    }
                                }

                                if (targetLayout != null) {
                                    val p = if (towardLarger) {
                                        ((currentZoom - 1f) / 0.5f).coerceIn(0f, 1f)
                                    } else {
                                        ((1f - currentZoom) / 0.4f).coerceIn(0f, 1f)
                                    }
                                    morphGestureProgress = p
                                    morphRubberScale = 1f
                                } else {
                                    morphGestureProgress = 0f
                                    morphRubberScale = gridRubberBand(currentZoom)
                                }
                            }
                        }
                        event.changes.forEach { it.consume() }
                    }

                    if (activePinch) {
                        isPinching = false
                        if (grabOpeningActive) {
                            if (!grabCommitted) {
                                val itemObj = grabItemObj
                                val rootRectObj = grabRootRectObj
                                if (grabbedScale >= GridZoomMotion.PINCH_GRAB_RELEASE_SCALE && itemObj != null && rootRectObj != null && grabMediaIdx >= 0) {
                                    grabCommitted = true
                                    commitGrabOpen(grabMediaIdx, itemObj, rootRectObj, grabbedScale, grabCorner)
                                } else {
                                    scope.launch {
                                        animate(
                                            initialValue = grabbedScale,
                                            targetValue = 1f,
                                            animationSpec = tween(150, easing = LinearOutSlowInEasing),
                                        ) { value, _ ->
                                            grabbedScale = value
                                        }
                                        isGrabOpening = false
                                        grabbedItem = null
                                        grabbedLocalRect = null
                                        grabbedScale = 1f
                                    }
                                }
                            }
                        } else {
                            val finalScale = currentZoom
                            val targetMode = currentTargetMode
                            val isRubberBanding = targetMode == null
                            val currentP = morphGestureProgress
                            val startPanY = morphPanOffset.y

                            if (isRubberBanding) {
                                scope.launch {
                                    animate(
                                        initialValue = morphRubberScale,
                                        targetValue = 1f,
                                        animationSpec = tween(150, easing = LinearOutSlowInEasing),
                                    ) { value, _ ->
                                        morphRubberScale = value
                                    }
                                    isMorphing = false
                                    morphGestureProgress = 0f
                                    morphPanOffset = Offset.Zero
                                }
                            } else if (currentP >= 0.25f || finalScale > 1.15f || finalScale < 0.85f) {
                                isSettling = true
                                scope.launch {
                                    morphProgress.snapTo(morphGestureProgress)
                                    val spanRemaining = (1f - morphGestureProgress).coerceAtLeast(1e-3f)
                                    morphProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ) {
                                        val settleT = ((value - morphGestureProgress) / spanRemaining).coerceIn(0f, 1f)
                                        morphPanOffset = Offset(0f, startPanY * (1f - settleT))
                                    }
                                    morphPanOffset = Offset.Zero
                                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)

                                    val destGeom = activeDestGeom ?: geometryFor(targetMode)
                                    val anchorDest = destGeom.cellRects.getOrNull(morphAnchorIndex)
                                    val (targetSlot, targetScrollOffset) = if (morphSourceScrollY <= 1f || anchorDest == null) {
                                        0 to 0
                                    } else {
                                        val maxDestScroll = (destGeom.contentHeight - viewportHeight).coerceAtLeast(0f)
                                        val destScrollY = (anchorDest.top - morphAnchorViewportY).coerceIn(0f, maxDestScroll)
                                        slotPositionForScrollY(destGeom.slotTops, destScrollY)
                                    }

                                    skipNextModeScroll = true
                                    activeGridMode = targetMode
                                    currentOnLevel(targetMode.toZoomLevel())
                                    if (targetMode == GalleryLayoutMode.COMPACT_GRID) {
                                        currentOnGrouping(AlbumGrouping.Month)
                                    } else if (grouping == AlbumGrouping.Month && (targetMode == GalleryLayoutMode.COMFORTABLE_GRID || targetMode == GalleryLayoutMode.RIVER_GRID || targetMode == GalleryLayoutMode.MASONRY_GRID)) {
                                        currentOnGrouping(AlbumGrouping.Day)
                                    }

                                    when (targetMode) {
                                        GalleryLayoutMode.COMPACT_GRID -> gridState5.scrollToItem(targetSlot, targetScrollOffset)
                                        GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.scrollToItem(targetSlot, targetScrollOffset)
                                        GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.scrollToItem(targetSlot, targetScrollOffset)
                                        GalleryLayoutMode.RIVER_GRID -> listState.scrollToItem(targetSlot, targetScrollOffset)
                                    }

                                    if (destGeom.slots.isNotEmpty()) {
                                        kotlinx.coroutines.withTimeoutOrNull(180L) {
                                            snapshotFlow { hasVisibleSlots(targetMode) }.first { it }
                                        }
                                    }
                                    withFrameNanos { }
                                    withFrameNanos { }
                                    isSettling = false
                                    isMorphing = false
                                    morphGestureProgress = 0f
                                    morphProgress.snapTo(0f)
                                }
                            } else {
                                isSettling = true
                                scope.launch {
                                    morphProgress.snapTo(morphGestureProgress)
                                    val spanRemaining = morphGestureProgress.coerceAtLeast(1e-3f)
                                    morphProgress.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ) {
                                        val cancelT = ((morphGestureProgress - value) / spanRemaining).coerceIn(0f, 1f)
                                        morphPanOffset = Offset(0f, startPanY * (1f - cancelT))
                                    }
                                    morphPanOffset = Offset.Zero
                                    isSettling = false
                                    isMorphing = false
                                    morphGestureProgress = 0f
                                }
                            }
                            scope.launch {
                                delay(800L)
                                indicatorVisible = false
                            }
                        }

                        // Drain until all fingers lift so releasing one finger first never scrolls the grid.
                        while (currentEvent.changes.any { it.pressed }) {
                            val tail = awaitPointerEvent(PointerEventPass.Initial)
                            tail.changes.forEach { it.consume() }
                        }
                    }
                } finally {
                    multiTouchLock = false
                    isPinching = false
                }
            }
        }

    Box(gridModifier) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = if (isMorphing) 0f else 1f
                },
        ) {
            val waitingForFirstItems = pages.itemCount == 0 &&
                pages.loadState.refresh !is LoadState.Error &&
                (pages.loadState.refresh is LoadState.Loading || !pages.loadState.refresh.endOfPaginationReached)
            if (waitingForFirstItems) {
                if (pages.loadState.refresh is LoadState.Loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                val modeGeom = if (activeGridMode == currentMode) geometry else geometryFor(activeGridMode)
                val modeSpans = spansFor(activeGridMode)
                val scrollEnabled = !multiTouchLock && !isPinching && !isMorphing && !isGrabOpening
                when (activeGridMode) {
                    GalleryLayoutMode.COMPACT_GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(5),
                            state = gridState5,
                            userScrollEnabled = scrollEnabled,
                            modifier = Modifier.fillMaxSize().then(dragModifier),
                            contentPadding = PaddingValues(bottom = bottomContentPadding),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(
                                count = modeGeom.slots.size,
                                key = { slotKey(modeGeom.slots[it]) },
                                span = { index ->
                                    if (modeGeom.slots[index] is GridSlot.Header) {
                                        GridItemSpan(maxLineSpan)
                                    } else {
                                        GridItemSpan(1)
                                    }
                                },
                                contentType = { slotContentType(modeGeom.slots[it]) },
                            ) { index ->
                                when (val slot = modeGeom.slots[index]) {
                                    is GridSlot.Header -> {
                                        val span = modeGeom.spans.getOrNull(slot.section) ?: return@items
                                        SectionHeaderSlot(
                                            span = span,
                                            snapshot = snapshot,
                                            pageCount = pageCount,
                                            listComplete = listComplete,
                                            spanGrain = spanGrain(activeGridMode),
                                            today = today,
                                            grain = headerGrain,
                                            selection = selection,
                                            onSelectSection = onSelectSection,
                                            onSelectSpan = onSelectSpan,
                                        )
                                    }
                                    is GridSlot.Cell -> Box {
                                        PagingCell(
                                            item = pages[slot.mediaIndex],
                                            index = slot.mediaIndex,
                                            badges = badges,
                                            selection = selection,
                                            onOpenItem = onOpenItem,
                                            onToggleItem = onToggleItem,
                                            onLongPressItem = null,
                                            square = true,
                                            showUntagged = showUntagged,
                                            showCountBadges = showCountBadges,
                                        )
                                    }
                                    is GridSlot.Row -> Unit
                                }
                            }
                        }
                    }
                    GalleryLayoutMode.COMFORTABLE_GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            state = gridState3,
                            userScrollEnabled = scrollEnabled,
                            modifier = Modifier.fillMaxSize().then(dragModifier),
                            contentPadding = PaddingValues(bottom = bottomContentPadding),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(
                                count = modeGeom.slots.size,
                                key = { slotKey(modeGeom.slots[it]) },
                                span = { index ->
                                    if (modeGeom.slots[index] is GridSlot.Header) {
                                        GridItemSpan(maxLineSpan)
                                    } else {
                                        GridItemSpan(1)
                                    }
                                },
                                contentType = { slotContentType(modeGeom.slots[it]) },
                            ) { index ->
                                when (val slot = modeGeom.slots[index]) {
                                    is GridSlot.Header -> {
                                        val span = modeGeom.spans.getOrNull(slot.section) ?: return@items
                                        SectionHeaderSlot(
                                            span = span,
                                            snapshot = snapshot,
                                            pageCount = pageCount,
                                            listComplete = listComplete,
                                            spanGrain = spanGrain(activeGridMode),
                                            today = today,
                                            grain = headerGrain,
                                            selection = selection,
                                            onSelectSection = onSelectSection,
                                            onSelectSpan = onSelectSpan,
                                        )
                                    }
                                    is GridSlot.Cell -> Box {
                                        PagingCell(
                                            item = pages[slot.mediaIndex],
                                            index = slot.mediaIndex,
                                            badges = badges,
                                            selection = selection,
                                            onOpenItem = onOpenItem,
                                            onToggleItem = onToggleItem,
                                            onLongPressItem = null,
                                            square = true,
                                            showUntagged = showUntagged,
                                            showCountBadges = showCountBadges,
                                        )
                                    }
                                    is GridSlot.Row -> Unit
                                }
                            }
                        }
                    }
                    GalleryLayoutMode.MASONRY_GRID -> {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(2),
                            state = staggeredGridState,
                            userScrollEnabled = scrollEnabled,
                            modifier = Modifier.fillMaxSize().then(dragModifier),
                            contentPadding = PaddingValues(bottom = bottomContentPadding),
                            verticalItemSpacing = 6.dp,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(
                                count = modeGeom.slots.size,
                                key = { slotKey(modeGeom.slots[it]) },
                                span = { index ->
                                    if (modeGeom.slots[index] is GridSlot.Header) {
                                        StaggeredGridItemSpan.FullLine
                                    } else {
                                        StaggeredGridItemSpan.SingleLane
                                    }
                                },
                                contentType = { slotContentType(modeGeom.slots[it]) },
                            ) { index ->
                                when (val slot = modeGeom.slots[index]) {
                                    is GridSlot.Header -> {
                                        val span = modeGeom.spans.getOrNull(slot.section) ?: return@items
                                        SectionHeaderSlot(
                                            span = span,
                                            snapshot = snapshot,
                                            pageCount = pageCount,
                                            listComplete = listComplete,
                                            spanGrain = spanGrain(activeGridMode),
                                            today = today,
                                            grain = headerGrain,
                                            selection = selection,
                                            onSelectSection = onSelectSection,
                                            onSelectSpan = onSelectSpan,
                                        )
                                    }
                                    is GridSlot.Cell -> {
                                        val mediaItem = pages.peek(slot.mediaIndex)
                                        val aspect = if (mediaItem != null && mediaItem.width > 0 && mediaItem.height > 0) {
                                             (mediaItem.width.toFloat() / mediaItem.height.toFloat()).coerceIn(0.5f, 2.0f)
                                        } else {
                                            1f
                                        }
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(aspect)
                                                .clip(RoundedCornerShape(12.dp)),
                                        ) {
                                            val item = pages[slot.mediaIndex]
                                            PagingCell(
                                                item = item,
                                                index = slot.mediaIndex,
                                                badges = badges,
                                                selection = selection,
                                                onOpenItem = onOpenItem,
                                                onToggleItem = onToggleItem,
                                                onLongPressItem = null,
                                                square = false,
                                                showUntagged = showUntagged,
                                                showCountBadges = showCountBadges,
                                                originCornerDp = 12f,
                                                hidden = isGrabOpening && item != null && item.id == grabbedItem?.id,
                                            )
                                        }
                                    }
                                    is GridSlot.Row -> Unit
                                }
                            }
                        }
                    }
                    GalleryLayoutMode.RIVER_GRID -> {
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = scrollEnabled,
                            modifier = Modifier.fillMaxSize().then(dragModifier),
                            contentPadding = PaddingValues(bottom = bottomContentPadding),
                            verticalArrangement = Arrangement.spacedBy(GridZoomMotion.COMFORTABLE_GUTTER_DP.dp),
                        ) {
                            items(
                                count = modeGeom.slots.size,
                                key = { slotKey(modeGeom.slots[it]) },
                                contentType = { slotContentType(modeGeom.slots[it]) },
                            ) { index ->
                                when (val slot = modeGeom.slots[index]) {
                                    is GridSlot.Header -> {
                                        val span = modeGeom.spans.getOrNull(slot.section) ?: return@items
                                        SectionHeaderSlot(
                                            span = span,
                                            snapshot = snapshot,
                                            pageCount = pageCount,
                                            listComplete = listComplete,
                                            spanGrain = spanGrain(activeGridMode),
                                            today = today,
                                            grain = headerGrain,
                                            selection = selection,
                                            onSelectSection = onSelectSection,
                                            onSelectSpan = onSelectSpan,
                                        )
                                    }
                                    is GridSlot.Row -> Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(with(density) { slot.height.toDp() }),
                                    ) {
                                        for (media in slot.media) {
                                            val rect = modeGeom.cellRects.getOrNull(media) ?: continue
                                            Box(
                                                Modifier
                                                    .offset { IntOffset(rect.left.roundToInt(), 0) }
                                                    .size(
                                                        with(density) { rect.width.toDp() },
                                                        with(density) { rect.height.toDp() },
                                                    ),
                                            ) {
                                                val item = pages[media]
                                                PagingCell(
                                                    item = item,
                                                    index = media,
                                                    badges = badges,
                                                    selection = selection,
                                                    onOpenItem = onOpenItem,
                                                    onToggleItem = onToggleItem,
                                                    onLongPressItem = null,
                                                    square = false,
                                                    showUntagged = showUntagged,
                                                    showCountBadges = showCountBadges,
                                                    originCornerDp = 0f,
                                                    hidden = isGrabOpening && item != null && item.id == grabbedItem?.id,
                                                )
                                            }
                                        }
                                    }
                                    is GridSlot.Cell -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isMorphing) {
            GridMorphOverlay(
                sourceGeometry = morphSourceGeometry,
                destGeometry = morphDestGeometry,
                anchorIndex = morphAnchorIndex,
                sourceScrollY = morphSourceScrollY,
                anchorViewportY = morphAnchorViewportY,
                visibleIndices = morphVisibleIndices,
                progress = { if (isSettling) morphProgress.value else morphGestureProgress },
                panOffset = { morphPanOffset },
                rubberScale = { morphRubberScale },
                viewportWidthPx = viewportWidth,
                viewportHeightPx = viewportHeight,
                count = currentItemCount,
                spans = currentSpansFor(morphSourceMode),
                sourceCornerDp = if (morphSourceMode == GalleryLayoutMode.MASONRY_GRID) 12f else 0f,
                destCornerDp = if (morphDestMode == GalleryLayoutMode.MASONRY_GRID) 12f else 0f,
                headerPx = headerPx,
                headerContent = { secIndex ->
                    val morphSpans = currentSpansFor(morphSourceMode)
                    if (secIndex in morphSpans.indices) {
                        SectionHeaderSlot(
                            span = morphSpans[secIndex],
                            snapshot = currentItemSnapshot,
                            pageCount = pageCount,
                            listComplete = listComplete,
                            spanGrain = spanGrain(morphSourceMode),
                            today = today,
                            grain = headerGrain,
                            selection = selection,
                            onSelectSection = onSelectSection,
                            onSelectSpan = onSelectSpan,
                        )
                    }
                },
                cell = { mediaIndex ->
                    val item = currentItemSnapshot.getOrNull(mediaIndex) ?: pages.peek(mediaIndex)
                    MorphThumbnailCell(
                        item = item,
                    )
                },
            )
        }

        if (isGrabOpening && grabbedItem != null && grabbedLocalRect != null) {
            val localRect = grabbedLocalRect!!
            val scrimAlpha = ((grabbedScale - 1f) / (GridZoomMotion.PINCH_GRAB_OPEN_SCALE - 1f))
                .coerceIn(0f, 1f) * 0.45f
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha)),
            )
            Box(
                Modifier
                    .offset { IntOffset(localRect.left.roundToInt(), localRect.top.roundToInt()) }
                    .size(
                        width = with(density) { localRect.width.toDp() },
                        height = with(density) { localRect.height.toDp() },
                    )
                    .graphicsLayer {
                        scaleX = grabbedScale
                        scaleY = grabbedScale
                        transformOrigin = TransformOrigin.Center
                        if (grabbedCornerDp > 0.5f) {
                            shape = RoundedCornerShape(grabbedCornerDp.dp)
                            clip = true
                        }
                    },
            ) {
                MorphThumbnailCell(item = grabbedItem)
            }
        }

        AnimatedVisibility(
            visible = indicatorVisible,
            enter = fadeIn(spring(stiffness = 380f, dampingRatio = 0.8f)) + scaleIn(initialScale = 0.8f, animationSpec = spring(stiffness = 380f, dampingRatio = 0.8f)),
            exit = fadeOut(spring(stiffness = 380f, dampingRatio = 0.8f)) + scaleOut(targetScale = 0.8f, animationSpec = spring(stiffness = 380f, dampingRatio = 0.8f)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(percent = 50),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 4.dp,
                tonalElevation = 4.dp,
            ) {
                Text(
                    text = (if (isMorphing && morphDestMode != null && (if (isSettling) morphProgress.value else morphGestureProgress) >= 0.5f) morphDestMode!!.label else activeGridMode.label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        val scrubChannel = remember { Channel<Int>(Channel.CONFLATED) }
        LaunchedEffect(scrubChannel, activeGridMode) {
            for (slot in scrubChannel) {
                when (activeGridMode) {
                    GalleryLayoutMode.COMPACT_GRID -> gridState5.scrollToItem(slot)
                    GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.scrollToItem(slot)
                    GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.scrollToItem(slot)
                    GalleryLayoutMode.RIVER_GRID -> listState.scrollToItem(slot)
                }
            }
        }
        AlbumDateChrome(
            geometry = geometryFor(activeGridMode),
            scrollY = { contentScrollY() },
            selectionActive = selection.active,
            scrolling = when (activeGridMode) {
                GalleryLayoutMode.COMPACT_GRID -> gridState5.isScrollInProgress
                GalleryLayoutMode.COMFORTABLE_GRID -> gridState3.isScrollInProgress
                GalleryLayoutMode.MASONRY_GRID -> staggeredGridState.isScrollInProgress
                GalleryLayoutMode.RIVER_GRID -> listState.isScrollInProgress
            },
            viewportHeight = viewportHeight,
            today = today,
            grain = headerGrain,
            scrubTimes = scrubTimes,
            zone = zone,
            onScrub = { media ->
                val activeGeom = geometryFor(activeGridMode)
                if (activeGeom.slots.isNotEmpty()) {
                    val slot = activeGeom.mediaSlot.getOrElse(media) { media }
                        .coerceIn(0, activeGeom.slots.lastIndex)
                    scrubChannel.trySend(slot)
                }
            },
        )
    }
}

private fun slotKey(slot: GridSlot): Any = when (slot) {
    is GridSlot.Header -> "h${slot.section}"
    is GridSlot.Cell -> "c${slot.mediaIndex}"
    is GridSlot.Row -> "r${slot.media.first}"
}

private fun slotContentType(slot: GridSlot): String = when (slot) {
    is GridSlot.Header -> "header"
    is GridSlot.Cell -> "cell"
    is GridSlot.Row -> "row"
}

@Composable
private fun SectionHeaderSlot(
    span: SectionSpan,
    snapshot: List<MediaItem?>,
    pageCount: Int,
    listComplete: Boolean,
    spanGrain: SectionGrain,
    today: java.time.LocalDate,
    grain: SectionGrain,
    selection: ItemSelection,
    onSelectSection: (List<Long>) -> Unit,
    onSelectSpan: ((Int, Int, SectionGrain) -> Unit)?,
) {
    val bucket = span.bucket ?: return
    val ids = sectionSelectionIds(
        start = span.start,
        endExclusive = span.endExclusive,
        pageCount = pageCount,
        listComplete = listComplete,
        snapshotIdAt = { index -> snapshot.getOrNull(index)?.id },
    )
    val proven = ids.isNotEmpty()
    DateSectionHeader(
        title = sectionTitleText(sectionTitle(bucket, grain, today)),
        selectionActive = selection.active,
        checked = proven && ids.all { it in selection.ids },
        onClick = {
            if (proven) {
                onSelectSection(ids)
            } else {
                onSelectSpan?.invoke(span.start, span.endExclusive, spanGrain)
            }
        },
    )
}

@Composable
private fun AlbumDateChrome(
    geometry: SectionGeometry,
    scrollY: () -> Float,
    selectionActive: Boolean,
    scrolling: Boolean,
    viewportHeight: Float,
    today: java.time.LocalDate,
    grain: SectionGrain,
    scrubTimes: LongArray,
    zone: java.time.ZoneId,
    onScrub: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val threshold = with(density) { GridHeaderMotion.PILL_HIDE_DP.dp.toPx() }
    val todayText = stringResource(R.string.date_today)
    val yesterdayText = stringResource(R.string.date_yesterday)
    val labels = remember(geometry.spans, grain, today, todayText, yesterdayText) {
        geometry.spans.map { span ->
            val bucket = span.bucket ?: return@map null
            sectionTitleLabel(sectionTitle(bucket, grain, today), todayText, yesterdayText)
        }
    }
    val pill by remember(geometry.headerTops, scrollY, selectionActive, threshold, labels) {
        derivedStateOf {
            val y = scrollY()
            val section = activeSectionIndex(geometry.headerTops, y)
            val headerY = if (section in geometry.headerTops.indices) geometry.headerTops[section] - y else 0f
            if (section in geometry.headerTops.indices && datePillVisible(headerY, threshold, selectionActive)) labels.getOrNull(section) else null
        }
    }
    var visible by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var bubble by remember { mutableStateOf<String?>(null) }
    val view = LocalView.current
    val totalMedia = maxOf(scrubTimes.size, geometry.cellRects.size)
    LaunchedEffect(scrolling, dragging) {
        if (dragging || scrolling) {
            visible = true
            return@LaunchedEffect
        }
        if (visible) {
            delay(GridHeaderMotion.SCRUBBER_HIDE_MS.toLong())
            visible = false
        }
    }
    fun labelAt(fraction: Float): String? {
        if (totalMedia <= 0) return null
        val media = scrubMediaIndex(fraction, geometry.cellRects.size, scrubTimes.size)
        val time = scrubTimes.getOrNull(media)
        if (time != null) {
            return sectionTitleLabel(
                sectionTitle(timeBucket(time, grain, zone), grain, today),
                todayText,
                yesterdayText,
            )
        }
        val index = geometry.spans.indexOfFirst { media in it.start until it.endExclusive }
        return labels.getOrNull(index)
    }
    fun scrubMedia(fraction: Float): Int = scrubMediaIndex(fraction, geometry.cellRects.size, scrubTimes.size)
    Box(Modifier.fillMaxSize()) {
        val currentPill = pill
        if (currentPill != null) {
            DatePill(
                currentPill,
                Modifier
                    .align(Alignment.TopStart)
                    .padding(GridHeaderMotion.PILL_MARGIN_DP.dp),
            )
        }
        DateScrubber(
            visible = visible,
            dragging = dragging,
            fraction = {
                if (dragging) dragFraction else scrollFraction(scrollY(), geometry.contentHeight, viewportHeight)
            },
            bubble = bubble,
            onDragStart = { fraction ->
                dragging = true
                dragFraction = fraction
                val next = labelAt(fraction)
                if (next != null && next != bubble) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
                bubble = next
                onScrub(scrubMedia(fraction))
            },
            onDrag = { fraction ->
                dragFraction = fraction
                val next = labelAt(fraction)
                if (next != null && next != bubble) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    bubble = next
                }
                onScrub(scrubMedia(fraction))
            },
            onDragEnd = { dragging = false },
        )
    }
}

@Composable
private fun PagingCell(
    item: MediaItem?,
    index: Int,
    badges: Map<Long, TagBadge>,
    selection: ItemSelection,
    onOpenItem: (Int, Long) -> Unit,
    onToggleItem: (Long) -> Unit,
    onLongPressItem: ((Long) -> Unit)? = null,
    square: Boolean,
    clicksEnabled: Boolean = true,
    showUntagged: Boolean = false,
    showCountBadges: Boolean = false,
    originCornerDp: Float = 0f,
    hidden: Boolean = false,
) {
    if (item == null) {
        Box(
            Modifier
                .then(if (square) Modifier.aspectRatio(1f) else Modifier.fillMaxSize())
                .background(gridPlaceholderColor()),
        )
        return
    }
    val badge = badges[item.id]
    val graph = LocalSeiriGraph.current
    val bridge = LocalGalleryViewerBridge.current
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    DisposableEffect(item.id, bridge) {
        onDispose {
            bridge.removeThumbnailBounds(item.id)
        }
    }
    Box(Modifier.graphicsLayer { alpha = if (hidden) 0f else 1f }) {
        MediaGridCell(
            item = item,
            square = square,
            selectionActive = selection.active,
            clicksEnabled = clicksEnabled && !hidden,
            onClick = {
                if (selection.active) {
                    onToggleItem(item.id)
                } else {
                    bridge.originBounds = coordinates?.takeIf { it.isAttached }?.boundsInRoot() ?: bridge.getThumbnailBounds(item.id)
                    bridge.enterBounds = null
                    bridge.originCornerDp = originCornerDp
                    graph.repository.seedItem(item)
                    onOpenItem(index, item.id)
                }
            },
            onLongClick = onLongPressItem?.let { fn -> { fn(item.id) } },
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
            badge = badge,
            showTags = badge != null,
            showUntaggedStatus = showUntagged,
            showCountBadge = showCountBadges,
        )
    }
}
