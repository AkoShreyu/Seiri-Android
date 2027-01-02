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
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import com.akoshreyu.seiri.ui.LocalGalleryViewerBridge
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import com.akoshreyu.seiri.data.AlbumGrouping
import com.akoshreyu.seiri.data.SidecarSaveResult
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.tags.SidecarFiles
import com.akoshreyu.seiri.tags.SidecarSerializer
import com.akoshreyu.seiri.ui.ClipboardCopy
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.key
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.akoshreyu.seiri.data.AlbumSources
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
import kotlinx.coroutines.CancellationException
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
    var initialIndex: Int,
    private val fromSearch: Boolean,
    private val query: String,
    private val sortKey: String,
    val initialItemId: Long = -1L,
    private val randomSeed: Long = 0L,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ViewerUiState(loading = true, items = emptyList()))
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    private val tagUndoChannel = Channel<TagUndo>(capacity = Channel.BUFFERED)
    /** Collected by the viewer, so the undo snackbar is not tied to the info sheet. */
    internal val tagUndos = tagUndoChannel.receiveAsFlow()
    private val actions = ItemActionController(repository, viewModelScope, onChanged = ::reloadAsync)
    val actionPrompts = actions.prompts

    init {
        val seed = if (initialItemId > 0L) repository.cachedItem(initialItemId) else null
        if (seed != null) {
            val initialList = if (initialIndex > 0) List(initialIndex + 1) { seed } else listOf(seed)
            _uiState.value = ViewerUiState(loading = true, items = initialList)
        } else if (initialItemId > 0L) {
            viewModelScope.launch {
                val dbItem = repository.item(initialItemId)
                if (dbItem != null && _uiState.value.items.isEmpty()) {
                    val initialList = if (initialIndex > 0) List(initialIndex + 1) { dbItem } else listOf(dbItem)
                    _uiState.value = ViewerUiState(loading = true, items = initialList)
                }
            }
        }
        viewModelScope.launch { reload() }
    }

    private fun reloadAsync() {
        viewModelScope.launch { reload() }
    }

    private suspend fun reload() {
        val sort = SearchSort.fromKey(sortKey)
        val scope = SearchScope.fromKey(albumKey)
        val items = if (viewerListSource(fromSearch, query, sort, scope)) {
            repository.loadAlbum(albumKey, sort, randomSeed)
        } else {
            val words = repository.searchLexicon()
            val chips = SearchGrammar.chipsFrom(query, words, ZoneId.systemDefault())
            val bound = repository.bindSearch(chips, scope, sort)
            if (bound == null) emptyList() else repository.loadSearch(bound, randomSeed)
        }
        if (initialItemId > 0L) {
            val match = items.indexOfFirst { it.id == initialItemId }
            if (match >= 0) initialIndex = match
        }
        _uiState.value = ViewerUiState(loading = false, items = items)
    }

    fun requestRename(id: Long) = actions.requestRename(id)

    fun requestTagOnPc(item: MediaItem) {
        val parent = AlbumGrouping.parentFolderPath(item.path) ?: return
        val albumName = parent.substringAfterLast('/').ifBlank { parent }
        actions.requestTagOnPc(listOf(item.id), parent, albumName)
    }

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

    fun copySidecarJson(item: MediaItem, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val sidecarPath = SidecarFiles.originalMediaPath(item.path, item.sidecarPath)
            val loaded = repository.loadSidecar(sidecarPath)
            val json = if (loaded.hasFile) {
                loaded.text?.takeIf { it.isNotBlank() } ?: SidecarSerializer.serializeOrNull(loaded.parsed.document)
            } else {
                null
            }
            onResult(json)
        }
    }

    enum class ClearTagsOutcome { Cleared, NothingToClear, Conflict, Failed }

    fun clearTags(item: MediaItem, onResult: (ClearTagsOutcome) -> Unit) {
        viewModelScope.launch {
            val sidecarPath = SidecarFiles.originalMediaPath(item.path, item.sidecarPath)
            val loaded = repository.loadSidecar(sidecarPath)
            if (!loaded.hasFile || !loaded.parsed.document.hasAnyTags) {
                onResult(ClearTagsOutcome.NothingToClear)
                return@launch
            }
            val updated = loaded.parsed.document.clearTags()
            val serialized = SidecarSerializer.serialize(updated)
            when (repository.saveSidecar(item.id, sidecarPath, serialized)) {
                is SidecarSaveResult.Saved -> onResult(ClearTagsOutcome.Cleared)
                is SidecarSaveResult.Conflict -> onResult(ClearTagsOutcome.Conflict)
                SidecarSaveResult.Failed -> onResult(ClearTagsOutcome.Failed)
            }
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
            initialItemId: Long = -1L,
            randomSeed: Long = 0L,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ViewerViewModel(repository, albumKey, initialIndex, fromSearch, query, sortKey, initialItemId, randomSeed) }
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
    initialItemId: Long = -1L,
    randomSeed: Long = 0L,
    onVisibleItem: (Long) -> Unit = {},
    onSearchTag: (category: String, name: String, everywhere: Boolean, currentItemId: Long, currentIndex: Int) -> Unit = { _, _, _, _, _ -> },
) {
    val graph = LocalSeiriGraph.current
    val viewModel: ViewerViewModel = viewModel(
        key = "$albumKey:$initialIndex:$fromSearch:$query:$sort:$initialItemId:$randomSeed",
        factory = ViewerViewModel.factory(graph.repository, albumKey, initialIndex, fromSearch, query, sort, initialItemId, randomSeed),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    val snackbarHostState = remember { SnackbarHostState() }
    var infoItem by remember { mutableStateOf<MediaItem?>(null) }
    var current by remember { mutableStateOf<MediaItem?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmTrashOpen by remember { mutableStateOf(false) }
    var confirmClearTagsOpen by remember { mutableStateOf(false) }
    val confirmTrash by graph.preferences.confirmTrash.collectAsStateWithLifecycle(false)
    val videoMuted by graph.preferences.videoMuted.collectAsStateWithLifecycle(false)
    val quickActions by graph.preferences.viewerQuickActions.collectAsStateWithLifecycle(UserPreferences.DEFAULT_VIEWER_QUICK_ACTIONS)
    val overflowActions by graph.preferences.viewerOverflowActions.collectAsStateWithLifecycle(UserPreferences.DEFAULT_VIEWER_OVERFLOW_ACTIONS)
    val viewerHideTitle by graph.preferences.viewerHideTitle.collectAsStateWithLifecycle(true)
    val viewerHideInfoFilename by graph.preferences.viewerHideInfoFilename.collectAsStateWithLifecycle(false)
    val viewerConfidenceStyle by graph.preferences.viewerConfidenceStyle.collectAsStateWithLifecycle(UserPreferences.CONFIDENCE_PERCENT)
    val viewerConfidenceVisible by graph.preferences.viewerConfidenceVisible.collectAsStateWithLifecycle(true)
    val viewerTagSort by graph.preferences.viewerTagSort.collectAsStateWithLifecycle(UserPreferences.TAG_SORT_ALPHA)
    val viewerInfoCardPosition by graph.preferences.viewerInfoCardPosition.collectAsStateWithLifecycle(UserPreferences.INFO_CARD_BOTTOM)
    val hasOnlinePc by graph.bridge.hasOnlinePc.collectAsStateWithLifecycle()
    val animatedImageControlsEnabled by graph.preferences.animatedImageControlsEnabled.collectAsStateWithLifecycle(false)
    LaunchedEffect(Unit) {
        graph.bridge.refreshAllPcStatusesIfStale()
    }
    var restoreGeneration by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val noHandler = stringResource(R.string.no_handler)
    val copiedMessage = stringResource(UiR.string.copied_to_clipboard)
    val jsonCopiedMessage = stringResource(R.string.tag_json_copied)
    val noSidecarMessage = stringResource(R.string.tag_no_sidecar)
    val nothingToClearMessage = stringResource(R.string.tag_nothing_to_clear)
    val tagsClearedMessage = stringResource(R.string.tag_cleared)
    val tagsConflictMessage = stringResource(R.string.tag_conflict)
    val tagsWriteFailedMessage = stringResource(R.string.tag_write_failed)
    fun performCopyJson(target: MediaItem) {
        viewModel.copySidecarJson(target) { jsonText ->
            if (!jsonText.isNullOrEmpty()) {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("seiri.json", jsonText))
                scope.launch { snackbarHostState.showSnackbar(jsonCopiedMessage) }
            } else {
                scope.launch { snackbarHostState.showSnackbar(noSidecarMessage) }
            }
        }
    }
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
                trashing?.let { viewModel.trash(it.id, trashed = albumKey != AlbumSources.TRASH) }
            },
        )
    }
    if (confirmClearTagsOpen) {
        val target = current
        AlertDialog(
            onDismissRequest = { confirmClearTagsOpen = false },
            title = { Text(stringResource(R.string.tag_clear_tags_title)) },
            text = { Text(stringResource(R.string.tag_clear_tags_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearTagsOpen = false
                        target?.let { media ->
                            viewModel.clearTags(media) { outcome ->
                                restoreGeneration++
                                val msg = when (outcome) {
                                    ViewerViewModel.ClearTagsOutcome.Cleared -> tagsClearedMessage
                                    ViewerViewModel.ClearTagsOutcome.NothingToClear -> nothingToClearMessage
                                    ViewerViewModel.ClearTagsOutcome.Conflict -> tagsConflictMessage
                                    ViewerViewModel.ClearTagsOutcome.Failed -> tagsWriteFailedMessage
                                }
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.tag_clear_tags))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearTagsOpen = false }) {
                    Text(stringResource(R.string.tag_cancel))
                }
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
        initialItemId = viewModel.initialItemId,
        chromeVisible = chromeVisible,
        snackbarHostState = snackbarHostState,
        onToggleChrome = { chromeVisible = !chromeVisible },
        onPlaybackEnded = { chromeVisible = true },
        onBack = onBack,
        isInfoOpen = infoItem != null,
        hasOnlinePc = hasOnlinePc,
        quickActions = quickActions,
        overflowActions = overflowActions,
        hideTitle = viewerHideTitle,
        animatedImageControlsEnabled = animatedImageControlsEnabled,
        onPageItem = { page ->
            current = page
            onVisibleItem(page.id)
            if (infoItem != null && infoItem?.id != page.id) infoItem = null
        },
        videoMuted = videoMuted,
        onToggleMute = { muted ->
            scope.launch { graph.preferences.setVideoMuted(muted) }
        },
        onShare = { id -> viewModel.share(id) },
        onFavourite = { id -> viewModel.favourite(id) },
        onDelete = { item ->
            if (trashNeedsConfirm(confirmTrash, restoring = item.isTrashed)) {
                confirmTrashOpen = true
            } else {
                viewModel.trash(item.id, trashed = !item.isTrashed)
            }
        },
        onCopy = { item ->
            ClipboardCopy.copyMedia(context, item)
            scope.launch { snackbarHostState.showSnackbar(copiedMessage) }
        },
        onMove = { id -> viewModel.requestMove(id) },
        onEdit = { item ->
            val edit = editIntent(item)
            if (edit != null) openExternal(edit, refreshAfter = true)
        },
        onSetAs = { item ->
            val setAs = setAsIntent(item)
            if (setAs != null) openExternal(setAs, refreshAfter = false)
        },
        onRename = { id -> viewModel.requestRename(id) },
        onCopyJson = { target -> performCopyJson(target) },
        onClearTags = { confirmClearTagsOpen = true },
        onTagOnPc = { target -> viewModel.requestTagOnPc(target) },
        onOpenInfo = { infoItem = current },
        onMore = { menuOpen = true },
        moreMenu = {
            val item = current
            DropdownMenu(expanded = menuOpen && item != null, onDismissRequest = { menuOpen = false }) {
                overflowActions.forEach { action ->
                    when (action) {
                        "share" -> DropdownMenuItem(
                            text = { Text(stringResource(UiR.string.action_share)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Share, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                item?.let { viewModel.share(it.id) }
                            },
                        )
                        "favorite" -> DropdownMenuItem(
                            text = { Text(stringResource(UiR.string.action_favourite)) },
                            leadingIcon = {
                                val isFav = item?.isFavorite == true
                                Icon(
                                    imageVector = if (isFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (isFav) MaterialTheme.colorScheme.error else LocalContentColor.current,
                                )
                            },
                            onClick = {
                                menuOpen = false
                                item?.let { viewModel.favourite(it.id) }
                            },
                        )
                        "delete" -> DropdownMenuItem(
                            text = { Text(stringResource(UiR.string.action_delete)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Delete, contentDescription = null)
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
                        "copy" -> if (item?.isVideo != true) {
                            DropdownMenuItem(
                                text = { Text(stringResource(UiR.string.action_copy)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                                },
                                onClick = {
                                    menuOpen = false
                                    item?.let {
                                        ClipboardCopy.copyMedia(context, it)
                                        scope.launch { snackbarHostState.showSnackbar(copiedMessage) }
                                    }
                                },
                            )
                        }
                        "move" -> DropdownMenuItem(
                            text = { Text(stringResource(UiR.string.action_move)) },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                item?.let { viewModel.requestMove(it.id) }
                            },
                        )
                        "edit" -> {
                            val edit = item?.let(::editIntent)
                            if (edit != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_edit)) },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Edit, contentDescription = null)
                                    },
                                    onClick = {
                                        menuOpen = false
                                        openExternal(edit, refreshAfter = true)
                                    },
                                )
                            }
                        }
                        "set_as" -> {
                            val setAs = item?.let(::setAsIntent)
                            if (setAs != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_set_as)) },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Wallpaper, contentDescription = null)
                                    },
                                    onClick = {
                                        menuOpen = false
                                        openExternal(setAs, refreshAfter = false)
                                    },
                                )
                            }
                        }
                        "info" -> DropdownMenuItem(
                            text = { Text(stringResource(UiR.string.action_info_tags)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Info, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                infoItem = item
                            },
                        )
                        "rename" -> DropdownMenuItem(
                            text = { Text(stringResource(UiR.string.action_rename)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                item?.let { viewModel.requestRename(it.id) }
                            },
                        )
                        "copy_json" -> DropdownMenuItem(
                            text = { Text(stringResource(R.string.tag_copy_json)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.DataObject, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                item?.let { performCopyJson(it) }
                            },
                        )
                        "clear_tags" -> DropdownMenuItem(
                            text = { Text(stringResource(R.string.tag_clear_tags)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.DeleteSweep, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                if (item != null) confirmClearTagsOpen = true
                            },
                        )
                        UserPreferences.ACTION_TAG_ON_PC -> if (hasOnlinePc && item != null && !item.isVideo && !item.isTrashed) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tag_with_pc)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Computer, contentDescription = null)
                                },
                                onClick = {
                                    menuOpen = false
                                    viewModel.requestTagOnPc(item)
                                },
                            )
                        }
                    }
                }
            }
        },
    )
    infoItem?.let { item ->
        TagInfoSheet(
            item = item,
            onDismiss = { infoItem = null },
            restoreGeneration = restoreGeneration,
            hideFilename = viewerHideInfoFilename,
            confidenceStyle = viewerConfidenceStyle,
            confidenceVisible = viewerConfidenceVisible,
            tagSort = viewerTagSort,
            infoCardPosition = viewerInfoCardPosition,
            onToggleConfidenceVisible = {
                scope.launch { graph.preferences.setViewerConfidenceVisible(!viewerConfidenceVisible) }
            },
            onToggleTagSort = {
                val next = if (viewerTagSort == UserPreferences.TAG_SORT_CONFIDENCE) {
                    UserPreferences.TAG_SORT_ALPHA
                } else {
                    UserPreferences.TAG_SORT_CONFIDENCE
                }
                scope.launch { graph.preferences.setViewerTagSort(next) }
            },
            onRename = { viewModel.requestRename(item.id) },
            onDeleted = { message, actionLabel, previousText ->
                viewModel.requestTagUndo(message, actionLabel, item.id, item.path, previousText)
            },
            onSearchTag = { category, name, everywhere ->
                infoItem = null
                val targetItem = current ?: item
                val targetIndex = state.items.indexOfFirst { it.id == targetItem.id }.takeIf { it >= 0 } ?: initialIndex
                onSearchTag(category, name, everywhere, targetItem.id, targetIndex)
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

internal fun View.findDialogWindow(): android.view.Window? {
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

private class MorphCropShape(
    private val fraction: Float,
    private val targetCropWidth: Float,
    private val targetCropHeight: Float,
    private val cornerRadiusPx: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (size.width <= 0f || size.height <= 0f || fraction <= 0.001f || targetCropWidth <= 0f || targetCropHeight <= 0f) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }
        val f = fraction.coerceIn(0f, 1f)
        val w = size.width + (targetCropWidth - size.width) * f
        val h = size.height + (targetCropHeight - size.height) * f
        val left = (size.width - w) / 2f
        val top = (size.height - h) / 2f
        val r = cornerRadiusPx * f
        return if (r > 0.5f) {
            Outline.Rounded(
                RoundRect(
                    left = left,
                    top = top,
                    right = left + w,
                    bottom = top + h,
                    cornerRadius = CornerRadius(r, r),
                ),
            )
        } else {
            Outline.Rectangle(Rect(left, top, left + w, top + h))
        }
    }
}

@Composable
fun ViewerContent(
    items: List<MediaItem>,
    loading: Boolean,
    initialIndex: Int,
    initialItemId: Long = -1L,
    chromeVisible: Boolean,
    snackbarHostState: SnackbarHostState,
    onToggleChrome: () -> Unit,
    onPlaybackEnded: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isInfoOpen: Boolean = false,
    hasOnlinePc: Boolean = false,
    quickActions: List<String> = listOf("share", "favorite", "delete", "copy"),
    overflowActions: List<String> = UserPreferences.DEFAULT_VIEWER_OVERFLOW_ACTIONS,
    hideTitle: Boolean = false,
    animatedImageControlsEnabled: Boolean = false,
    onPageItem: (MediaItem) -> Unit = {},
    videoMuted: Boolean = false,
    onToggleMute: (Boolean) -> Unit = {},
    onShare: (Long) -> Unit = {},
    onFavourite: (Long) -> Unit = {},
    onDelete: (MediaItem) -> Unit = {},
    onCopy: (MediaItem) -> Unit = {},
    onMove: (Long) -> Unit = {},
    onEdit: (MediaItem) -> Unit = {},
    onSetAs: (MediaItem) -> Unit = {},
    onRename: (Long) -> Unit = {},
    onCopyJson: (MediaItem) -> Unit = {},
    onClearTags: (MediaItem) -> Unit = {},
    onTagOnPc: (MediaItem) -> Unit = {},
    onOpenInfo: (() -> Unit)? = null,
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
            hideTitle = hideTitle,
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
        initialPage = initialIndex.coerceIn(0, maxOf(0, items.lastIndex)),
        pageCount = { items.size },
    )
    LaunchedEffect(items.size) {
        val last = items.lastIndex
        if (pagerState.currentPage > last && last >= 0) {
            pagerState.scrollToPage(last)
        }
    }
    val pageItem = items[pagerState.currentPage.coerceIn(0, items.lastIndex)]
    val pageSettled = !pagerState.isScrollInProgress
    val player = rememberViewerPlayer()
    BindViewerPlayback(player, pageItem, pageSettled, videoMuted)
    val inPip = rememberViewerPictureInPicture(player, pageItem, pageSettled)
    val animatedController = rememberAnimatedMediaController(
        item = pageItem,
        enabled = animatedImageControlsEnabled,
        settled = pageSettled,
    )
    val showChrome = chromeVisible && !inPip && !isInfoOpen
    val bridge = LocalGalleryViewerBridge.current
    val originRect = bridge.originBounds
    val liveEnterPair = remember(initialItemId) {
        val live = bridge.enterBounds
        bridge.enterBounds = null
        live to (live != null)
    }
    val enterRect = liveEnterPair.first ?: originRect
    val hasLivePinchEnter = liveEnterPair.second
    val originCornerDp = remember(initialItemId) { bridge.originCornerDp }
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val defaultWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    val defaultHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    var screenWidthPx by remember { mutableFloatStateOf(defaultWidthPx) }
    var screenHeightPx by remember { mutableFloatStateOf(defaultHeightPx) }
    val infoOffsetY by animateFloatAsState(
        targetValue = if (isInfoOpen) -screenHeightPx * 0.26f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
        label = "infoOffset",
    )
    var userZoom by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(pagerState.currentPage) { userZoom = 1f }
    val atFit = isAtFit(userZoom)
    var pointerCount by remember { mutableIntStateOf(0) }
    var dismissPose by remember { mutableStateOf(DismissPoseRest) }
    var dismissing by remember { mutableStateOf(false) }

    val enterProgress = remember { Animatable(if (enterRect != null) 0f else 1f) }
    LaunchedEffect(enterRect, screenWidthPx, screenHeightPx) {
        if (enterRect != null && screenWidthPx > 0f && screenHeightPx > 0f && enterProgress.value == 0f) {
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
            )
        }
    }

    var exitStartPose by remember { mutableStateOf<DismissPose?>(null) }
    var exitTargetPose by remember { mutableStateOf<DismissPose?>(null) }
    var isExiting by remember { mutableStateOf(false) }
    val exitProgress = remember { Animatable(0f) }
    var predictiveProgress by remember { mutableFloatStateOf(0f) }
    var isPredictiveActive by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun calculateTargetPose(currentItem: MediaItem): DismissPose {
        val targetBounds = bridge.getThumbnailBounds(currentItem.id)
            ?: if (currentItem.id == initialItemId) originRect else null
        return if (targetBounds != null && screenWidthPx > 0f && screenHeightPx > 0f) {
            thumbnailDismissPose(
                thumb = targetBounds,
                viewportWidth = screenWidthPx,
                viewportHeight = screenHeightPx,
                imageWidth = currentItem.width.toFloat(),
                imageHeight = currentItem.height.toFloat(),
            )
        } else {
            DismissPose(scale = 0.8f, alpha = 0f, chrome = 0f)
        }
    }

    fun performDismiss(fromPose: DismissPose? = null) {
        if (isExiting) return
        val currentItem = items.getOrNull(pagerState.currentPage) ?: pageItem
        exitTargetPose = calculateTargetPose(currentItem)
        exitStartPose = fromPose ?: dismissPose.copy(alpha = 1f)
        isExiting = true
        scope.launch {
            exitProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
            )
            onBack()
        }
    }

    PredictiveBackHandler(enabled = !isExiting) { progressFlow ->
        try {
            val currentItem = items.getOrNull(pagerState.currentPage) ?: pageItem
            exitTargetPose = calculateTargetPose(currentItem)
            exitStartPose = DismissPoseRest
            isPredictiveActive = true
            progressFlow.collect { backEvent ->
                predictiveProgress = backEvent.progress
            }
            // Committed
            isPredictiveActive = false
            isExiting = true
            exitProgress.snapTo(predictiveProgress)
            exitProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
            )
            onBack()
        } catch (e: CancellationException) {
            // Cancelled - spring back to 0
            val currentP = predictiveProgress
            isPredictiveActive = false
            val cancelAnim = Animatable(currentP)
            scope.launch {
                cancelAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
                ) {
                    predictiveProgress = value
                }
            }
        }
    }

    val playing = rememberPlaying(player)
    val playbackEnded = rememberPlaybackEnded(player)
    LaunchedEffect(playbackEnded, pageItem.id) {
        if (playbackEnded && pageItem.isVideo) onPlaybackEnded()
    }
    VideoChromeAutoHide(
        enabled = showChrome && pageItem.isVideo && playing && !playbackEnded,
        onHide = onToggleChrome,
    )
    LaunchedEffect(pageItem.id, pageSettled) {
        if (pageSettled) {
            onPageItem(pageItem)
        }
    }

    val activePose: DismissPose
    val activeBgAlpha: Float
    val activeChromeAlpha: Float
    val activeClipFraction: Float
    val activeTargetCropW: Float
    val activeTargetCropH: Float

    if (isExiting && exitTargetPose != null) {
        val p = exitProgress.value
        val startPose = exitStartPose ?: dismissLayerPose(dismissPose, placeAtDragPose = false)
        activePose = lerpPose(startPose, exitTargetPose!!, p)
        val initialBgAlpha = exitStartPose?.alpha ?: dismissPose.alpha
        activeBgAlpha = (1f - p) * initialBgAlpha
        val initialChrome = exitStartPose?.chrome ?: dismissPose.chrome
        activeChromeAlpha = (1f - p) * initialChrome
        activeClipFraction = p
        activeTargetCropW = if (exitTargetPose!!.cropWidth > 0f) exitTargetPose!!.cropWidth else screenWidthPx
        activeTargetCropH = if (exitTargetPose!!.cropHeight > 0f) exitTargetPose!!.cropHeight else screenHeightPx
    } else if (isPredictiveActive && exitTargetPose != null) {
        val p = predictiveProgress
        val startPose = DismissPoseRest
        activePose = lerpPose(startPose, exitTargetPose!!, p)
        activeBgAlpha = (1f - p)
        activeChromeAlpha = (1f - (p * 3f)).coerceIn(0f, 1f)
        activeClipFraction = p
        activeTargetCropW = if (exitTargetPose!!.cropWidth > 0f) exitTargetPose!!.cropWidth else screenWidthPx
        activeTargetCropH = if (exitTargetPose!!.cropHeight > 0f) exitTargetPose!!.cropHeight else screenHeightPx
    } else if (predictiveProgress > 0f && exitTargetPose != null) {
        val p = predictiveProgress
        val startPose = DismissPoseRest
        activePose = lerpPose(startPose, exitTargetPose!!, p)
        activeBgAlpha = (1f - p)
        activeChromeAlpha = (1f - (p * 3f)).coerceIn(0f, 1f)
        activeClipFraction = p
        activeTargetCropW = if (exitTargetPose!!.cropWidth > 0f) exitTargetPose!!.cropWidth else screenWidthPx
        activeTargetCropH = if (exitTargetPose!!.cropHeight > 0f) exitTargetPose!!.cropHeight else screenHeightPx
    } else if (!dismissing && enterProgress.value < 1f && enterRect != null && screenWidthPx > 0f && screenHeightPx > 0f) {
        val p = enterProgress.value
        val startPose = thumbnailDismissPose(
            thumb = enterRect,
            viewportWidth = screenWidthPx,
            viewportHeight = screenHeightPx,
            imageWidth = pageItem.width.toFloat(),
            imageHeight = pageItem.height.toFloat(),
        )
        activePose = lerpPose(startPose, DismissPoseRest, p)
        val startBg = if (hasLivePinchEnter) 0.45f else 0f
        activeBgAlpha = startBg + (1f - startBg) * p
        activeChromeAlpha = if (p > 0.7f) (p - 0.7f) / 0.3f else 0f
        activeClipFraction = 1f - p
        activeTargetCropW = if (startPose.cropWidth > 0f) startPose.cropWidth else screenWidthPx
        activeTargetCropH = if (startPose.cropHeight > 0f) startPose.cropHeight else screenHeightPx
    } else {
        activePose = dismissLayerPose(dismissPose, placeAtDragPose = false)
        activeBgAlpha = dismissPose.alpha
        activeChromeAlpha = dismissPose.chrome
        activeClipFraction = 0f
        activeTargetCropW = screenWidthPx
        activeTargetCropH = screenHeightPx
    }

    ViewerScaffold(
        title = pageItem.displayName,
        showChrome = showChrome,
        chromeAlpha = activeChromeAlpha,
        snackbarHostState = snackbarHostState,
        hideTitle = hideTitle,
        onBack = { performDismiss() },
        modifier = modifier,
    ) { _ ->
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = activeBgAlpha))
                .onSizeChanged {
                    screenWidthPx = it.width.toFloat()
                    screenHeightPx = it.height.toFloat()
                }
                .trackPointerCount { pointerCount = it }
                .filmstripGesture(
                    enabled = atFit && !inPip && !isExiting && !isPredictiveActive && enterProgress.value >= 0.85f,
                    screenHeightPx = screenHeightPx,
                    openInfo = onOpenInfo,
                    onPose = { dismissPose = it },
                    onDragActive = { active ->
                        dismissing = active
                        if (active && enterProgress.value < 1f) {
                            scope.launch { enterProgress.snapTo(1f) }
                        }
                    },
                    onClose = { finalPose -> performDismiss(finalPose) },
                ),
        ) {
            val bakePose = isExiting || isPredictiveActive || dismissing
            CompositionLocalProvider(
                LocalViewerUserZoom provides { reported -> userZoom = reported },
                LocalDismissPose provides activePose,
                LocalBakeDismissPose provides bakePose,
            ) {
                val cornerRadiusPx = if (originCornerDp > 0f) {
                    with(density) { originCornerDp.dp.toPx() } / activePose.scale.coerceAtLeast(0.1f)
                } else {
                    0f
                }
                val hasCrop = (activeTargetCropW < screenWidthPx - 1f || activeTargetCropH < screenHeightPx - 1f || cornerRadiusPx > 0.5f) && activeClipFraction > 0.001f
                val hasTransform = activePose != DismissPoseRest || kotlin.math.abs(infoOffsetY) > 0.5f || hasCrop
                HorizontalPager(
                    state = pagerState,
                    pageSpacing = ViewerMotion.PAGE_GAP_DP.dp,
                    userScrollEnabled = atFit && pointerCount < 2 && !dismissing && !isExiting && !isPredictiveActive && enterProgress.value >= 0.85f,
                    flingBehavior = viewerPagerFlingBehavior(pagerState),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!hasTransform) {
                                Modifier
                            } else {
                                Modifier.graphicsLayer {
                                    scaleX = activePose.scale
                                    scaleY = activePose.scale
                                    translationX = activePose.translationX
                                    translationY = activePose.translationY + infoOffsetY
                                    rotationZ = activePose.rotationZ
                                    alpha = 1f
                                    transformOrigin = TransformOrigin(activePose.pivotFractionX, activePose.pivotFractionY)
                                    if (hasCrop) {
                                        clip = true
                                        shape = MorphCropShape(
                                            fraction = activeClipFraction,
                                            targetCropWidth = activeTargetCropW,
                                            targetCropHeight = activeTargetCropH,
                                            cornerRadiusPx = cornerRadiusPx,
                                        )
                                    }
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
                        val animatedFrame = animatedController?.takeIf {
                            page == pagerState.currentPage && atFit && !dismissing && !isExiting && !isPredictiveActive
                        }
                        Box(Modifier.fillMaxSize()) {
                            if (animatedFrame != null && animatedFrame.coversPhoto) {
                                AnimatedMediaPageOverlay(controller = animatedFrame)
                            }
                            image(
                                item,
                                Modifier
                                    .fillMaxSize()
                                    .then(if (animatedFrame?.coversPhoto == true) Modifier.alpha(0f) else Modifier),
                                shareKey,
                                onToggleChrome,
                            )
                            if (animatedFrame != null && !animatedFrame.coversPhoto) {
                                AnimatedMediaPageOverlay(controller = animatedFrame)
                            }
                        }
                    }
                }
            }
            if (showChrome) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp)
                        .graphicsLayer { alpha = activeChromeAlpha.coerceIn(0f, 1f) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (pageItem.isVideo) {
                        VideoControls(
                            player = player,
                            isMuted = videoMuted,
                            onToggleMute = onToggleMute,
                        )
                    } else if (animatedController != null) {
                        AnimatedMediaControlsBar(controller = animatedController)
                    }
                    ViewerBottomBar(
                        item = pageItem,
                        hasOnlinePc = hasOnlinePc,
                        quickActions = quickActions,
                        hasOverflow = overflowActions.isNotEmpty(),
                        onShare = { onShare(pageItem.id) },
                        onFavorite = { onFavourite(pageItem.id) },
                        onDelete = { onDelete(pageItem) },
                        onCopy = { onCopy(pageItem) },
                        onMove = { onMove(pageItem.id) },
                        onEdit = { onEdit(pageItem) },
                        onSetAs = { onSetAs(pageItem) },
                        onInfo = { onOpenInfo?.invoke() },
                        onRename = { onRename(pageItem.id) },
                        onCopyJson = { onCopyJson(pageItem) },
                        onClearTags = { onClearTags(pageItem) },
                        onTagOnPc = { onTagOnPc(pageItem) },
                        onMore = { onMore?.invoke() },
                        moreMenu = moreMenu,
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerBottomBar(
    item: MediaItem,
    hasOnlinePc: Boolean,
    quickActions: List<String>,
    hasOverflow: Boolean,
    onShare: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onEdit: () -> Unit,
    onSetAs: () -> Unit,
    onInfo: () -> Unit,
    onRename: () -> Unit,
    onCopyJson: () -> Unit,
    onClearTags: () -> Unit,
    onTagOnPc: () -> Unit,
    onMore: () -> Unit,
    moreMenu: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color(0xCC1E1E1E),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            quickActions.forEach { action ->
                when (action) {
                    "share" -> {
                        IconButton(onClick = onShare) {
                            Icon(
                                Icons.Outlined.Share,
                                contentDescription = stringResource(UiR.string.action_share),
                                tint = Color.White,
                            )
                        }
                    }
                    "favorite" -> {
                        ViewerFavoriteButton(
                            isFavorite = item.isFavorite,
                            onClick = onFavorite,
                        )
                    }
                    "delete" -> {
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(UiR.string.action_delete),
                                tint = Color.White,
                            )
                        }
                    }
                    "copy" -> {
                        if (!item.isVideo) {
                            IconButton(onClick = onCopy) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = stringResource(UiR.string.action_copy),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                    "move" -> {
                        IconButton(onClick = onMove) {
                            Icon(
                                Icons.AutoMirrored.Outlined.DriveFileMove,
                                contentDescription = stringResource(UiR.string.action_move),
                                tint = Color.White,
                            )
                        }
                    }
                    "edit" -> {
                        IconButton(onClick = onEdit) {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.action_edit),
                                tint = Color.White,
                            )
                        }
                    }
                    "set_as" -> {
                        IconButton(onClick = onSetAs) {
                            Icon(
                                Icons.Outlined.Wallpaper,
                                contentDescription = stringResource(R.string.action_set_as),
                                tint = Color.White,
                            )
                        }
                    }
                    "info" -> {
                        IconButton(onClick = onInfo) {
                            Icon(
                                Icons.Outlined.Info,
                                contentDescription = stringResource(UiR.string.action_info_tags),
                                tint = Color.White,
                            )
                        }
                    }
                    "rename" -> {
                        IconButton(onClick = onRename) {
                            Icon(
                                Icons.Outlined.DriveFileRenameOutline,
                                contentDescription = stringResource(UiR.string.action_rename),
                                tint = Color.White,
                            )
                        }
                    }
                    "copy_json" -> {
                        IconButton(onClick = onCopyJson) {
                            Icon(
                                Icons.Outlined.DataObject,
                                contentDescription = stringResource(R.string.tag_copy_json),
                                tint = Color.White,
                            )
                        }
                    }
                    "clear_tags" -> {
                        IconButton(onClick = onClearTags) {
                            Icon(
                                Icons.Outlined.DeleteSweep,
                                contentDescription = stringResource(R.string.tag_clear_tags),
                                tint = Color.White,
                            )
                        }
                    }
                    UserPreferences.ACTION_TAG_ON_PC -> {
                        if (hasOnlinePc && !item.isVideo && !item.isTrashed) {
                            IconButton(onClick = onTagOnPc) {
                                Icon(
                                    Icons.Outlined.Computer,
                                    contentDescription = stringResource(R.string.tag_with_pc),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }
            if (hasOverflow) {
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
}

@Composable
private fun ViewerFavoriteButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val tint by animateColorAsState(
        targetValue = if (isFavorite) Color(0xFFFF5252) else Color.White,
        animationSpec = tween(durationMillis = 200),
        label = "favorite_tint",
    )

    IconButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            coroutineScope.launch {
                scale.snapTo(1f)
                scale.animateTo(
                    targetValue = 1.35f,
                    animationSpec = tween(durationMillis = 100, easing = LinearOutSlowInEasing),
                )
                scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
            onClick()
        },
        modifier = modifier,
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = stringResource(UiR.string.action_favourite),
            tint = tint,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        )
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
    hideTitle: Boolean = false,
    content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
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
                    if (!hideTitle) {
                        Text(
                            text = title,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        content = content,
    )
}
