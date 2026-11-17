/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Top scrim. Angle 270: `#80000000` at the top to transparent. */
internal const val VIEWER_GRADIENT_DP = 96

/** Icon row. The 64 dp bar is kept up to this font scale; above it the row is 96 dp. */
internal const val VIEWER_BAR_FONT_SCALE = 1.3f

internal const val VIEWER_BAR_DP = 64
internal const val VIEWER_BAR_LARGE_DP = 96

internal fun viewerChromeContentDp(fontScale: Float): Int =
    if (fontScale <= VIEWER_BAR_FONT_SCALE) VIEWER_BAR_DP else VIEWER_BAR_LARGE_DP

private val ViewerScrimTop = Color(0x80000000)
private val ViewerScrimClear = Color(0x00000000)

/**
 * Gradient over the photo with a 64 dp (or 96 dp at large font) icon row.
 * Show and hide stay immediate: that fade duration was not recovered.
 */
@Composable
internal fun ViewerTopChrome(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    val contentHeight = viewerChromeContentDp(fontScale).dp
    Box(
        modifier
            .fillMaxWidth()
            .height(VIEWER_GRADIENT_DP.dp)
            .background(Brush.verticalGradient(listOf(ViewerScrimTop, ViewerScrimClear)))
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(contentHeight),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}
