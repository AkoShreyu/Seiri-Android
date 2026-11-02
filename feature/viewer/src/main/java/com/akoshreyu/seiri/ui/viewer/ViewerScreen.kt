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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.launchIntent
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage

data class ViewerUiState(
    val loading: Boolean,
    val items: List<MediaItem>,
)

class ViewerViewModel(
    repository: MediaRepository,
    private val albumKey: String,
    val initialIndex: Int,
) : ViewModel() {
    val uiState: StateFlow<ViewerUiState> = repository.library
        .map { library ->
            ViewerUiState(
                loading = library.loading,
                items = AlbumSources.items(albumKey, library.items),
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            ViewerUiState(loading = true, items = emptyList()),
        )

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
    val scope = rememberCoroutineScope()
    val unavailable = stringResource(R.string.video_no_player)
    ViewerSystemBars()
    ViewerContent(
        items = state.items,
        loading = state.loading,
        initialIndex = viewModel.initialIndex,
        chromeVisible = chromeVisible,
        snackbarHostState = snackbarHostState,
        onToggleChrome = { chromeVisible = !chromeVisible },
        onBack = onBack,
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
    thumbnail: @Composable (MediaItem, Modifier) -> Unit = { item, itemModifier ->
        MediaThumbnail(item, itemModifier, ContentScale.Fit)
    },
    image: @Composable (MediaItem, Modifier, () -> Unit) -> Unit = { item, itemModifier, onClick ->
        ZoomableAsyncImage(
            model = item.path,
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
    ViewerScaffold(
        title = pageItem.displayName,
        showChrome = chromeVisible,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        modifier = modifier,
    ) { _ ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) { page ->
            val item = items[page]
            if (item.isVideo) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onToggleChrome),
                ) {
                    thumbnail(item, Modifier.fillMaxSize())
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
                image(item, Modifier.fillMaxSize(), onToggleChrome)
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
