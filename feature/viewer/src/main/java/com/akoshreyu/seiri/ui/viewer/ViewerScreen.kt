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
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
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
import com.akoshreyu.seiri.data.ItemActionController
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.viewerListSource
import java.time.ZoneId
import com.akoshreyu.seiri.ui.DeleteConfirmDialog
import com.akoshreyu.seiri.ui.FileActionHost
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.LocalNavAnimatedVisibilityScope
import com.akoshreyu.seiri.ui.SeiriShare
import com.akoshreyu.seiri.ui.TrashConfirmDialog
import com.akoshreyu.seiri.ui.trashNeedsConfirm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
data class ViewerUiState(
    val loading: Boolean,
    val items: List<MediaItem>,
)

internal data class TagUndo(
    val message: String,
    val actionLabel: String,
    val itemId: Long,
    val path: String,
    val previousText: String,
)

class ViewerViewModel(
    private val repository: MediaRepository,
    private val albumKey: String,
    val initialIndex: Int,
    private val fromSearch: Boolean,
    private val query: String,
    private val sortKey: String,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ViewerUiState(loading = true, items = emptyList()))
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    private val tagUndoChannel = Channel<TagUndo>(capacity = Channel.BUFFERED)
    /** Collected by the viewer, so the undo snackbar is not tied to the info sheet. */
    internal val tagUndos = tagUndoChannel.receiveAsFlow()
    private val actions = ItemActionController(repository, viewModelScope, onChanged = ::reloadAsync)
    val actionPrompts = actions.prompts

    init {
        viewModelScope.launch { reload() }
    }

    private fun reloadAsync() {
        viewModelScope.launch { reload() }
    }

    private suspend fun reload() {
        val sort = SearchSort.fromKey(sortKey)
        val scope = SearchScope.fromKey(albumKey)
        val items = if (viewerListSource(fromSearch, query, sort, scope)) {
            repository.loadAlbum(albumKey, if (fromSearch) sort else SearchSort.Newest)
        } else {
            val words = repository.searchLexicon()
            val chips = SearchGrammar.chipsFrom(query, words, ZoneId.systemDefault())
            val bound = repository.bindSearch(chips, scope, sort)
            if (bound == null) emptyList() else repository.loadSearch(bound)
        }
        _uiState.value = ViewerUiState(loading = false, items = items)
    }

    fun requestRename(id: Long) = actions.requestRename(id)

    fun rename(id: Long, baseName: String) = actions.rename(id, baseName)

    fun requestMove(id: Long) = actions.requestMove(listOf(id))

    fun requestCopy(id: Long) = actions.requestCopy(listOf(id))

    fun relocate(copy: Boolean, ids: List<Long>, dest: String) = actions.relocate(ids, dest, copy)

    fun favourite(id: Long) = actions.favourite(listOf(id))

    fun trash(id: Long, trashed: Boolean) = actions.trash(listOf(id), trashed)

    fun delete(id: Long) = actions.delete(listOf(id))

    fun share(id: Long) = actions.share(listOf(id))

    fun onLaunchFinished(ok: Boolean) = actions.onLaunchFinished(ok)

    /** Editors often write the file even when the result is cancelled. */
    fun refreshAfterEdit() {
        viewModelScope.launch(Dispatchers.IO) { repository.refresh() }
    }

    fun requestTagUndo(message: String, actionLabel: String, itemId: Long, path: String, previousText: String) {
        tagUndoChannel.trySend(TagUndo(message, actionLabel, itemId, path, previousText))
    }

    /** [viewModelScope] outlives the info sheet, so Undo still writes after the sheet is gone. */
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
            fromSearch: Boolean,
            query: String,
            sortKey: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ViewerViewModel(repository, albumKey, initialIndex, fromSearch, query, sortKey) }
        }
    }
}

@Composable
fun ViewerScreen(
    albumKey: String,
    initialIndex: Int,
    onBack: () -> Unit,
    fromSearch: Boolean = false,
    query: String = "",
    sort: String = "newest",
    onVisibleItem: (Long) -> Unit = {},
    onSearchTag: (category: String, name: String, everywhere: Boolean) -> Unit = { _, _, _ -> },
) {
    val graph = LocalSeiriGraph.current
    val viewModel: ViewerViewModel = viewModel(
        key = "$albumKey:$initialIndex:$fromSearch:$query:$sort",
        factory = ViewerViewModel.factory(graph.repository, albumKey, initialIndex, fromSearch, query, sort),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    val snackbarHostState = remember { SnackbarHostState() }
    var infoItem by remember { mutableStateOf<MediaItem?>(null) }
    var current by remember { mutableStateOf<MediaItem?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmTrashOpen by remember { mutableStateOf(false) }
    val confirmTrash by graph.preferences.confirmTrash.collectAsStateWithLifecycle(false)
    var restoreGeneration by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val noHandler = stringResource(R.string.no_handler)
    val editLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refreshAfterEdit()
    }
    val setAsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    fun openExternal(intent: Intent, refreshAfter: Boolean) {
        if (!resolvesActivity(context, intent)) {
            scope.launch { snackbarHostState.showSnackbar(noHandler) }
            return
        }
        if (refreshAfter) editLauncher.launch(intent) else setAsLauncher.launch(intent)
    }
    FileActionHost(
        prompts = viewModel.actionPrompts,
        snackbarHostState = snackbarHostState,
        onLaunchFinished = viewModel::onLaunchFinished,
        onRename = viewModel::rename,
        onRelocate = viewModel::relocate,
    )
    if (confirmDelete) {
        val deleting = current
        DeleteConfirmDialog(
            count = 1,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                deleting?.let { viewModel.delete(it.id) }
            },
        )
    }
    if (confirmTrashOpen) {
        val trashing = current
        TrashConfirmDialog(
            count = 1,
            onDismiss = { confirmTrashOpen = false },
            onConfirm = {
                confirmTrashOpen = false
                trashing?.let { viewModel.trash(it.id, trashed = true) }
            },
        )
    }
    ViewerSystemBars()
    // The viewer's composition outlives the sheet. One showSnackbar call, on this host.
    LaunchedEffect(viewModel) {
        viewModel.tagUndos.collect { undo ->
            val result = snackbarHostState.showSnackbar(
                message = undo.message,
                actionLabel = undo.actionLabel,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreSidecar(undo.itemId, undo.path, undo.previousText)
                restoreGeneration++
            }
        }
    }
    ViewerContent(
        items = state.items,
        loading = state.loading,
        initialIndex = viewModel.initialIndex,
        chromeVisible = chromeVisible,
        snackbarHostState = snackbarHostState,
        onToggleChrome = { chromeVisible = !chromeVisible },
        onPlaybackEnded = { chromeVisible = true },
        onBack = onBack,
        onPageItem = { page ->
            current = page
            onVisibleItem(page.id)
            if (infoItem != null && infoItem?.id != page.id) infoItem = null
        },
        onInfo = { infoItem = it },
        onMore = { menuOpen = true },
        moreMenu = {
            val item = current
            DropdownMenu(expanded = menuOpen && item != null, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(UiR.string.action_rename)) },
                    onClick = {
                        menuOpen = false
                        item?.let { viewModel.requestRename(it.id) }
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(UiR.string.action_move)) },
                    onClick = {
                        menuOpen = false
                        item?.let { viewModel.requestMove(it.id) }
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(UiR.string.action_copy)) },
                    onClick = {
                        menuOpen = false
                        item?.let { viewModel.requestCopy(it.id) }
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(UiR.string.action_favourite)) },
                    onClick = {
                        menuOpen = false
                        item?.let { viewModel.favourite(it.id) }
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(stringResource(if (item?.isTrashed == true) UiR.string.action_restore else UiR.string.action_trash))
                    },
                    onClick = {
                        menuOpen = false
                        item?.let {
                            if (trashNeedsConfirm(confirmTrash, restoring = it.isTrashed)) {
                                confirmTrashOpen = true
                            } else {
                                viewModel.trash(it.id, trashed = !it.isTrashed)
                            }
                        }
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(UiR.string.action_delete)) },
                    onClick = {
                        menuOpen = false
                        confirmDelete = true
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(UiR.string.action_share)) },
                    onClick = {
                        menuOpen = false
                        item?.let { viewModel.share(it.id) }
                    },
                )
                val setAs = item?.let(::setAsIntent)
                val edit = item?.let(::editIntent)
                if (setAs != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_set_as)) },
                        onClick = {
                            menuOpen = false
                            openExternal(setAs, refreshAfter = false)
                        },
                    )
                }
                if (edit != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_edit)) },
                        onClick = {
                            menuOpen = false
                            openExternal(edit, refreshAfter = true)
                        },
                    )
                }
            }
        },
    )
    infoItem?.let { item ->
        TagInfoSheet(
            item = item,
            onDismiss = { infoItem = null },
            restoreGeneration = restoreGeneration,
            onDeleted = { message, actionLabel, previousText ->
                viewModel.requestTagUndo(message, actionLabel, item.id, item.path, previousText)
            },
            onSearchTag = { category, name, everywhere ->
                infoItem = null
                onSearchTag(category, name, everywhere)
            },
        )
    }
    if (infoItem != null && snackbarHostState.currentSnackbarData != null) {
        ViewerSnackbarAboveSheet(snackbarHostState)
    }
}

/**
 * ModalBottomSheet is its own window, so the scaffold snackbar sits underneath it.
 * This host only mirrors [hostState] while the sheet is open. The scaffold host owns the
 * timeout; closing the sheet drops this window without dismissing the snackbar.
 */
@Composable
private fun ViewerSnackbarAboveSheet(hostState: SnackbarHostState) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        SideEffect {
            val window = view.findDialogWindow() ?: return@SideEffect
            window.setGravity(Gravity.BOTTOM)
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.addFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            )
            window.setDimAmount(0f)
        }
        SnackbarHost(
            hostState = hostState,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        )
    }
}

private fun View.findDialogWindow(): android.view.Window? {
    var current: View? = this
    while (current != null) {
        if (current is DialogWindowProvider) return current.window
        current = current.parent as? View
    }
    return null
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
    onPlaybackEnded: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPageItem: (MediaItem) -> Unit = {},
    onInfo: ((MediaItem) -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    moreMenu: @Composable () -> Unit = {},
    thumbnail: @Composable (MediaItem, Modifier, String?) -> Unit = { item, page, shareKey ->
        FittedVideoThumb(item, page, shareKey)
    },
    image: @Composable (MediaItem, Modifier, String?, () -> Unit) -> Unit = { item, page, shareKey, onClick ->
        ZoomablePhoto(item, page, shareKey, onClick)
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
    val pageSettled = !pagerState.isScrollInProgress
    val player = rememberViewerPlayer()
    BindViewerPlayback(player, pageItem, pageSettled)
    val inPip = rememberViewerPictureInPicture(player, pageItem, pageSettled)
    val showChrome = chromeVisible && !inPip
    var userZoom by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(pagerState.currentPage) { userZoom = 1f }
    val atFit = isAtFit(userZoom)
    var pointerCount by remember { mutableIntStateOf(0) }
    var dismissPose by remember { mutableStateOf(DismissPoseRest) }
    var dismissing by remember { mutableStateOf(false) }
    // One laid-out frame at the finger pose, then the shared shrink. Popping in the same
    // frame as the bake would sample the fitted rect and replay the exit from there.
    var closeHandoff by remember { mutableStateOf(false) }
    LaunchedEffect(closeHandoff) {
        if (!closeHandoff) return@LaunchedEffect
        withFrameNanos { }
        onBack()
    }
    var screenHeightPx by remember { mutableFloatStateOf(0f) }
    val playing = rememberPlaying(player)
    val playbackEnded = rememberPlaybackEnded(player)
    LaunchedEffect(playbackEnded, pageItem.id) {
        if (playbackEnded && pageItem.isVideo) onPlaybackEnded()
    }
    VideoChromeAutoHide(
        enabled = showChrome && pageItem.isVideo && playing && !playbackEnded,
        onHide = onToggleChrome,
    )
    SideEffect { onPageItem(pageItem) }
    ViewerScaffold(
        title = pageItem.displayName,
        showChrome = showChrome,
        chromeAlpha = dismissPose.chrome,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onInfo = onInfo?.let { callback -> { callback(pageItem) } },
        onMore = onMore,
        moreMenu = moreMenu,
        modifier = modifier,
    ) { _ ->
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { screenHeightPx = it.height.toFloat() }
                .trackPointerCount { pointerCount = it }
                .filmstripGesture(
                    enabled = atFit && !inPip,
                    screenHeightPx = screenHeightPx,
                    openInfo = onInfo?.let { callback -> { callback(pageItem) } },
                    onPose = { dismissPose = it },
                    onDragActive = { dismissing = it },
                    onClose = { closeHandoff = true },
                ),
        ) {
            val exitRunning = LocalNavAnimatedVisibilityScope.current?.transition?.isRunning == true
            val bakePose = closeHandoff || exitRunning
            val layerPose = dismissLayerPose(dismissPose, bakePose)
            CompositionLocalProvider(
                LocalViewerUserZoom provides { reported -> userZoom = reported },
                LocalDismissPose provides dismissPose,
                LocalBakeDismissPose provides closeHandoff,
            ) {
                HorizontalPager(
                    state = pagerState,
                    pageSpacing = ViewerMotion.PAGE_GAP_DP.dp,
                    userScrollEnabled = atFit && pointerCount < 2 && !dismissing,
                    flingBehavior = viewerPagerFlingBehavior(pagerState),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (layerPose == DismissPoseRest) {
                                Modifier
                            } else {
                                Modifier.graphicsLayer {
                                    scaleX = layerPose.scale
                                    scaleY = layerPose.scale
                                    translationX = layerPose.translationX
                                    translationY = layerPose.translationY
                                    alpha = layerPose.alpha
                                }
                            },
                        ),
                ) { page ->
                    val item = items[page]
                    val shareKey = if (page == pagerState.currentPage) SeiriShare.media(item.id) else null
                    if (item.isVideo) {
                        VideoPage(
                            item = item,
                            player = if (page == pagerState.currentPage) player else null,
                            shareKey = shareKey,
                            onToggleChrome = onToggleChrome,
                            showControls = showChrome,
                            modifier = Modifier.fillMaxSize(),
                            thumbnail = thumbnail,
                        )
                    } else {
                        image(item, Modifier.fillMaxSize(), shareKey, onToggleChrome)
                    }
                }
            }
            if (showChrome && pageItem.isVideo) {
                VideoControls(
                    player = player,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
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
    chromeAlpha: Float = 1f,
    onInfo: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    moreMenu: @Composable () -> Unit = {},
    content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.navigationBarsPadding()) },
        topBar = {
            if (showChrome) {
                val barModifier = if (chromeAlpha < 0.999f) {
                    Modifier.graphicsLayer { alpha = chromeAlpha.coerceIn(0f, 1f) }
                } else {
                    Modifier
                }
                ViewerTopChrome(modifier = barModifier) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(UiR.string.back),
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = title,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (onInfo != null) {
                        IconButton(onClick = onInfo) {
                            Icon(
                                Icons.Outlined.Info,
                                contentDescription = stringResource(R.string.info),
                                tint = Color.White,
                            )
                        }
                    }
                    if (onMore != null) {
                        Box {
                            IconButton(onClick = onMore) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = stringResource(UiR.string.action_more),
                                    tint = Color.White,
                                )
                            }
                            moreMenu()
                        }
                    }
                }
            }
        },
        content = content,
    )
}
