/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search.tags

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.akoshreyu.seiri.ui.SeiriTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class TagsScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun tags_light() = capture(dark = false)

    @Test
    fun tags_dark() = capture(dark = true)

    private fun capture(dark: Boolean) {
        rule.setContent {
            SeiriTheme(darkTheme = dark) {
                TagsContent(
                    state = sampleState(),
                    onQuery = {},
                    onToggleSort = {},
                    onCycle = {},
                    onSetPolarity = { _, _ -> },
                    onRemoveSelection = {},
                    onClear = {},
                    onToggleCharactersCollapsed = {},
                    onOpen = {},
                    onSearchSelection = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Seiri").assertIsDisplayed()
        rule.onRoot().captureRoboImage()
    }

    private fun sampleState() = TagsUiState(
        loading = false,
        query = "",
        sort = TagSort.Count,
        tiles = listOf(miku, hair, solo, longName, sky),
    )

    private val miku = tile("miku", "Hatsune Miku", "character", 12)
    private val hair = tile("blue_hair", "blue hair", "general", 9)
    private val solo = tile("solo", "solo", "general", 4)
    private val sky = tile("sky", "Sky", "general", 1)
    private val longName = tile(
        "extremely_long_descriptor",
        "a very long tag name that should ellipsize on the tile",
        "general",
        2,
    )

    private fun tile(name: String, display: String, category: String, count: Int) = TagTile(
        name = name,
        displayName = display,
        category = category,
        count = count,
        cover = null,
    )
}
