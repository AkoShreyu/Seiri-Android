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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.akoshreyu.seiri.ui.album.AlbumScreen
import com.akoshreyu.seiri.ui.hidden.HiddenFoldersScreen
import com.akoshreyu.seiri.ui.home.AlbumsHomeScreen
import com.akoshreyu.seiri.ui.permissions.PermissionsScreen
import com.akoshreyu.seiri.ui.permissions.permissionsViewModel
import com.akoshreyu.seiri.ui.settings.SettingsScreen
import com.akoshreyu.seiri.ui.viewer.ViewerScreen

@Composable
fun SeiriNavHost(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val permissionsViewModel = permissionsViewModel()
    val access by permissionsViewModel.state.collectAsStateWithLifecycle()
    val startOnAlbums = remember {
        Environment.isExternalStorageManager() && MediaStore.canManageMedia(context)
    }
    val navController = rememberNavController()
    val overflowExpanded = remember { mutableStateOf(false) }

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

    NavHost(
        navController = navController,
        startDestination = if (startOnAlbums) AlbumsRoute else PermissionsRoute,
        modifier = modifier.fillMaxSize(),
    ) {
        composable<PermissionsRoute> {
            PermissionsScreen(
                onContinue = {
                    navController.navigate(AlbumsRoute) {
                        popUpTo<PermissionsRoute> { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable<AlbumsRoute> {
            AlbumsHomeScreen(
                onOpenAlbum = { key -> navController.navigate(AlbumRoute(key)) },
                onOpenHiddenFolders = { navController.navigate(HiddenFoldersRoute) },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                overflowExpanded = overflowExpanded.value,
                onOverflowExpandedChange = { overflowExpanded.value = it },
            )
        }
        composable<HiddenFoldersRoute> {
            HiddenFoldersScreen(onBack = { navController.popBackStack() })
        }
        composable<SettingsRoute> {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
        composable<AlbumRoute> { entry ->
            val route = entry.toRoute<AlbumRoute>()
            AlbumScreen(
                albumKey = route.albumKey,
                onBack = { navController.popBackStack() },
                onOpenItem = { index ->
                    navController.navigate(ViewerRoute(route.albumKey, index))
                },
            )
        }
        composable<ViewerRoute> { entry ->
            val route = entry.toRoute<ViewerRoute>()
            ViewerScreen(
                albumKey = route.albumKey,
                initialIndex = route.index,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
