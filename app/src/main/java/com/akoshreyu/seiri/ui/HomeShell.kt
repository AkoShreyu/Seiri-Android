/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex

/**
 * Home chrome: tab content with the floating Photos / Collections / Tags pill
 * and the separate search button. The bar does not hide on scroll.
 * [selectionActive] slides it off over 100 ms.
 */
@Composable
internal fun HomeShell(
    tab: SeiriTab,
    onTab: (SeiriTab) -> Unit,
    selectionActive: Boolean,
    onSearch: () -> Unit,
    onSearchLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        content()
        FloatingTabBar(
            selected = tab,
            onSelect = onTab,
            onSearch = onSearch,
            onSearchLongClick = onSearchLongClick,
            hidden = selectionActive,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .zIndex(1f),
        )
    }
}
