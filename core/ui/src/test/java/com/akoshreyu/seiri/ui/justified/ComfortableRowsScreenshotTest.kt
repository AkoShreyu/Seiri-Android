/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.justified

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.akoshreyu.seiri.data.MediaItem
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class ComfortableRowsScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun comfortableRows() {
        val photos = listOf(
            photo(0, 3000, 2000),
            photo(1, 4000, 3000),
            photo(2, 3000, 4000),
            photo(3, 2000, 3000),
            photo(4, 5000, 1500),
            photo(5, 3000, 3000),
            photo(6, 1800, 3000),
            photo(7, 4000, 2200),
        )
        rule.setContent {
            val pages = remember { flowOf(PagingData.from(photos)) }.collectAsLazyPagingItems()
            JustifiedPagingRows(
                pages = pages,
                aspectOf = { it.comfortableAspect() },
                modifier = Modifier.width(360.dp).height(640.dp),
            ) { _, index ->
                val color = if (index % 2 == 0) Color(0xFFDADCE0) else Color(0xFFBDC1C6)
                Box(Modifier.fillMaxSize().background(color))
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage()
    }

    private fun photo(id: Long, width: Int, height: Int) = MediaItem(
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
        width = width,
        height = height,
    )
}
