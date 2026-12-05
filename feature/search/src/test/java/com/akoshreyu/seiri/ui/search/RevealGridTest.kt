/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.ui.rememberPagingRevealState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class RevealGridTest {
    @get:Rule
    val rule = createComposeRule()

    @Before
    fun setUp() {
        // Other test classes run in earlier Robolectric sandboxes and pin Dispatchers.Main's
        // cached Handler to their Looper; reset it per test so PagingDataPresenter delivers
        // snapshots on the active test thread instead of a stale sandbox Looper.
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun visibleRevealKeepsTheIndexAndOffset() {
        val state = scrollThenReveal(6L)
        assertEquals(5, state.firstVisibleItemIndex)
        assertEquals(20, state.firstVisibleItemScrollOffset)
    }

    @Test
    fun itemJustBelowDoesNotBecomeTheTopRow() {
        val state = scrollThenReveal(20L)
        assertTrue(state.firstVisibleItemIndex != 20)
        assertTrue(state.firstVisibleItemIndex > 5)
    }

    private fun scrollThenReveal(revealId: Long): LazyGridState {
        val rows = List(40) { index -> media(index.toLong()) }
        var reveal by mutableStateOf<Long?>(null)
        lateinit var state: LazyGridState
        var scrolled by mutableStateOf(false)
        rule.setContent {
            RevealGrid(
                rows = rows,
                reveal = reveal,
                onState = { state = it },
                onScrolled = { scrolled = true },
            )
        }
        rule.waitUntil(5_000) { scrolled }
        rule.waitForIdle()
        reveal = revealId
        rule.waitForIdle()
        return state
    }

    private fun media(id: Long) = MediaItem(
        id = id,
        path = "/storage/emulated/0/Pictures/$id.jpg",
        displayName = "$id.jpg",
        mimeType = "image/jpeg",
        dateTakenMillis = id,
        dateModifiedMillis = id,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/$id",
        tagsKnown = true,
    )
}

@Composable
private fun RevealGrid(
    rows: List<MediaItem>,
    reveal: Long?,
    onState: (LazyGridState) -> Unit,
    onScrolled: () -> Unit,
) {
    val pages = remember { flowOf(PagingData.from(rows)) }.collectAsLazyPagingItems(Dispatchers.Main.immediate)
    val gridState = rememberPagingRevealState(reveal, pages)
    onState(gridState)
    var didScroll by remember { mutableStateOf(false) }
    LaunchedEffect(pages.itemCount) {
        if (!didScroll && pages.itemCount >= rows.size) {
            gridState.scrollToItem(5, 20)
            didScroll = true
            onScrolled()
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(1),
        state = gridState,
        modifier = Modifier.height(250.dp).fillMaxWidth(),
    ) {
        items(count = pages.itemCount, key = pages.itemKey { it.id }) {
            Box(Modifier.height(100.dp).fillMaxWidth())
        }
    }
}
