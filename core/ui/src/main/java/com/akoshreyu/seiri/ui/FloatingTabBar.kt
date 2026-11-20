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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

enum class SeiriTab { Photos, Collections, Tags }

enum class TabChromeMode { Expanded, Compact, IconOnly }

data class TabChrome(val mode: TabChromeMode, val labelDp: Int)

/**
 * Floating pill geometry. Phone labels are dp, not sp.
 * Content inset is the bar height plus the vertical margin on both sides.
 */
object FloatingTabMetrics {
    const val OuterHorizontalDp = 12
    const val OuterVerticalDp = 16
    const val BarMinHeightDp = 56
    const val InnerPaddingDp = 4
    const val ElevationDp = 3
    const val SearchDiameterDp = 56
    const val SearchGapDp = 8
    const val TabHeightDp = 48
    const val TabMinWidthDp = 48
    const val TabMarginDp = 4
    const val PillRadiusDp = 24
    const val LabelDp = 14
    const val LabelSmallDp = 12
    const val LabelStartPaddingDp = 8
    const val LabelEndPaddingDp = 12
    const val DrawablePaddingDp = 4
    const val IconOnlyPaddingDp = 12
    const val CompactPaddingDp = 8
    const val ContentInsetDp = BarMinHeightDp + OuterVerticalDp * 2
    const val SlideMillis = SeiriMotion.Short2
}

/**
 * Pick the first chrome that fits the padded width.
 * Expanded keeps the icon and the label, then the label shrinks from 14 dp to 12 dp,
 * then the icon drops (compact), then the label drops (icon only).
 * Widths include the search button and the 8 dp gap.
 */
fun resolveTabChrome(
    availablePx: Float,
    expanded14Px: Float,
    expanded12Px: Float,
    compact14Px: Float,
    compact12Px: Float,
    iconOnlyPx: Float,
): TabChrome = when {
    expanded14Px <= availablePx -> TabChrome(TabChromeMode.Expanded, FloatingTabMetrics.LabelDp)
    expanded12Px <= availablePx -> TabChrome(TabChromeMode.Expanded, FloatingTabMetrics.LabelSmallDp)
    compact14Px <= availablePx -> TabChrome(TabChromeMode.Compact, FloatingTabMetrics.LabelDp)
    compact12Px <= availablePx -> TabChrome(TabChromeMode.Compact, FloatingTabMetrics.LabelSmallDp)
    else -> TabChrome(TabChromeMode.IconOnly, FloatingTabMetrics.LabelDp)
}

/** Distance the bar translates to clear the screen: its own chrome plus the nav inset. */
fun tabBarHideDistanceDp(navInsetDp: Float): Float = FloatingTabMetrics.ContentInsetDp + navInsetDp

/**
 * Photos, Collections, and Tags in a 56 dp pill, with a separate 56 dp search button.
 * Does not hide on scroll. [hidden] slides it away over 100 ms while selection is active.
 * Place it above the navigation bar (`navigationBarsPadding` on [modifier]).
 */
@Composable
fun FloatingTabBar(
    selected: SeiriTab,
    onSelect: (SeiriTab) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
    onSearchLongClick: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val navPx = WindowInsets.navigationBars.getBottom(density)
    var heightPx by remember { mutableIntStateOf(0) }
    val progress by animateFloatAsState(
        targetValue = if (hidden) 1f else 0f,
        animationSpec = tween(
            durationMillis = FloatingTabMetrics.SlideMillis,
            easing = SeiriMotion.PlatformAccelerateDecelerate,
        ),
        label = "tabBarSlide",
    )
    val photos = stringResource(R.string.tab_photos)
    val collections = stringResource(R.string.tab_collections)
    val tags = stringResource(R.string.tab_tags)
    val searchLabel = stringResource(R.string.search)
    val interactive = !hidden
    Box(
        modifier
            .onSizeChanged { heightPx = it.height }
            .graphicsLayer { translationY = (heightPx + navPx) * progress }
            .then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier)
            .padding(
                horizontal = FloatingTabMetrics.OuterHorizontalDp.dp,
                vertical = FloatingTabMetrics.OuterVerticalDp.dp,
            )
            .fillMaxWidth(),
    ) {
        SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
            val loose = Constraints(maxWidth = Constraints.Infinity)
            fun measure(slot: String, mode: TabChromeMode, labelDp: Int) = subcompose(slot) {
                TabBarRow(
                    selected = selected,
                    onSelect = onSelect,
                    onSearch = onSearch,
                    onSearchLongClick = onSearchLongClick,
                    photos = photos,
                    collections = collections,
                    tags = tags,
                    searchLabel = searchLabel,
                    mode = mode,
                    labelDp = labelDp,
                    enabled = interactive,
                )
            }.first().measure(loose)

            val expanded14 = measure("expanded14", TabChromeMode.Expanded, FloatingTabMetrics.LabelDp)
            val expanded12 = measure("expanded12", TabChromeMode.Expanded, FloatingTabMetrics.LabelSmallDp)
            val compact14 = measure("compact14", TabChromeMode.Compact, FloatingTabMetrics.LabelDp)
            val compact12 = measure("compact12", TabChromeMode.Compact, FloatingTabMetrics.LabelSmallDp)
            val iconOnly = measure("icon", TabChromeMode.IconOnly, FloatingTabMetrics.LabelDp)
            val chrome = resolveTabChrome(
                availablePx = constraints.maxWidth.toFloat(),
                expanded14Px = expanded14.width.toFloat(),
                expanded12Px = expanded12.width.toFloat(),
                compact14Px = compact14.width.toFloat(),
                compact12Px = compact12.width.toFloat(),
                iconOnlyPx = iconOnly.width.toFloat(),
            )
            val chosen = when (chrome.mode) {
                TabChromeMode.Expanded -> if (chrome.labelDp == FloatingTabMetrics.LabelDp) expanded14 else expanded12
                TabChromeMode.Compact -> if (chrome.labelDp == FloatingTabMetrics.LabelDp) compact14 else compact12
                TabChromeMode.IconOnly -> iconOnly
            }
            layout(constraints.maxWidth, chosen.height) {
                val x = ((constraints.maxWidth - chosen.width) / 2).coerceAtLeast(0)
                chosen.place(x, 0)
            }
        }
    }
}

@Composable
private fun TabBarRow(
    selected: SeiriTab,
    onSelect: (SeiriTab) -> Unit,
    onSearch: () -> Unit,
    onSearchLongClick: (() -> Unit)?,
    photos: String,
    collections: String,
    tags: String,
    searchLabel: String,
    mode: TabChromeMode,
    labelDp: Int,
    enabled: Boolean,
) {
    val view = LocalView.current
    val currentOnSearch by rememberUpdatedState(onSearch)
    val currentOnLongClick by rememberUpdatedState(onSearchLongClick)
    Row(
        horizontalArrangement = Arrangement.spacedBy(FloatingTabMetrics.SearchGapDp.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = FloatingTabMetrics.ElevationDp.dp,
            shape = RoundedCornerShape(percent = 50),
        ) {
            Row(
                Modifier
                    .heightIn(min = FloatingTabMetrics.BarMinHeightDp.dp)
                    .padding(FloatingTabMetrics.InnerPaddingDp.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabButton(SeiriTab.Photos, photos, Icons.Outlined.Photo, Icons.Filled.Photo, selected, onSelect, mode, labelDp, enabled)
                TabButton(SeiriTab.Collections, collections, Icons.Outlined.Newspaper, Icons.Filled.Newspaper, selected, onSelect, mode, labelDp, enabled)
                TabButton(SeiriTab.Tags, tags, Icons.Outlined.Tag, Icons.Filled.Tag, selected, onSelect, mode, labelDp, enabled)
            }
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = FloatingTabMetrics.ElevationDp.dp,
            modifier = Modifier.size(FloatingTabMetrics.SearchDiameterDp.dp),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var longPressed = false
                            try {
                                withTimeout(2000L) {
                                    waitForUpOrCancellation()
                                }
                            } catch (e: PointerEventTimeoutCancellationException) {
                                longPressed = true
                                if (currentOnLongClick != null) {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    currentOnLongClick?.invoke()
                                }
                            }
                            if (!longPressed) {
                                currentOnSearch()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Search,
                    contentDescription = searchLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TabButton(
    tab: SeiriTab,
    label: String,
    icon: ImageVector,
    selectedIcon: ImageVector,
    selectedTab: SeiriTab,
    onSelect: (SeiriTab) -> Unit,
    mode: TabChromeMode,
    labelDp: Int,
    enabled: Boolean,
) {
    val selected = tab == selectedTab
    val iconOnly = mode == TabChromeMode.IconOnly
    val showIcon = iconOnly || (selected && mode != TabChromeMode.Compact)
    val showLabel = !iconOnly
    val shape = if (iconOnly) CircleShape else RoundedCornerShape(percent = 50)
    val background = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val content = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val animatedBackground by animateColorAsState(background, spring(dampingRatio = 0.8f, stiffness = 380f), label = "tabBg")
    val animatedContent by animateColorAsState(content, spring(dampingRatio = 0.8f, stiffness = 380f), label = "tabContent")
    val margin = if (iconOnly) 0.dp else FloatingTabMetrics.TabMarginDp.dp
    val startPad = when {
        iconOnly -> FloatingTabMetrics.IconOnlyPaddingDp.dp
        mode == TabChromeMode.Compact -> FloatingTabMetrics.CompactPaddingDp.dp
        selected -> 14.dp
        else -> 16.dp
    }
    val endPad = when {
        iconOnly -> FloatingTabMetrics.IconOnlyPaddingDp.dp
        mode == TabChromeMode.Compact -> FloatingTabMetrics.CompactPaddingDp.dp
        selected -> 16.dp
        else -> 16.dp
    }
    val fontSize = with(LocalDensity.current) { labelDp.dp.toSp() }
    Row(
        modifier = Modifier
            .padding(horizontal = margin)
            .height(FloatingTabMetrics.TabHeightDp.dp)
            .clip(shape)
            .background(animatedBackground)
            .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 380f))
            .clickable(enabled = enabled, role = Role.Tab, onClick = { onSelect(tab) })
            .semantics {
                this.role = Role.Tab
                this.selected = selected
                if (iconOnly) contentDescription = label
            }
            .padding(start = startPad, end = endPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (showIcon) {
            Icon(
                imageVector = if (selected) selectedIcon else icon,
                contentDescription = null,
                tint = animatedContent,
                modifier = Modifier.size(20.dp),
            )
        }
        if (showIcon && showLabel) {
            Box(Modifier.padding(start = 6.dp))
        }
        if (showLabel) {
            Text(
                text = label,
                color = animatedContent,
                fontSize = fontSize,
                fontWeight = FontWeight.Medium,
                lineHeight = fontSize,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}
