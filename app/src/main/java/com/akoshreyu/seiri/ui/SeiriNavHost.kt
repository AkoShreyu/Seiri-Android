/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import android.app.Activity
import android.content.Intent
import android.os.Environment
import android.provider.MediaStore
import com.akoshreyu.seiri.data.update.UpdateUiState
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.IntOffset
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.ui.album.AlbumScreen
import com.akoshreyu.seiri.ui.hidden.HiddenFoldersScreen
import com.akoshreyu.seiri.ui.home.AlbumOrderScreen
import com.akoshreyu.seiri.ui.home.AlbumsHomeScreen
import com.akoshreyu.seiri.ui.home.PinEditorScreen
import com.akoshreyu.seiri.ui.permissions.PermissionsScreen
import com.akoshreyu.seiri.ui.permissions.permissionsViewModel
import com.akoshreyu.seiri.ui.search.SearchScreen
import com.akoshreyu.seiri.ui.search.tags.TagsScreen
import com.akoshreyu.seiri.ui.settings.SettingsScreen
import com.akoshreyu.seiri.ui.settings.SettingsViewModel
import com.akoshreyu.seiri.ui.settings.AppearanceSettingsScreen
import com.akoshreyu.seiri.ui.settings.PhotosSettingsScreen
import com.akoshreyu.seiri.ui.settings.CollectionsSettingsScreen
import com.akoshreyu.seiri.ui.settings.TagsSettingsScreen
import com.akoshreyu.seiri.ui.settings.SearchSettingsScreen
import com.akoshreyu.seiri.ui.settings.ViewerSettingsScreen
import com.akoshreyu.seiri.ui.settings.MiscSettingsScreen
import com.akoshreyu.seiri.ui.settings.AboutSettingsScreen
import com.akoshreyu.seiri.ui.settings.SettingsBridgeScreen
import com.akoshreyu.seiri.ui.settings.TagOnPcScreen
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.akoshreyu.seiri.ui.viewer.ViewerScreen

private val ViewerRouteSaver = Saver<MutableState<ViewerRoute?>, List<Any>>(
    save = { state ->
        val v = state.value ?: return@Saver emptyList()
        listOf(v.albumKey, v.index, v.fromSearch, v.query, v.sort, v.initialItemId)
    },
    restore = { list ->
        if (list.isEmpty()) {
            mutableStateOf(null)
        } else {
            mutableStateOf(
                ViewerRoute(
                    albumKey = list[0] as String,
                    index = list[1] as Int,
                    fromSearch = list[2] as Boolean,
                    query = list[3] as String,
                    sort = list[4] as String,
                    initialItemId = list[5] as Long,
                )
            )
        }
    }
)

@Composable
fun SeiriNavHost(
    modifier: Modifier = Modifier,
    openTagOnPcSignal: Int = 0,
) {
    val context = LocalContext.current
    val permissionsViewModel = permissionsViewModel()
    val access by permissionsViewModel.state.collectAsStateWithLifecycle()
    val startOnAlbums = remember {
        Environment.isExternalStorageManager() && MediaStore.canManageMedia(context)
    }
    val navController = rememberNavController()
    val overflowExpanded = remember { mutableStateOf(false) }
    var activeViewer by rememberSaveable(saver = ViewerRouteSaver) { mutableStateOf<ViewerRoute?>(null) }
    var lastViewer by remember { mutableStateOf<ViewerRoute?>(null) }
    if (activeViewer != null) {
        lastViewer = activeViewer
    }
    var revealed by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var viewerReturnRoute by remember { mutableStateOf<ViewerRoute?>(null) }
    val navBottom = with(LocalDensity.current) {
        WindowInsets.navigationBars.getBottom(this).toDp()
    }
    val underBar = tabBarHideDistanceDp(navBottom.value).dp

    val graph = LocalSeiriGraph.current
    val coroutineScope = rememberCoroutineScope()
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(graph.preferences))
    val palette by settingsViewModel.themePalette.collectAsStateWithLifecycle()
    val amoledBlack by settingsViewModel.amoledBlack.collectAsStateWithLifecycle()
    val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by settingsViewModel.dynamicColor.collectAsStateWithLifecycle()
    val gridSpacing by settingsViewModel.gridSpacingDp.collectAsStateWithLifecycle()
    val gridCellDp by settingsViewModel.gridCellDp.collectAsStateWithLifecycle()
    val deviceAlbumsColumns by settingsViewModel.deviceAlbumsColumns.collectAsStateWithLifecycle()
    val albumGrouping by settingsViewModel.albumGrouping.collectAsStateWithLifecycle()
    val zoomedInLayout by settingsViewModel.zoomedInLayout.collectAsStateWithLifecycle()
    val showUntagged by settingsViewModel.showUntaggedCounts.collectAsStateWithLifecycle()
    val showTagBadges by settingsViewModel.showTagCountBadges.collectAsStateWithLifecycle()
    val tagDefaultSort by settingsViewModel.tagDefaultSort.collectAsStateWithLifecycle()
    val tagShowCounts by settingsViewModel.tagShowCounts.collectAsStateWithLifecycle()
    val tagGroupByCategory by settingsViewModel.tagGroupByCategory.collectAsStateWithLifecycle()
    val searchSaveHistory by settingsViewModel.searchSaveHistory.collectAsStateWithLifecycle()
    val videoMuted by settingsViewModel.videoMuted.collectAsStateWithLifecycle()
    val confirmTrash by settingsViewModel.confirmTrash.collectAsStateWithLifecycle()
    val holdToSelect by settingsViewModel.holdToSelect.collectAsStateWithLifecycle()
    val albumSort by settingsViewModel.albumSort.collectAsStateWithLifecycle()
    val viewerQuickActions by settingsViewModel.viewerQuickActions.collectAsStateWithLifecycle()
    val viewerOverflowActions by settingsViewModel.viewerOverflowActions.collectAsStateWithLifecycle()
    val viewerHideTitle by settingsViewModel.viewerHideTitle.collectAsStateWithLifecycle()
    val viewerHideInfoFilename by settingsViewModel.viewerHideInfoFilename.collectAsStateWithLifecycle()
    val viewerInfoOrder by settingsViewModel.viewerInfoOrder.collectAsStateWithLifecycle()
    val viewerConfidenceStyle by settingsViewModel.viewerConfidenceStyle.collectAsStateWithLifecycle()
    val viewerInfoCardPosition by settingsViewModel.viewerInfoCardPosition.collectAsStateWithLifecycle()
    val startTabPref by settingsViewModel.startTab.collectAsStateWithLifecycle()
    val animatedImageControls by settingsViewModel.animatedImageControlsEnabled.collectAsStateWithLifecycle()
    val observedStartTab by graph.preferences.startTab.collectAsStateWithLifecycle(initialValue = null)
    // Freeze the initial start destination on first emission so changing it in Settings
    // never rebuilds the NavGraph or jumps away from Settings.
    var launchStartTabKey by rememberSaveable { mutableStateOf<String?>(null) }
    if (launchStartTabKey == null && observedStartTab != null) {
        launchStartTabKey = observedStartTab
    }
    val frozenHomeRoute = remember(launchStartTabKey) {
        startTabRouteForKey(launchStartTabKey ?: UserPreferences.START_TAB_PHOTOS)
    }
    val browseCatalog by graph.repository.browse.collectAsStateWithLifecycle()
    val updateState by graph.updater.state.collectAsStateWithLifecycle()

    LaunchedEffect(updateState) {
        val pending = updateState as? UpdateUiState.PendingUserAction ?: return@LaunchedEffect
        val intent = Intent(pending.confirmIntent).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
        graph.updater.onUserActionLaunched()
    }

    LifecycleResumeEffect(context) {
        permissionsViewModel.refresh(context)
        onPauseOrDispose { }
    }

    LaunchedEffect(access.allFiles, access.mediaManagement, launchStartTabKey) {
        if (startOnAlbums && launchStartTabKey == null) return@LaunchedEffect
        val onPermissions = navController.currentDestination?.hasRoute<PermissionsRoute>() == true
        when {
            !access.ready && !onPermissions -> {
                navController.navigate(PermissionsRoute) {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
            access.ready && onPermissions -> {
                navController.navigate(frozenHomeRoute) {
                    popUpTo<PermissionsRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(openTagOnPcSignal, access.ready) {
        if (openTagOnPcSignal > 0 && access.ready) {
            if (navController.currentDestination?.hasRoute<TagOnPcRoute>() != true) {
                navController.navigate(TagOnPcRoute) {
                    launchSingleTop = true
                }
            }
        }
    }

    val backEntry by navController.currentBackStackEntryAsState()
    val currentTab = when {
        backEntry?.destination?.hasRoute<PhotosTabRoute>() == true -> SeiriTab.Photos
        backEntry?.destination?.hasRoute<CollectionsTabRoute>() == true -> SeiriTab.Collections
        backEntry?.destination?.hasRoute<TagsTabRoute>() == true -> SeiriTab.Tags
        else -> null
    }
    val nonStartRootTab = currentTab != null && tabRoute(currentTab) != frozenHomeRoute
    BackHandler(enabled = activeViewer == null && nonStartRootTab) { navController.openTab(frozenHomeRoute) }

    var lastActiveTab by rememberSaveable { mutableStateOf(SeiriTab.Photos) }
    if (currentTab != null) {
        lastActiveTab = currentTab
    }
    var selecting by remember { mutableStateOf(false) }
    LaunchedEffect(currentTab) {
        selecting = false
    }

    val navEnter = fadeIn(animationSpec = SeiriShare.ContentFadeSpec)
    val navExit = fadeOut(animationSpec = SeiriShare.ContentFadeSpec)
    val galleryBridge = remember { GalleryViewerBridge() }
    if (!startOnAlbums || launchStartTabKey != null) {
        CompositionLocalProvider(
            LocalGalleryViewerBridge provides galleryBridge,
        ) {
            Box(modifier = modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = if (startOnAlbums) frozenHomeRoute else PermissionsRoute,
                    modifier = Modifier.fillMaxSize(),
                    enterTransition = {
                        val initialTab = initialState.destination.tabIndex()
                        val targetTab = targetState.destination.tabIndex()
                        when {
                            initialTab != null && targetTab != null -> {
                                if (targetTab > initialTab) {
                                    slideInHorizontally(TabSlideSpring) { it / 4 } + fadeIn(DetailEnterFadeSpec)
                                } else {
                                    slideInHorizontally(TabSlideSpring) { -it / 4 } + fadeIn(DetailEnterFadeSpec)
                                }
                            }
                            targetState.destination.isSearchRoute() -> {
                                slideInVertically(DetailSlideSpring) { it / 5 } + fadeIn(DetailEnterFadeSpec)
                            }
                            targetState.destination.isDetailRoute() -> {
                                slideInHorizontally(DetailSlideSpring) { it / 3 } + fadeIn(DetailEnterFadeSpec)
                            }
                            else -> navEnter
                        }
                    },
                    exitTransition = {
                        val initialTab = initialState.destination.tabIndex()
                        val targetTab = targetState.destination.tabIndex()
                        when {
                            initialTab != null && targetTab != null -> {
                                if (targetTab > initialTab) {
                                    slideOutHorizontally(TabSlideSpring) { -it / 4 } + fadeOut(DetailFadeSpec)
                                } else {
                                    slideOutHorizontally(TabSlideSpring) { it / 4 } + fadeOut(DetailFadeSpec)
                                }
                            }
                            targetState.destination.isSearchRoute() -> {
                                fadeOut(DetailFadeSpec)
                            }
                            targetState.destination.isDetailRoute() -> {
                                slideOutHorizontally(DetailSlideSpring) { -it / 6 } + fadeOut(DetailFadeSpec)
                            }
                            else -> navExit
                        }
                    },
                    popEnterTransition = {
                        val initialTab = initialState.destination.tabIndex()
                        val targetTab = targetState.destination.tabIndex()
                        when {
                            initialTab != null && targetTab != null -> {
                                if (targetTab > initialTab) {
                                    slideInHorizontally(TabSlideSpring) { it / 4 } + fadeIn(DetailEnterFadeSpec)
                                } else {
                                    slideInHorizontally(TabSlideSpring) { -it / 4 } + fadeIn(DetailEnterFadeSpec)
                                }
                            }
                            initialState.destination.isSearchRoute() -> {
                                fadeIn(DetailEnterFadeSpec)
                            }
                            initialState.destination.isDetailRoute() -> {
                                slideInHorizontally(DetailSlideSpring) { -it / 6 } + fadeIn(DetailEnterFadeSpec)
                            }
                            else -> navEnter
                        }
                    },
                    popExitTransition = {
                        val initialTab = initialState.destination.tabIndex()
                        val targetTab = targetState.destination.tabIndex()
                        when {
                            initialTab != null && targetTab != null -> {
                                if (targetTab > initialTab) {
                                    slideOutHorizontally(TabSlideSpring) { -it / 4 } + fadeOut(DetailFadeSpec)
                                } else {
                                    slideOutHorizontally(TabSlideSpring) { it / 4 } + fadeOut(DetailFadeSpec)
                                }
                            }
                            initialState.destination.isDetailRoute() || initialState.destination.isSearchRoute() -> {
                                slideOutHorizontally(DetailSlideSpring) { it } + fadeOut(DetailFadeSpec)
                            }
                            else -> navExit
                        }
                    },
                    predictivePopEnterTransition = {
                        when {
                            initialState.destination.isSearchRoute() -> {
                                fadeIn(PredictiveFadeSeekSpec)
                            }
                            initialState.destination.isDetailRoute() -> {
                                slideInHorizontally(PredictiveSeekSpec) { -it / 6 } + fadeIn(PredictiveFadeSeekSpec)
                            }
                            else -> fadeIn(PredictiveFadeSeekSpec)
                        }
                    },
                    predictivePopExitTransition = {
                        when {
                            initialState.destination.isDetailRoute() || initialState.destination.isSearchRoute() -> {
                                slideOutHorizontally(PredictiveSeekSpec) { it } + fadeOut(PredictiveFadeSeekSpec)
                            }
                            else -> fadeOut(PredictiveFadeSeekSpec)
                        }
                    },
                    sizeTransform = { null },
                ) {
                    composable<PermissionsRoute> {
                        ProvideTransition {
                            PermissionsScreen(
                                onContinue = {
                                    navController.navigate(frozenHomeRoute) {
                                        popUpTo<PermissionsRoute> { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }
                    }
                    composable<PhotosTabRoute> {
                        ProvideTransition {
                            AlbumScreen(
                                albumKey = AlbumSources.ALL,
                                onBack = {},
                                showBack = false,
                                showCoverHeader = false,
                                onSelectionActiveChange = { selecting = it },
                                bottomContentPadding = underBar,
                                revealItemId = revealed?.takeIf { it.first == AlbumSources.ALL }?.second,
                                onSearch = { navController.navigate(searchRoute()) },
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                                initialZoomedInLayout = zoomedInLayout,
                                onOpenItem = { index, itemId, sortKey ->
                                    revealed = null
                                    activeViewer = ViewerRoute(AlbumSources.ALL, index, sort = sortKey, initialItemId = itemId)
                                },
                                onOpenItemSeeded = { index, itemId, sortKey, seed ->
                                    revealed = null
                                    activeViewer = ViewerRoute(AlbumSources.ALL, index, sort = sortKey, initialItemId = itemId, randomSeed = seed)
                                },
                            )
                        }
                    }
                    composable<CollectionsTabRoute> {
                        ProvideTransition {
                            AlbumsHomeScreen(
                                onOpenAlbum = { key ->
                                    revealed = null
                                    navController.navigate(AlbumRoute(key))
                                },
                                onOpenHiddenFolders = { navController.navigate(HiddenFoldersRoute) },
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                                overflowExpanded = overflowExpanded.value,
                                onOverflowExpandedChange = { overflowExpanded.value = it },
                                onOpenQuery = { query -> navController.navigate(searchRoute(query = query)) },
                                onSelectionActiveChange = { selecting = it },
                                contentBottomPadding = underBar,
                                onOpenTagOnPc = { navController.navigate(TagOnPcRoute) },
                                onOpenUpdates = { navController.navigate(SettingsAboutRoute) },
                                onOpenAlbumOrder = { navController.navigate(AlbumOrderRoute) },
                            )
                        }
                    }
                    composable<TagsTabRoute> {
                        ProvideTransition {
                            TagsScreen(
                                onOpenSearch = { query -> navController.navigate(searchRoute(query = query)) },
                                bottomContentPadding = underBar,
                                onSelectionActiveChange = { selecting = it },
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                            )
                        }
                    }
                    composable<HiddenFoldersRoute> {
                        ProvideTransition {
                            HiddenFoldersScreen(
                                onBack = { navController.popBackStack() },
                                onOpenFolder = { path -> navController.navigate(AlbumRoute(AlbumSources.folder(path))) },
                            )
                        }
                    }
                    composable<PinEditorRoute> {
                        ProvideTransition {
                            PinEditorScreen(onBack = { navController.popBackStack() })
                        }
                    }
                    composable<AlbumOrderRoute> {
                        ProvideTransition {
                            AlbumOrderScreen(onBack = { navController.popBackStack() })
                        }
                    }
                    composable<SettingsRoute> {
                        ProvideTransition {
                            SettingsScreen(
                                onNavigateToAppearance = { navController.navigate(SettingsAppearanceRoute) },
                                onNavigateToPhotos = { navController.navigate(SettingsPhotosRoute) },
                                onNavigateToCollections = { navController.navigate(SettingsCollectionsRoute) },
                                onNavigateToTags = { navController.navigate(SettingsTagsRoute) },
                                onNavigateToSearch = { navController.navigate(SettingsSearchRoute) },
                                onNavigateToViewer = { navController.navigate(SettingsViewerRoute) },
                                onNavigateToMisc = { navController.navigate(SettingsMiscRoute) },
                                onNavigateToAbout = { navController.navigate(SettingsAboutRoute) },
                                onNavigateToBridge = { navController.navigate(SettingsBridgeRoute) },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable<SettingsAppearanceRoute> {
                        ProvideTransition {
                            AppearanceSettingsScreen(
                                palette = palette,
                                amoledBlack = amoledBlack,
                                themeMode = themeMode,
                                dynamicColor = dynamicColor,
                                gridSpacingDp = gridSpacing,
                                holdToSelect = holdToSelect,
                                startTab = startTabKeyOrDefault(startTabPref),
                                onThemePalette = { settingsViewModel.setThemePalette(it) },
                                onAmoledBlack = { settingsViewModel.setAmoledBlack(it) },
                                onThemeMode = { settingsViewModel.setThemeMode(it) },
                                onDynamicColor = { settingsViewModel.setDynamicColor(it) },
                                onGridSpacingDp = { settingsViewModel.setGridSpacingDp(it) },
                                onHoldToSelect = { settingsViewModel.setHoldToSelect(it) },
                                onStartTab = { settingsViewModel.setStartTab(it) },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable<SettingsPhotosRoute> {
                        ProvideTransition {
                            PhotosSettingsScreen(
                                zoomedInLayout = zoomedInLayout,
                                gridCellDp = gridCellDp,
                                albumGrouping = albumGrouping,
                                showUntaggedCounts = showUntagged,
                                showTagCountBadges = showTagBadges,
                                onZoomedInLayout = { settingsViewModel.setZoomedInLayout(it) },
                                onGridCellDp = { settingsViewModel.setGridCellDp(it) },
                                onAlbumGrouping = { settingsViewModel.setAlbumGrouping(it) },
                                onShowUntaggedCounts = { settingsViewModel.setShowUntaggedCounts(it) },
                                onShowTagCountBadges = { settingsViewModel.setShowTagCountBadges(it) },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable<SettingsCollectionsRoute> {
                        ProvideTransition {
                            CollectionsSettingsScreen(
                                deviceAlbumsColumns = deviceAlbumsColumns,
                                albumSort = albumSort,
                                onDeviceAlbumsColumns = { settingsViewModel.setDeviceAlbumsColumns(it) },
                                onOpenPinEditor = { navController.navigate(PinEditorRoute) },
                                onOpenAlbumOrder = { navController.navigate(AlbumOrderRoute) },
                                onOpenHiddenFolders = { navController.navigate(HiddenFoldersRoute) },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable<SettingsTagsRoute> {
                        ProvideTransition {
                            TagsSettingsScreen(
                                tagDefaultSort = tagDefaultSort,
                                tagShowCounts = tagShowCounts,
                                tagGroupByCategory = tagGroupByCategory,
                                onTagDefaultSort = { settingsViewModel.setTagDefaultSort(it) },
                                onTagShowCounts = { settingsViewModel.setTagShowCounts(it) },
                                onTagGroupByCategory = { settingsViewModel.setTagGroupByCategory(it) },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable<SettingsSearchRoute> {
                        ProvideTransition {
                            SearchSettingsScreen(
                                searchSaveHistory = searchSaveHistory,
                                onSearchSaveHistory = { settingsViewModel.setSearchSaveHistory(it) },
                                onClearSearchHistory = { settingsViewModel.clearSearchHistory() },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable<SettingsViewerRoute> {
                        ProvideTransition {
                            ViewerSettingsScreen(
                                videoMuted = videoMuted,
                                confirmTrash = confirmTrash,
                                animatedImageControlsEnabled = animatedImageControls,
                                viewerHideTitle = viewerHideTitle,
                                viewerHideInfoFilename = viewerHideInfoFilename,
                                viewerConfidenceStyle = viewerConfidenceStyle,
                                viewerInfoCardPosition = viewerInfoCardPosition,
                                viewerQuickActions = viewerQuickActions,
                                viewerOverflowActions = viewerOverflowActions,
                                viewerInfoOrder = viewerInfoOrder,
                                onVideoMuted = { settingsViewModel.setVideoMuted(it) },
                                onConfirmTrash = { settingsViewModel.setConfirmTrash(it) },
                                onAnimatedImageControlsEnabled = { settingsViewModel.setAnimatedImageControlsEnabled(it) },
                                onViewerHideTitle = { settingsViewModel.setViewerHideTitle(it) },
                                onViewerHideInfoFilename = { settingsViewModel.setViewerHideInfoFilename(it) },
                                onViewerConfidenceStyle = { settingsViewModel.setViewerConfidenceStyle(it) },
                                onViewerInfoCardPosition = { settingsViewModel.setViewerInfoCardPosition(it) },
                                onUpdateViewerQuickActions = { settingsViewModel.setViewerQuickActions(it) },
                                onUpdateViewerOverflowActions = { settingsViewModel.setViewerOverflowActions(it) },
                                onResetViewerActions = { settingsViewModel.resetViewerActions() },
                                onUpdateViewerInfoOrder = { settingsViewModel.setViewerInfoOrder(it) },
                                onResetViewerInfoOrder = { settingsViewModel.resetViewerInfoOrder() },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable<SettingsMiscRoute> {
                        ProvideTransition {
                            MiscSettingsScreen(
                                foldersCount = browseCatalog.albums.size,
                                itemsCount = browseCatalog.allCount,
                                totalSizeBytes = browseCatalog.allSizeBytes,
                                onRescanMedia = {
                                    coroutineScope.launch(Dispatchers.IO) {
                                        graph.repository.refresh()
                                    }
                                },
                                onClearCache = {
                                    coroutineScope.launch(Dispatchers.IO) {
                                        coil3.SingletonImageLoader.get(context).memoryCache?.clear()
                                        coil3.SingletonImageLoader.get(context).diskCache?.clear()
                                    }
                                },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable<SettingsAboutRoute> {
                        ProvideTransition {
                            AboutSettingsScreen(
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable<SettingsBridgeRoute> {
                        ProvideTransition {
                            SettingsBridgeScreen(
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable<TagOnPcRoute> {
                        ProvideTransition {
                            TagOnPcScreen(
                                onBack = { navController.popBackStack() },
                                onOpenSettings = { navController.navigate(SettingsBridgeRoute) },
                            )
                        }
                    }
                    composable<AlbumRoute> { entry ->
                        val route = entry.toRoute<AlbumRoute>()
                        ProvideTransition {
                            AlbumScreen(
                                albumKey = route.albumKey,
                                onBack = { navController.popBackStack() },
                                revealItemId = revealed?.takeIf { it.first == route.albumKey }?.second,
                                initialZoomedInLayout = zoomedInLayout,
                                onSearch = {
                                    navController.navigate(searchRoute(scope = route.albumKey, albumKey = route.albumKey))
                                },
                                onOpenItem = { index, itemId, sortKey ->
                                    revealed = null
                                    activeViewer = ViewerRoute(route.albumKey, index, sort = sortKey, initialItemId = itemId)
                                },
                                onOpenItemSeeded = { index, itemId, sortKey, seed ->
                                    revealed = null
                                    activeViewer = ViewerRoute(route.albumKey, index, sort = sortKey, initialItemId = itemId, randomSeed = seed)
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
                                initialOpenFilters = route.openFilters,
                                revealed = revealed,
                                onBack = {
                                    val returnViewer = viewerReturnRoute
                                    if (returnViewer != null) {
                                        viewerReturnRoute = null
                                        revealed = revealTargetFor(returnViewer)
                                        activeViewer = returnViewer
                                    }
                                    navController.popBackStack()
                                },
                                onOpenItem = { index, scopeKey, query, sortKey, itemId ->
                                    revealed = null
                                    activeViewer = ViewerRoute(
                                        albumKey = scopeKey,
                                        index = index,
                                        fromSearch = true,
                                        query = query,
                                        sort = sortKey,
                                        initialItemId = itemId,
                                    )
                                },
                                onOpenItemSeeded = { index, scopeKey, query, sortKey, itemId, seed ->
                                    revealed = null
                                    activeViewer = ViewerRoute(
                                        albumKey = scopeKey,
                                        index = index,
                                        fromSearch = true,
                                        query = query,
                                        sort = sortKey,
                                        initialItemId = itemId,
                                        randomSeed = seed,
                                    )
                                },
                            )
                        }
                    }
                }

                FloatingTabBar(
                    selected = currentTab ?: lastActiveTab,
                    onSelect = { next ->
                        overflowExpanded.value = false
                        viewerReturnRoute = null
                        navController.openTab(tabRoute(next))
                    },
                    onSearch = { navController.navigate(searchRoute()) },
                    onSearchLongClick = { navController.navigate(searchRoute(openFilters = true)) },
                    hidden = currentTab == null || selecting || activeViewer != null,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .zIndex(1f),
                )

                val currentViewer = activeViewer ?: lastViewer
                AnimatedVisibility(
                    visible = activeViewer != null,
                    enter = EnterTransition.None,
                    exit = ExitTransition.None,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (currentViewer != null) {
                        ProvideTransition {
                            ViewerScreen(
                                albumKey = currentViewer.albumKey,
                                initialIndex = currentViewer.index,
                                initialItemId = currentViewer.initialItemId,
                                randomSeed = currentViewer.randomSeed,
                                fromSearch = currentViewer.fromSearch,
                                query = currentViewer.query,
                                sort = currentViewer.sort,
                                onBack = { activeViewer = null },
                                onVisibleItem = { id ->
                                    if (id != currentViewer.initialItemId) {
                                        revealed = if (currentViewer.fromSearch) {
                                            SearchScope.revealKey(currentViewer.albumKey, currentViewer.query, currentViewer.sort) to id
                                        } else {
                                            currentViewer.albumKey to id
                                        }
                                    }
                                },
                                onSearchTag = { category, name, everywhere, currentItemId, currentIndex ->
                                    val returnRoute = currentViewer.copy(
                                        index = currentIndex,
                                        initialItemId = currentItemId,
                                    )
                                    viewerReturnRoute = returnRoute
                                    revealed = revealTargetFor(returnRoute)
                                    activeViewer = null
                                    navController.navigate(
                                        searchRoute(
                                            scope = if (everywhere) SearchScope.GLOBAL_KEY else currentViewer.albumKey,
                                            albumKey = currentViewer.albumKey,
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
}

@Composable
private fun AnimatedVisibilityScope.ProvideTransition(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this, content = content)
}

private val TabSlideSpring = spring<IntOffset>(dampingRatio = 0.85f, stiffness = 380f)
private val DetailSlideSpring = spring<IntOffset>(dampingRatio = 0.85f, stiffness = 400f)
private val DetailFadeSpec = tween<Float>(durationMillis = 200)
private val DetailEnterFadeSpec = tween<Float>(durationMillis = 250)
private val PredictiveSeekSpec = tween<IntOffset>(durationMillis = 300, easing = LinearEasing)
private val PredictiveFadeSeekSpec = tween<Float>(durationMillis = 300, easing = LinearEasing)

private fun NavDestination?.tabIndex(): Int? = when {
    this?.hasRoute<PhotosTabRoute>() == true -> 0
    this?.hasRoute<CollectionsTabRoute>() == true -> 1
    this?.hasRoute<TagsTabRoute>() == true -> 2
    else -> null
}

private fun NavDestination?.isSettingsSubRoute(): Boolean =
    this?.hasRoute<SettingsAppearanceRoute>() == true ||
    this?.hasRoute<SettingsPhotosRoute>() == true ||
    this?.hasRoute<SettingsCollectionsRoute>() == true ||
    this?.hasRoute<SettingsTagsRoute>() == true ||
    this?.hasRoute<SettingsSearchRoute>() == true ||
    this?.hasRoute<SettingsViewerRoute>() == true ||
    this?.hasRoute<SettingsMiscRoute>() == true ||
    this?.hasRoute<SettingsAboutRoute>() == true ||
    this?.hasRoute<SettingsBridgeRoute>() == true

private fun NavDestination?.isDetailRoute(): Boolean =
    this?.hasRoute<AlbumRoute>() == true ||
    this?.hasRoute<SettingsRoute>() == true ||
    this?.isSettingsSubRoute() == true ||
    this?.hasRoute<TagOnPcRoute>() == true ||
    this?.hasRoute<HiddenFoldersRoute>() == true

private fun NavDestination?.isSearchRoute(): Boolean =
    this?.hasRoute<SearchRoute>() == true

private fun NavHostController.openTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun startTabRouteForKey(key: String): Any = when (key) {
    UserPreferences.START_TAB_COLLECTIONS -> CollectionsTabRoute
    UserPreferences.START_TAB_TAGS -> TagsTabRoute
    else -> PhotosTabRoute
}

private fun startTabKeyOrDefault(key: String): String = when (key) {
    UserPreferences.START_TAB_COLLECTIONS, UserPreferences.START_TAB_TAGS, UserPreferences.START_TAB_PHOTOS -> key
    else -> UserPreferences.START_TAB_PHOTOS
}

private fun revealTargetFor(viewer: ViewerRoute): Pair<String, Long> =
    if (viewer.fromSearch) {
        SearchScope.revealKey(viewer.albumKey, viewer.query, viewer.sort) to viewer.initialItemId
    } else {
        viewer.albumKey to viewer.initialItemId
    }

private fun tabRoute(tab: SeiriTab): Any = when (tab) {
    SeiriTab.Photos -> PhotosTabRoute
    SeiriTab.Collections -> CollectionsTabRoute
    SeiriTab.Tags -> TagsTabRoute
}
