/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.justified

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.akoshreyu.seiri.data.MediaItem
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class JustifiedPagingRowsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun cellsUseThePackedSize() {
        val items = listOf(photo(0), photo(1), photo(2))
        val expected = packJustifiedRows(listOf(1f, 1f, 1f), availableWidth = 360)
        rule.setContent {
            val pages = remember { flowOf(PagingData.from(items)) }.collectAsLazyPagingItems()
            JustifiedPagingRows(
                pages = pages,
                aspectOf = { it.comfortableAspect() },
                modifier = Modifier.width(360.dp).height(640.dp),
            ) { _, index ->
                Box(Modifier.fillMaxSize().testTag("cell-$index"))
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("cell-0").assertWidthIsEqualTo(expected.placements[0].width.dp)
        rule.onNodeWithTag("cell-0").assertHeightIsEqualTo(expected.placements[0].height.dp)
        rule.onNodeWithTag("cell-1").assertWidthIsEqualTo(expected.placements[1].width.dp)
        rule.onNodeWithTag("cell-2").assertWidthIsEqualTo(expected.placements[2].width.dp)
        rule.onNodeWithTag("cell-2").assertHeightIsEqualTo(expected.placements[2].height.dp)
    }

    private fun photo(id: Long) = MediaItem(
        id = id,
        path = "/$id.jpg",
        displayName = "$id.jpg",
        mimeType = "image/jpeg",
        dateTakenMillis = 0L,
        dateModifiedMillis = 0L,
        durationMillis = 0L,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://$id",
        width = 1000,
        height = 1000,
    )
}
