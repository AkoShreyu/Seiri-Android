/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.ui.album.AlbumScreen
import com.akoshreyu.seiri.ui.hidden.HiddenFoldersScreen
import com.akoshreyu.seiri.ui.home.AlbumsHomeScreen
import com.akoshreyu.seiri.ui.permissions.PermissionsScreen
import com.akoshreyu.seiri.ui.permissions.permissionsViewModel
import com.akoshreyu.seiri.ui.search.SearchScreen
import com.akoshreyu.seiri.ui.settings.SettingsScreen
import com.akoshreyu.seiri.ui.viewer.ViewerScreen

/**
 * [tagsTab] is the Tags destination. Null uses the existing search screen so tag
 * browsing stays one entry point until a dedicated Tags screen replaces it.
 * The lambda receives open-item, selection-active, and the floating-bar inset.
 */
@Composable
fun SeiriNavHost(
    modifier: Modifier = Modifier,
    tagsTab: (@Composable (
        onOpenItem: (index: Int, scopeKey: String, query: String, sortKey: String) -> Unit,
        onSelectionActiveChange: (Boolean) -> Unit,
        bottomContentPadding: Dp,
    ) -> Unit)? = null,
) {
    val context = LocalContext.current
    val permissionsViewModel = permissionsViewModel()
    val access by permissionsViewModel.state.collectAsStateWithLifecycle()
    val startOnAlbums = remember {
        Environment.isExternalStorageManager() && MediaStore.canManageMedia(context)
    }
    val navController = rememberNavController()
    val overflowExpanded = remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var homeTabName by rememberSaveable { mutableStateOf(SeiriTab.Photos.name) }
    var homeSelectionActive by remember { mutableStateOf(false) }
    val homeTab = SeiriTab.valueOf(homeTabName)
    val shellInset = FloatingTabMetrics.ContentInsetDp.dp

    LifecycleResumeEffect(context) {
        permissionsViewModel.refresh(context)
        onPauseOrDispose { }
    }

    LaunchedEffect(access.allFiles, access.mediaManagement) {
        val onPermissions = navController.currentDestination?.hasRoute<PermissionsRoute>() == true
        when {
            !access.ready && !onPermissions -> {
                navController.navigate(PermissionsRoute) {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
            access.ready && onPermissions -> {
                navController.navigate(AlbumsRoute) {
                    popUpTo<PermissionsRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    // Forward still crossfades. Album pops keep the home opaque and fade the album out on
    // [SeiriShare.AlbumPopFadeSpec]: the progress NavHost seeks is the platform's sprung,
    // rebased back progress, about 0.14–0.15 when the finger has crossed ~30% of the width.
    val navEnter = fadeIn(animationSpec = SeiriShare.ContentFadeSpec)
    val navExit = fadeOut(animationSpec = SeiriShare.ContentFadeSpec)
    val albumExit = fadeOut(animationSpec = SeiriShare.AlbumPopFadeSpec)
    SharedTransitionLayout(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            NavHost(
                navController = navController,
                startDestination = if (startOnAlbums) AlbumsRoute else PermissionsRoute,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { navEnter },
                exitTransition = { navExit },
                popEnterTransition = { albumPopEnter(navEnter) },
                popExitTransition = { albumPopExit(albumExit, navExit) },
                predictivePopEnterTransition = { albumPopEnter(navEnter) },
                predictivePopExitTransition = { albumPopExit(albumExit, navExit) },
                sizeTransform = { null },
            ) {
                composable<PermissionsRoute> {
                    ProvideTransition {
                        PermissionsScreen(
                            onContinue = {
                                navController.navigate(AlbumsRoute) {
                                    popUpTo<PermissionsRoute> { inclusive = true }
                                    launchSingleTop = true
                                }
                            },
                        )
                    }
                }
                composable<AlbumsRoute> {
                    ProvideTransition {
                        HomeShell(
                            tab = homeTab,
                            onTab = { next ->
                                homeTabName = next.name
                                homeSelectionActive = false
                                overflowExpanded.value = false
                            },
                            selectionActive = homeSelectionActive,
                            onSearch = { navController.navigate(searchRoute()) },
                        ) {
                            when (homeTab) {
                                SeiriTab.Photos -> AlbumScreen(
                                    albumKey = AlbumSources.ALL,
                                    onBack = {},
                                    showBack = false,
                                    showCoverHeader = false,
                                    onSelectionActiveChange = { homeSelectionActive = it },
                                    bottomContentPadding = shellInset,
                                    revealItemId = revealed?.takeIf { it.first == AlbumSources.ALL }?.second,
                                    onSearch = { navController.navigate(searchRoute()) },
                                    onOpenItem = { index ->
                                        navController.navigate(ViewerRoute(AlbumSources.ALL, index))
                                    },
                                )
                                SeiriTab.Collections -> AlbumsHomeScreen(
                                    onOpenAlbum = { key ->
                                        revealed = null
                                        navController.navigate(AlbumRoute(key))
                                    },
                                    onOpenHiddenFolders = { navController.navigate(HiddenFoldersRoute) },
                                    onOpenSettings = { navController.navigate(SettingsRoute) },
                                    overflowExpanded = overflowExpanded.value,
                                    onOverflowExpandedChange = { overflowExpanded.value = it },
                                    onOpenQuery = { query -> navController.navigate(searchRoute(query = query)) },
                                    onSelectionActiveChange = { homeSelectionActive = it },
                                    contentBottomPadding = shellInset,
                                )
                                SeiriTab.Tags -> {
                                    val openItem = { index: Int, scopeKey: String, query: String, sortKey: String ->
                                        navController.navigate(
                                            ViewerRoute(
                                                albumKey = scopeKey,
                                                index = index,
                                                fromSearch = true,
                                                query = query,
                                                sort = sortKey,
                                            ),
                                        )
                                    }
                                    if (tagsTab != null) {
                                        tagsTab(openItem, { homeSelectionActive = it }, shellInset)
                                    } else {
                                        SearchScreen(
                                            initialScope = SearchScope.GLOBAL_KEY,
                                            albumKey = "",
                                            initialQuery = "",
                                            initialSort = "newest",
                                            revealed = revealed,
                                            onBack = {},
                                            showBack = false,
                                            focusOnStart = false,
                                            onSelectionActiveChange = { homeSelectionActive = it },
                                            bottomContentPadding = shellInset,
                                            onOpenItem = openItem,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                composable<HiddenFoldersRoute> {
                    ProvideTransition {
                        HiddenFoldersScreen(onBack = { navController.popBackStack() })
                    }
                }
                composable<SettingsRoute> {
                    ProvideTransition {
                        SettingsScreen(onBack = { navController.popBackStack() })
                    }
                }
                composable<AlbumRoute> { entry ->
                    val route = entry.toRoute<AlbumRoute>()
                    ProvideTransition {
                        AlbumScreen(
                            albumKey = route.albumKey,
                            onBack = { navController.popBackStack() },
                            revealItemId = revealed?.takeIf { it.first == route.albumKey }?.second,
                            onSearch = {
                                navController.navigate(searchRoute(scope = route.albumKey, albumKey = route.albumKey))
                            },
                            onOpenItem = { index ->
                                navController.navigate(ViewerRoute(route.albumKey, index))
                            },
                        )
                    }
                }
                composable<SearchRoute> { entry ->
                    val route = entry.toRoute<SearchRoute>().unpacked()
                    ProvideTransition {
                        SearchScreen(
                            initialScope = route.scope,
                            albumKey = route.albumKey,
                            initialQuery = route.query,
                            initialSort = route.sort,
                            revealed = revealed,
                            onBack = { navController.popBackStack() },
                            onOpenItem = { index, scopeKey, query, sortKey ->
                                navController.navigate(
                                    ViewerRoute(
                                        albumKey = scopeKey,
                                        index = index,
                                        fromSearch = true,
                                        query = query,
                                        sort = sortKey,
                                    ),
                                )
                            },
                        )
                    }
                }
                composable<ViewerRoute> { entry ->
                    val route = entry.toRoute<ViewerRoute>()
                    ProvideTransition {
                        ViewerScreen(
                            albumKey = route.albumKey,
                            initialIndex = route.index,
                            fromSearch = route.fromSearch,
                            query = route.query,
                            sort = route.sort,
                            onBack = { navController.popBackStack() },
                            onVisibleItem = { id ->
                                revealed = if (route.fromSearch) {
                                    SearchScope.revealKey(route.albumKey, route.query, route.sort) to id
                                } else {
                                    route.albumKey to id
                                }
                            },
                            onSearchTag = { category, name, everywhere ->
                                navController.navigate(
                                    searchRoute(
                                        scope = if (everywhere) SearchScope.GLOBAL_KEY else route.albumKey,
                                        albumKey = route.albumKey,
                                        query = SearchGrammar.tagToken(category, name),
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedContentScope.ProvideTransition(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this, content = content)
}

/**
 * Home stays opaque under a popping album. Other pops, including the viewer, keep [fallback]
 * so their enter fade is unchanged. Button back and the predictive gesture share this branch.
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.albumPopEnter(
    fallback: EnterTransition,
): EnterTransition =
    if (initialState.destination.hasRoute<AlbumRoute>()) EnterTransition.None else fallback

/**
 * Leaving an album uses [albumExit], which is gone by the lagged progress a finger at ~30%
 * of the width actually delivers. Every other pop keeps [fallback].
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.albumPopExit(
    albumExit: ExitTransition,
    fallback: ExitTransition,
): ExitTransition =
    if (initialState.destination.hasRoute<AlbumRoute>()) albumExit else fallback
