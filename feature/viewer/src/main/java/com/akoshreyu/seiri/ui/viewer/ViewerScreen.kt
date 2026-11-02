/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.viewer

import android.app.Activity
import androidx.compose.material3.ExperimentalMaterial3Api
import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.viewer.R
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.SeiriShare
import com.akoshreyu.seiri.ui.launchIntent
import com.akoshreyu.seiri.ui.sharedTransitionKey
import com.akoshreyu.seiri.ui.viewerImageRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage

data class ViewerUiState(
    val loading: Boolean,
    val items: List<MediaItem>,
)

class ViewerViewModel(
    private val repository: MediaRepository,
    albumKey: String,
    val initialIndex: Int,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ViewerUiState(loading = true, items = emptyList()))
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val items = repository.loadAlbum(albumKey)
            _uiState.value = ViewerUiState(loading = false, items = items)
        }
    }

    /** Runs after the info sheet is gone. [viewModelScope] outlives that sheet. */
    fun restoreSidecar(itemId: Long, path: String, previousText: String) {
        viewModelScope.launch {
            repository.saveSidecar(itemId, path, previousText)
        }
    }

    companion object {
        fun factory(
            repository: MediaRepository,
            albumKey: String,
            initialIndex: Int,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ViewerViewModel(repository, albumKey, initialIndex) }
        }
    }
}

@Composable
fun ViewerScreen(
    albumKey: String,
    initialIndex: Int,
    onBack: () -> Unit,
    onVisibleItem: (Long) -> Unit = {},
) {
    val graph = LocalSeiriGraph.current
    val viewModel: ViewerViewModel = viewModel(
        key = "$albumKey:$initialIndex",
        factory = ViewerViewModel.factory(graph.repository, albumKey, initialIndex),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val undoSnackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val unavailable = stringResource(R.string.video_no_player)
    var infoItem by remember { mutableStateOf<MediaItem?>(null) }
    var restoreGeneration by remember { mutableIntStateOf(0) }
    val sheetOpen = rememberUpdatedState(infoItem != null)
    ViewerSystemBars()
    ViewerContent(
        items = state.items,
        loading = state.loading,
        initialIndex = viewModel.initialIndex,
        chromeVisible = chromeVisible,
        snackbarHostState = snackbarHostState,
        onToggleChrome = { chromeVisible = !chromeVisible },
        onBack = onBack,
        onPageItem = { page ->
            onVisibleItem(page.id)
            if (infoItem != null && infoItem?.id != page.id) infoItem = null
        },
        onInfo = { infoItem = it },
        onPlay = { item ->
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(item.contentUri.toUri(), item.mimeType.ifBlank { "video/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (!launchIntent(context, intent)) {
                scope.launch { snackbarHostState.showSnackbar(unavailable) }
            }
        },
    )
    suspend fun showUndoOnViewer(
        message: String,
        actionLabel: String,
        itemId: Long,
        path: String,
        previousText: String,
    ) {
        val shownAfter = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = actionLabel,
            duration = SnackbarDuration.Long,
        )
        if (shownAfter == SnackbarResult.ActionPerformed) {
            viewModel.restoreSidecar(itemId, path, previousText)
            restoreGeneration++
        }
    }
    infoItem?.let { item ->
        TagInfoSheet(
            item = item,
            onDismiss = { infoItem = null },
            restoreGeneration = restoreGeneration,
            undoSnackbarHostState = undoSnackbarHostState,
            onDeleted = { message, actionLabel, previousText ->
                val itemId = item.id
                val path = item.path
                scope.launch {
                    if (!sheetOpen.value) {
                        showUndoOnViewer(message, actionLabel, itemId, path, previousText)
                        return@launch
                    }
                    val shownInSheet = undoSnackbarHostState.showSnackbar(
                        message = message,
                        actionLabel = actionLabel,
                        duration = SnackbarDuration.Long,
                    )
                    if (shownInSheet == SnackbarResult.ActionPerformed) {
                        viewModel.restoreSidecar(itemId, path, previousText)
                        restoreGeneration++
                        return@launch
                    }
                    // Dismissing the sheet disposes its snackbar host. Show the same undo on the viewer.
                    if (!sheetOpen.value && shownInSheet == SnackbarResult.Dismissed) {
                        showUndoOnViewer(message, actionLabel, itemId, path, previousText)
                    }
                }
            },
        )
    }
}

@Composable
private fun ViewerSystemBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousStatus = controller?.isAppearanceLightStatusBars
        val previousNavigation = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (controller != null && previousStatus != null) {
                controller.isAppearanceLightStatusBars = previousStatus
            }
            if (controller != null && previousNavigation != null) {
                controller.isAppearanceLightNavigationBars = previousNavigation
            }
        }
    }
}

@Composable
fun ViewerContent(
    items: List<MediaItem>,
    loading: Boolean,
    initialIndex: Int,
    chromeVisible: Boolean,
    snackbarHostState: SnackbarHostState,
    onToggleChrome: () -> Unit,
    onBack: () -> Unit,
    onPlay: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    onPageItem: (MediaItem) -> Unit = {},
    onInfo: ((MediaItem) -> Unit)? = null,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit = { item, itemModifier ->
        MediaThumbnail(item, itemModifier, ContentScale.Fit)
    },
    image: @Composable (MediaItem, Modifier, () -> Unit) -> Unit = { item, itemModifier, onClick ->
        val context = LocalContext.current
        val request = remember(item.id, item.dateModifiedMillis, item.contentUri) {
            viewerImageRequest(context, item)
        }
        ZoomableAsyncImage(
            model = request,
            contentDescription = item.displayName,
            modifier = itemModifier,
            contentScale = ContentScale.Fit,
            onClick = { onClick() },
        )
    },
) {
    if (items.isEmpty()) {
        ViewerScaffold(
            title = "",
            showChrome = true,
            snackbarHostState = snackbarHostState,
            onBack = onBack,
            modifier = modifier,
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (!loading) {
                    Text(text = stringResource(UiR.string.album_empty), color = Color.White)
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, items.lastIndex),
        pageCount = { items.size },
    )
    LaunchedEffect(items.size) {
        val last = items.lastIndex
        if (pagerState.currentPage > last) pagerState.scrollToPage(last)
    }
    val pageItem = items[pagerState.currentPage.coerceIn(0, items.lastIndex)]
    SideEffect { onPageItem(pageItem) }
    ViewerScaffold(
        title = pageItem.displayName,
        showChrome = chromeVisible,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onInfo = onInfo?.let { callback -> { callback(pageItem) } },
        modifier = modifier,
    ) { _ ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) { page ->
            val item = items[page]
            val shareKey = if (page == pagerState.currentPage) SeiriShare.media(item.id) else null
            if (item.isVideo) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onToggleChrome),
                ) {
                    thumbnail(item, Modifier.fillMaxSize().sharedTransitionKey(shareKey))
                    FilledIconButton(
                        onClick = { onPlay(item) },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(72.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.55f),
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.play),
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
            } else {
                image(item, Modifier.fillMaxSize().sharedTransitionKey(shareKey), onToggleChrome)
            }
        }
    }
}

@Composable
private fun ViewerScaffold(
    title: String,
    showChrome: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onInfo: (() -> Unit)? = null,
    content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.navigationBarsPadding()) },
        topBar = {
            if (showChrome) {
                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(UiR.string.back),
                                tint = Color.White,
                            )
                        }
                    },
                    actions = {
                        if (onInfo != null) {
                            IconButton(onClick = onInfo) {
                                Icon(
                                    Icons.Outlined.Info,
                                    contentDescription = stringResource(R.string.info),
                                    tint = Color.White,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Black.copy(alpha = 0.72f),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                    ),
                )
            }
        },
        content = content,
    )
}
