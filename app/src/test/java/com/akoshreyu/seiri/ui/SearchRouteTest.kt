/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchRouteTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun packRoundTripsAFolderKeyAndLeavesPlainDefaults() {
        val key = "folder:/storage/emulated/0/Pictures/Camera"
        assertEquals(key, SearchArgs.unpack(SearchArgs.pack(key)))
        assertEquals("global", SearchArgs.unpack("global"))
        assertEquals("", SearchArgs.unpack(""))
        assertEquals(key, searchRoute(scope = key, albumKey = key, query = "1girl").unpacked().scope)
    }

    @Test
    fun folderAlbumScopeSurvivesNavigation() {
        val key = "folder:/storage/emulated/0/Pictures/Camera"
        rule.setContent {
            val navController = rememberNavController()
            NavHost(navController = navController, startDestination = PhotosTabRoute) {
                composable<PhotosTabRoute> {
                    LaunchedEffect(Unit) {
                        navController.navigate(searchRoute(scope = key, albumKey = key, query = "1girl"))
                    }
                }
                composable<SearchRoute> { entry ->
                    val route = entry.toRoute<SearchRoute>().unpacked()
                    Text(route.scope, modifier = Modifier.testTag("scope"))
                    Text(route.albumKey, modifier = Modifier.testTag("album"))
                    Text(route.query, modifier = Modifier.testTag("query"))
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodesWithTag("scope").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("scope").assertTextEquals(key)
        rule.onNodeWithTag("album").assertTextEquals(key)
        rule.onNodeWithTag("query").assertTextEquals("1girl")
    }
}
