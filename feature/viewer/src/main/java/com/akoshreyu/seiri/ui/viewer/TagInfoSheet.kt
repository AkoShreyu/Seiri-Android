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

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.data.CategorizedTagSuggestions
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.SidecarSaveResult
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.db.TagSuggestion
import com.akoshreyu.seiri.tags.ParsedSidecar
import com.akoshreyu.seiri.tags.SidecarDocument
import com.akoshreyu.seiri.tags.SidecarFiles
import com.akoshreyu.seiri.tags.SidecarSerializer
import com.akoshreyu.seiri.tags.TagCategory
import com.akoshreyu.seiri.tags.TagEntry
import com.akoshreyu.seiri.tags.TagLabel
import com.akoshreyu.seiri.tags.TagNormalizer
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.SeiriLoadingIndicator
import com.akoshreyu.seiri.viewer.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

data class TagSheetUiState(
    val loading: Boolean = true,
    val saving: Boolean = false,
    val hasSidecar: Boolean = false,
    val editing: Boolean = false,
    val baselineDocument: SidecarDocument = SidecarDocument.EMPTY,
    val draftDocument: SidecarDocument = SidecarDocument.EMPTY,
    val query: String = "",
    val existingSuggestions: List<TagSuggestion> = emptyList(),
    val referenceSuggestions: List<TagSuggestion> = emptyList(),
) {
    val activeDocument: SidecarDocument get() = if (editing) draftDocument else baselineDocument
    val isDirty: Boolean get() = editing && draftDocument != baselineDocument
    val tagCount: Int get() = activeDocument.effectiveTagCount
    val rating: String? get() = activeDocument.effectiveRating
    val ratingConfidence: Double? get() = activeDocument.effectiveRatingConfidence
    val ratingIsManual: Boolean get() = activeDocument.ratingIsManual
    fun tagsFor(category: String): List<TagLabel> = activeDocument.effectiveTags(category)
}

sealed interface TagSheetEvent {
    data class Deleted(val name: String, val previousText: String) : TagSheetEvent
    data object Saved : TagSheetEvent
    data object CaptionSaved : TagSheetEvent
    data object CaptionDeleted : TagSheetEvent
    data object Conflict : TagSheetEvent
    data object WriteFailed : TagSheetEvent
    data object UnknownRating : TagSheetEvent
}

/** Delete Undo is the viewer snackbar. The sheet's own snackbar cannot restore the sidecar. */
internal enum class TagUndoHost { Viewer, Sheet }

internal fun tagUndoHost(event: TagSheetEvent): TagUndoHost = when (event) {
    is TagSheetEvent.Deleted -> TagUndoHost.Viewer
    TagSheetEvent.Saved,
    TagSheetEvent.CaptionSaved,
    TagSheetEvent.CaptionDeleted,
    TagSheetEvent.Conflict,
    TagSheetEvent.WriteFailed,
    TagSheetEvent.UnknownRating,
    -> TagUndoHost.Sheet
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
class TagInfoViewModel(
    private val repository: MediaRepository,
    private val item: MediaItem,
) : ViewModel() {
    private val writes = Mutex()
    private val draft = MutableStateFlow("")
    private val targetCategory = MutableStateFlow<String?>(null)
    private val eventsChannel = Channel<TagSheetEvent>(capacity = Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private val _state = MutableStateFlow(TagSheetUiState())
    val state: StateFlow<TagSheetUiState> = _state.asStateFlow()
    private val documentKeys = _state
        .map { it.activeDocument }
        .distinctUntilChanged()

    init {
        viewModelScope.launch {
            combine(
                draft.debounce { raw -> if (raw.isBlank()) 0L else SUGGEST_DEBOUNCE_MS },
                targetCategory,
                documentKeys,
            ) { raw, category, _ -> raw to category }.mapLatest { (raw, category) ->
                raw to suggestionsFor(raw, category)
            }.collect { (raw, suggestions) ->
                _state.update { current ->
                    if (current.query != raw) {
                        current
                    } else {
                        current.copy(
                            existingSuggestions = suggestions.existing,
                            referenceSuggestions = suggestions.reference,
                        )
                    }
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            writes.withLock {
                val loaded = repository.loadSidecar(sidecarMediaPath())
                applyDisk(loaded.parsed, loaded.hasFile)
            }
        }
    }

    fun enterEditMode() {
        _state.update {
            if (it.editing) it else it.copy(editing = true, draftDocument = it.baselineDocument)
        }
    }

    fun discardAndExitEditMode() {
        _state.update {
            it.copy(editing = false, draftDocument = it.baselineDocument)
        }
    }

    fun resetDraft() {
        _state.update {
            if (!it.editing) it else it.copy(draftDocument = it.baselineDocument)
        }
    }

    fun saveDraft() {
        val snapshot = _state.value
        if (snapshot.saving || !snapshot.editing) return
        if (!snapshot.isDirty) {
            _state.update { it.copy(editing = false) }
            return
        }
        val text = SidecarSerializer.serialize(snapshot.draftDocument)
        viewModelScope.launch {
            writes.withLock {
                _state.update { it.copy(saving = true) }
                when (val result = repository.saveSidecar(item.id, sidecarMediaPath(), text)) {
                    is SidecarSaveResult.Saved -> {
                        applyDisk(result.parsed, result.stat.exists, exitEdit = true)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.Saved)
                    }
                    is SidecarSaveResult.Conflict -> {
                        applyDisk(result.parsed, result.stat.exists, exitEdit = true)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.Conflict)
                    }
                    SidecarSaveResult.Failed -> {
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.WriteFailed)
                    }
                }
            }
        }
    }

    fun onQueryChange(value: String, category: String? = null) {
        _state.update { it.copy(query = value) }
        targetCategory.value = category
        draft.value = value
    }

    fun addBatch(entries: List<TagEntry>) {
        if (entries.isEmpty()) return
        if (_state.value.editing) {
            _state.update { current ->
                var next = current.draftDocument
                for (entry in entries) {
                    next = next.add(entry.category, listOf(entry.name))
                }
                current.copy(draftDocument = next)
            }
            clearQuery()
            return
        }
        var updated = _state.value.baselineDocument
        for (entry in entries) {
            updated = updated.add(entry.category, listOf(entry.name))
        }
        if (updated == _state.value.baselineDocument) {
            clearQuery()
            return
        }
        writeImmediate(SidecarSerializer.serialize(updated), clearSearch = true)
    }

    fun updateRating(newRating: String?) {
        if (_state.value.editing) {
            _state.update { current ->
                current.copy(draftDocument = current.draftDocument.setRating(newRating))
            }
            return
        }
        val current = _state.value.baselineDocument
        val updated = current.setRating(newRating)
        if (updated == current) return
        writeImmediate(SidecarSerializer.serialize(updated), clearSearch = false)
    }

    fun delete(category: String, name: String) {
        if (_state.value.editing) {
            _state.update { current ->
                current.copy(draftDocument = current.draftDocument.remove(category, name))
            }
            return
        }
        viewModelScope.launch {
            writes.withLock {
                val previous = repository.loadSidecar(sidecarMediaPath()).text ?: return@withLock
                val current = _state.value.baselineDocument
                val updated = current.remove(category, name)
                if (updated == current) return@withLock
                _state.update { it.copy(saving = true) }
                val serialized = SidecarSerializer.serialize(updated)
                when (val result = repository.saveSidecar(item.id, sidecarMediaPath(), serialized)) {
                    is SidecarSaveResult.Saved -> {
                        applyDisk(result.parsed, result.stat.exists)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.Deleted(name, previous))
                    }
                    is SidecarSaveResult.Conflict -> {
                        applyDisk(result.parsed, result.stat.exists)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.Conflict)
                    }
                    SidecarSaveResult.Failed -> {
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.WriteFailed)
                    }
                }
            }
        }
    }

    /** Creates or updates `captions["manual"]`, keeping any existing AI caption entries untouched. */
    fun saveCaption(text: String) {
        val now = Instant.now().toString()
        if (_state.value.editing) {
            _state.update { current ->
                current.copy(
                    draftDocument = current.draftDocument.upsertCaption(
                        modelId = SidecarDocument.MANUAL_CAPTION_KEY,
                        text = text,
                        updatedAt = now,
                    ),
                )
            }
            return
        }
        viewModelScope.launch {
            writes.withLock {
                val current = _state.value.baselineDocument
                val updated = current.upsertCaption(
                    modelId = SidecarDocument.MANUAL_CAPTION_KEY,
                    text = text,
                    updatedAt = now,
                )
                if (updated == current) return@withLock
                _state.update { it.copy(saving = true) }
                val serialized = SidecarSerializer.serialize(updated)
                when (val result = repository.saveSidecar(item.id, sidecarMediaPath(), serialized)) {
                    is SidecarSaveResult.Saved -> {
                        applyDisk(result.parsed, result.stat.exists)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(if (text.isBlank()) TagSheetEvent.CaptionDeleted else TagSheetEvent.CaptionSaved)
                    }
                    is SidecarSaveResult.Conflict -> {
                        applyDisk(result.parsed, result.stat.exists)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.Conflict)
                    }
                    SidecarSaveResult.Failed -> {
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.WriteFailed)
                    }
                }
            }
        }
    }

    /** Removes only the caption entry for [modelId]; deletes `.seiri.json` only if nothing else remains. */
    fun deleteCaption(modelId: String) {
        if (_state.value.editing) {
            _state.update { current ->
                current.copy(draftDocument = current.draftDocument.removeCaption(modelId))
            }
            return
        }
        viewModelScope.launch {
            writes.withLock {
                val current = _state.value.baselineDocument
                val updated = current.removeCaption(modelId)
                if (updated == current) return@withLock
                _state.update { it.copy(saving = true) }
                val serialized = SidecarSerializer.serialize(updated)
                when (val result = repository.saveSidecar(item.id, sidecarMediaPath(), serialized)) {
                    is SidecarSaveResult.Saved -> {
                        applyDisk(result.parsed, result.stat.exists)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.CaptionDeleted)
                    }
                    is SidecarSaveResult.Conflict -> {
                        applyDisk(result.parsed, result.stat.exists)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.Conflict)
                    }
                    SidecarSaveResult.Failed -> {
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.WriteFailed)
                    }
                }
            }
        }
    }

    private fun writeImmediate(text: String, clearSearch: Boolean) {
        viewModelScope.launch {
            writes.withLock {
                _state.update { it.copy(saving = true) }
                when (val result = repository.saveSidecar(item.id, sidecarMediaPath(), text)) {
                    is SidecarSaveResult.Saved -> {
                        applyDisk(result.parsed, result.stat.exists)
                        if (clearSearch) clearQuery()
                        _state.update { it.copy(saving = false) }
                    }
                    is SidecarSaveResult.Conflict -> {
                        applyDisk(result.parsed, result.stat.exists)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.Conflict)
                    }
                    SidecarSaveResult.Failed -> {
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.WriteFailed)
                    }
                }
            }
        }
    }

    private suspend fun suggestionsFor(
        raw: String,
        forcedCategory: String? = null,
    ): CategorizedTagSuggestions {
        val category = forcedCategory ?: return CategorizedTagSuggestions()
        val prefix = TagNormalizer.normalize(raw)
        val owned = ownedNames(category)
        return repository.suggestCategorizedTags(
            category = category,
            prefix = prefix,
            excludedNames = owned,
        )
    }

    private fun ownedNames(category: String): Set<String> = when {
        category == TagCategory.RATING -> setOfNotNull(_state.value.rating)
        TagCategory.isTagCategory(category) -> _state.value.tagsFor(category).mapTo(HashSet()) { it.name }
        else -> emptySet()
    }

    /** Trash renames the photo. The tag file stays under the original name. */
    private fun sidecarMediaPath(): String = SidecarFiles.originalMediaPath(item.path, item.sidecarPath)

    private fun applyDisk(parsed: ParsedSidecar, hasFile: Boolean, exitEdit: Boolean = false) {
        val doc = SidecarDocument.fromParsed(parsed)
        _state.update {
            val nextEditing = if (exitEdit) false else it.editing
            it.copy(
                loading = false,
                hasSidecar = hasFile,
                editing = nextEditing,
                baselineDocument = doc,
                draftDocument = if (nextEditing) it.draftDocument else doc,
            )
        }
    }

    private fun clearQuery() {
        draft.value = ""
        _state.update {
            it.copy(
                query = "",
                existingSuggestions = emptyList(),
                referenceSuggestions = emptyList(),
            )
        }
    }

    companion object {
        private const val SUGGEST_DEBOUNCE_MS = 200L

        fun factory(repository: MediaRepository, item: MediaItem): ViewModelProvider.Factory = viewModelFactory {
            initializer { TagInfoViewModel(repository, item) }
        }
    }
}

/**
 * Sorts tags for display. In confidence mode, higher scores come first, `null` scores come last,
 * and ties break alphabetically (case-insensitive).
 */
internal fun sortTagsForDisplay(tags: List<TagLabel>, sortMode: String): List<TagLabel> =
    if (sortMode == UserPreferences.TAG_SORT_CONFIDENCE) {
        tags.sortedWith(
            compareByDescending<TagLabel> { it.confidence != null }
                .thenByDescending { it.confidence ?: Double.NEGATIVE_INFINITY }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
    } else {
        tags.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

/**
 * Greedily packs adjacent sections onto the same horizontal row when their natural widths plus
 * [horizontalGap] fit within [maxWidth]. Oversized sections occupy their own row.
 */
internal fun computeAdaptiveSectionRows(
    widths: List<Int>,
    maxWidth: Int,
    horizontalGap: Int,
): List<List<Int>> {
    if (widths.isEmpty()) return emptyList()
    val rows = ArrayList<List<Int>>()
    var currentRow = ArrayList<Int>()
    var usedWidth = 0
    for (index in widths.indices) {
        val w = widths[index].coerceAtMost(maxWidth)
        if (currentRow.isEmpty()) {
            currentRow.add(index)
            usedWidth = w
        } else if (usedWidth + horizontalGap + w <= maxWidth) {
            currentRow.add(index)
            usedWidth += horizontalGap + w
        } else {
            rows.add(currentRow)
            currentRow = ArrayList()
            currentRow.add(index)
            usedWidth = w
        }
    }
    if (currentRow.isNotEmpty()) rows.add(currentRow)
    return rows
}

@Composable
fun TagInfoSheet(
    item: MediaItem,
    onDismiss: () -> Unit,
    restoreGeneration: Int,
    onDeleted: (message: String, actionLabel: String, previousText: String) -> Unit,
    onSearchTag: (category: String, name: String, everywhere: Boolean) -> Unit,
    onRename: () -> Unit = {},
    hideFilename: Boolean = false,
    confidenceStyle: String = UserPreferences.CONFIDENCE_PERCENT,
    confidenceVisible: Boolean = true,
    tagSort: String = UserPreferences.TAG_SORT_ALPHA,
    infoCardPosition: String = UserPreferences.INFO_CARD_BOTTOM,
    onToggleConfidenceVisible: () -> Unit = {},
    onToggleTagSort: () -> Unit = {},
) {
    val repository = LocalSeiriGraph.current.repository
    val viewModel: TagInfoViewModel = viewModel(
        key = "tags:${item.id}",
        factory = TagInfoViewModel.factory(repository, item),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingEvent by remember { mutableStateOf<TagSheetEvent?>(null) }
    var discardConfirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(item.id) { viewModel.refresh() }
    LaunchedEffect(restoreGeneration) {
        if (restoreGeneration > 0) viewModel.refresh()
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { pendingEvent = it }
    }

    val event = pendingEvent
    if (event != null) {
        when (tagUndoHost(event)) {
            TagUndoHost.Viewer -> {
                val deleted = event as TagSheetEvent.Deleted
                val message = stringResource(R.string.tag_deleted, deleted.name)
                val action = stringResource(R.string.tag_undo)
                val previous = deleted.previousText
                LaunchedEffect(event) {
                    onDeleted(message, action, previous)
                    pendingEvent = null
                }
            }
            TagUndoHost.Sheet -> {
                val message = when (event) {
                    TagSheetEvent.Saved -> stringResource(R.string.save)
                    TagSheetEvent.CaptionSaved -> stringResource(R.string.caption_saved)
                    TagSheetEvent.CaptionDeleted -> stringResource(R.string.caption_deleted)
                    TagSheetEvent.Conflict -> stringResource(R.string.tag_conflict)
                    TagSheetEvent.WriteFailed -> stringResource(R.string.tag_write_failed)
                    TagSheetEvent.UnknownRating -> stringResource(R.string.tag_bad_rating)
                    is TagSheetEvent.Deleted -> error("delete undo is shown by the viewer")
                }
                LaunchedEffect(event) {
                    snackbarHostState.showSnackbar(message)
                    pendingEvent = null
                }
            }
        }
    }

    val requestDismiss: () -> Unit = {
        if (state.isDirty) {
            discardConfirmAction = {
                viewModel.discardAndExitEditMode()
                onDismiss()
            }
        } else {
            onDismiss()
        }
    }

    val requestToggleEdit: () -> Unit = {
        if (state.editing) {
            if (state.isDirty) {
                discardConfirmAction = { viewModel.discardAndExitEditMode() }
            } else {
                viewModel.discardAndExitEditMode()
            }
        } else {
            viewModel.enterEditMode()
        }
    }

    val context = LocalContext.current
    InfoSheetHost(onDismiss = requestDismiss) { scrollState ->
        Box(Modifier.fillMaxSize()) {
            TagInfoContent(
                item = item,
                state = state,
                scrollState = scrollState,
                hideFilename = hideFilename,
                effectiveConfidenceStyle = if (confidenceVisible) confidenceStyle else UserPreferences.CONFIDENCE_HIDDEN,
                confidenceVisible = confidenceVisible,
                tagSort = tagSort,
                infoCardPosition = infoCardPosition,
                onToggleConfidenceVisible = onToggleConfidenceVisible,
                onToggleTagSort = onToggleTagSort,
                onToggleEdit = requestToggleEdit,
                onResetDraft = viewModel::resetDraft,
                onSaveDraft = viewModel::saveDraft,
                onQueryChange = viewModel::onQueryChange,
                onAddBatch = viewModel::addBatch,
                onUpdateRating = viewModel::updateRating,
                onDelete = viewModel::delete,
                onSaveCaption = viewModel::saveCaption,
                onDeleteCaption = viewModel::deleteCaption,
                onCopy = { copyTag(context, it) },
                onSearchTag = onSearchTag,
                onRename = onRename,
                onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                modifier = Modifier.fillMaxSize(),
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
            )
        }
    }

    val pendingDiscard = discardConfirmAction
    if (pendingDiscard != null) {
        AlertDialog(
            onDismissRequest = { discardConfirmAction = null },
            title = { Text(stringResource(R.string.tag_discard_title)) },
            text = { Text(stringResource(R.string.tag_discard_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        discardConfirmAction = null
                        pendingDiscard()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.tag_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { discardConfirmAction = null }) {
                    Text(stringResource(R.string.tag_keep_editing))
                }
            },
        )
    }
}

private enum class DrawerSection { RATING, ARTIST, CHARACTER, FRANCHISE, GENERAL, META }

@Composable
private fun TagInfoContent(
    item: MediaItem,
    state: TagSheetUiState,
    scrollState: ScrollState,
    hideFilename: Boolean,
    effectiveConfidenceStyle: String,
    confidenceVisible: Boolean,
    tagSort: String,
    infoCardPosition: String,
    onToggleConfidenceVisible: () -> Unit,
    onToggleTagSort: () -> Unit,
    onToggleEdit: () -> Unit,
    onResetDraft: () -> Unit,
    onSaveDraft: () -> Unit,
    onQueryChange: (String, String?) -> Unit,
    onAddBatch: (List<TagEntry>) -> Unit,
    onUpdateRating: (String?) -> Unit,
    onDelete: (String, String) -> Unit,
    onSaveCaption: (String) -> Unit,
    onDeleteCaption: (String) -> Unit,
    onCopy: (String) -> Unit,
    onSearchTag: (category: String, name: String, everywhere: Boolean) -> Unit,
    onRename: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editingCaption by remember { mutableStateOf<CaptionEditTarget?>(null) }
    var pickingRating by remember { mutableStateOf(false) }
    var addingCategory by remember { mutableStateOf<String?>(null) }
    var detailsExpanded by remember { mutableStateOf(false) }
    var showRelativeDate by remember { mutableStateOf(false) }
    var showLastTaggedRelative by remember { mutableStateOf(false) }

    val nameCopiedMsg = stringResource(R.string.name_copied)
    val pathCopiedMsg = stringResource(R.string.path_copied)
    val darkTheme = isSystemInDarkTheme() || MaterialTheme.colorScheme.surface.luminance() < 0.5f

    val doc = state.activeDocument
    val visibleSections = remember(doc, state.editing) {
        buildList {
            if (state.editing || state.rating != null) add(DrawerSection.RATING)
            if (state.editing || state.tagsFor(TagCategory.ARTIST).isNotEmpty()) add(DrawerSection.ARTIST)
            if (state.editing || state.tagsFor(TagCategory.CHARACTER).isNotEmpty()) add(DrawerSection.CHARACTER)
            if (state.editing || state.tagsFor(TagCategory.FRANCHISE).isNotEmpty()) add(DrawerSection.FRANCHISE)
            if (state.editing || state.tagsFor(TagCategory.GENERAL).isNotEmpty()) add(DrawerSection.GENERAL)
            if (state.editing || state.tagsFor(TagCategory.META).isNotEmpty()) add(DrawerSection.META)
        }
    }

    val detailsCard: @Composable () -> Unit = {
        CollapsibleFileDetailsCard(
            item = item,
            document = doc,
            expanded = detailsExpanded,
            hideFilename = hideFilename,
            showRelativeDate = showRelativeDate,
            showLastTaggedRelative = showLastTaggedRelative,
            onToggleExpanded = { detailsExpanded = !detailsExpanded },
            onToggleRelativeDate = { showRelativeDate = !showRelativeDate },
            onToggleLastTaggedRelative = { showLastTaggedRelative = !showLastTaggedRelative },
            onCopyName = {
                copyToClipboard(context, item.displayName)
                onNotify(nameCopiedMsg)
            },
            onCopyPath = {
                copyToClipboard(context, item.path)
                onNotify(pathCopiedMsg)
            },
            onRename = onRename,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = ViewerMotion.SHEET_HEADER_PADDING_DP.dp)
            .navigationBarsPadding()
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (state.loading) {
            Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                SeiriLoadingIndicator()
            }
        } else {
            if (infoCardPosition == UserPreferences.INFO_CARD_TOP) {
                detailsCard()
            }

            // Header bar: Tags (N) + Sort + Confidence % + Edit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.tag_sheet_header, state.tagCount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val isConfSort = tagSort == UserPreferences.TAG_SORT_CONFIDENCE
                    IconButton(
                        onClick = onToggleTagSort,
                        colors = if (isConfSort) {
                            IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                        } else {
                            IconButtonDefaults.iconButtonColors()
                        },
                    ) {
                        Icon(
                            imageVector = if (isConfSort) Icons.AutoMirrored.Outlined.Sort else Icons.Outlined.SortByAlpha,
                            contentDescription = stringResource(
                                if (isConfSort) R.string.tag_sort_confidence else R.string.tag_sort_alpha,
                            ),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onToggleConfidenceVisible,
                        colors = if (confidenceVisible) {
                            IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                        } else {
                            IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Percent,
                            contentDescription = stringResource(R.string.tag_toggle_confidence),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onToggleEdit,
                        colors = if (state.editing) {
                            IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        } else {
                            IconButtonDefaults.iconButtonColors()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.tag_edit_mode),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Edit mode Reset / Save controls
            AnimatedVisibility(visible = state.editing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onResetDraft,
                        enabled = !state.saving && state.isDirty,
                    ) {
                        Text(stringResource(R.string.tag_reset))
                    }
                    Button(
                        onClick = onSaveDraft,
                        enabled = !state.saving,
                    ) {
                        Text(stringResource(R.string.save))
                    }
                }
            }

            // Adaptive grouped tag sections
            if (visibleSections.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_tags_found),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                AdaptiveSectionGrid(
                    horizontalGap = 20.dp,
                    verticalGap = 16.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    for (section in visibleSections) {
                        when (section) {
                            DrawerSection.RATING -> {
                                RatingSectionBlock(
                                    rating = state.rating,
                                    ratingConfidence = state.ratingConfidence,
                                    isManual = state.ratingIsManual,
                                    confidenceStyle = effectiveConfidenceStyle,
                                    palette = tagPalette(TagCategory.RATING, darkTheme),
                                    editing = state.editing,
                                    enabled = !state.saving,
                                    onEditClick = { pickingRating = true },
                                )
                            }
                            DrawerSection.ARTIST -> DrawerCategoryBlock(
                                title = stringResource(R.string.tag_artist),
                                category = TagCategory.ARTIST,
                                addDescription = stringResource(R.string.add_artist_tags_title),
                                tags = sortTagsForDisplay(state.tagsFor(TagCategory.ARTIST), tagSort),
                                confidenceStyle = effectiveConfidenceStyle,
                                palette = tagPalette(TagCategory.ARTIST, darkTheme),
                                editing = state.editing,
                                enabled = !state.saving,
                                onAddClick = { addingCategory = TagCategory.ARTIST },
                                onCopy = onCopy,
                                onAskDelete = { name ->
                                    if (state.editing) onDelete(TagCategory.ARTIST, name)
                                    else pendingDelete = TagCategory.ARTIST to name
                                },
                                onSearchTag = onSearchTag,
                            )
                            DrawerSection.CHARACTER -> DrawerCategoryBlock(
                                title = stringResource(R.string.tag_characters),
                                category = TagCategory.CHARACTER,
                                addDescription = stringResource(R.string.add_character_tags_title),
                                tags = sortTagsForDisplay(state.tagsFor(TagCategory.CHARACTER), tagSort),
                                confidenceStyle = effectiveConfidenceStyle,
                                palette = tagPalette(TagCategory.CHARACTER, darkTheme),
                                editing = state.editing,
                                enabled = !state.saving,
                                onAddClick = { addingCategory = TagCategory.CHARACTER },
                                onCopy = onCopy,
                                onAskDelete = { name ->
                                    if (state.editing) onDelete(TagCategory.CHARACTER, name)
                                    else pendingDelete = TagCategory.CHARACTER to name
                                },
                                onSearchTag = onSearchTag,
                            )
                            DrawerSection.FRANCHISE -> DrawerCategoryBlock(
                                title = stringResource(R.string.tag_franchise),
                                category = TagCategory.FRANCHISE,
                                addDescription = stringResource(R.string.add_franchise_tags_title),
                                tags = sortTagsForDisplay(state.tagsFor(TagCategory.FRANCHISE), tagSort),
                                confidenceStyle = effectiveConfidenceStyle,
                                palette = tagPalette(TagCategory.FRANCHISE, darkTheme),
                                editing = state.editing,
                                enabled = !state.saving,
                                onAddClick = { addingCategory = TagCategory.FRANCHISE },
                                onCopy = onCopy,
                                onAskDelete = { name ->
                                    if (state.editing) onDelete(TagCategory.FRANCHISE, name)
                                    else pendingDelete = TagCategory.FRANCHISE to name
                                },
                                onSearchTag = onSearchTag,
                            )
                            DrawerSection.GENERAL -> DrawerCategoryBlock(
                                title = stringResource(R.string.tag_general),
                                category = TagCategory.GENERAL,
                                addDescription = stringResource(R.string.add_tags_title),
                                tags = sortTagsForDisplay(state.tagsFor(TagCategory.GENERAL), tagSort),
                                confidenceStyle = effectiveConfidenceStyle,
                                palette = tagPalette(TagCategory.GENERAL, darkTheme),
                                editing = state.editing,
                                enabled = !state.saving,
                                onAddClick = { addingCategory = TagCategory.GENERAL },
                                onCopy = onCopy,
                                onAskDelete = { name ->
                                    if (state.editing) onDelete(TagCategory.GENERAL, name)
                                    else pendingDelete = TagCategory.GENERAL to name
                                },
                                onSearchTag = onSearchTag,
                            )
                            DrawerSection.META -> DrawerCategoryBlock(
                                title = stringResource(R.string.tag_meta),
                                category = TagCategory.META,
                                addDescription = stringResource(R.string.add_meta_tags_title),
                                tags = sortTagsForDisplay(state.tagsFor(TagCategory.META), tagSort),
                                confidenceStyle = effectiveConfidenceStyle,
                                palette = tagPalette(TagCategory.META, darkTheme),
                                editing = state.editing,
                                enabled = !state.saving,
                                onAddClick = { addingCategory = TagCategory.META },
                                onCopy = onCopy,
                                onAskDelete = { name ->
                                    if (state.editing) onDelete(TagCategory.META, name)
                                    else pendingDelete = TagCategory.META to name
                                },
                                onSearchTag = onSearchTag,
                            )
                        }
                    }
                }
            }

            // Captions & Transcripts sit right above details (hidden when empty outside Edit mode).
            if (state.editing || doc.captions.isNotEmpty()) {
                CaptionsBlock(
                    captions = doc.captions,
                    showAdd = state.editing,
                    enabled = !state.saving,
                    onAddCaption = { editingCaption = CaptionEditTarget(null, "") },
                    onEditCaption = { modelId, text -> editingCaption = CaptionEditTarget(modelId, text) },
                    onCopy = onCopy,
                    onNotify = onNotify,
                )
            }
            if (doc.transcripts.isNotEmpty()) {
                TranscriptsBlock(
                    transcripts = doc.transcripts,
                    onCopy = onCopy,
                    onNotify = onNotify,
                )
            }

            if (infoCardPosition != UserPreferences.INFO_CARD_TOP) {
                detailsCard()
            }
        }
    }

    val activeCategory = addingCategory
    if (activeCategory != null) {
        val modalTitle = when (activeCategory) {
            TagCategory.ARTIST -> stringResource(R.string.add_artist_tags_title)
            TagCategory.FRANCHISE -> stringResource(R.string.add_franchise_tags_title)
            TagCategory.CHARACTER -> stringResource(R.string.add_character_tags_title)
            TagCategory.META -> stringResource(R.string.add_meta_tags_title)
            else -> stringResource(R.string.add_tags_title)
        }
        AddTagModal(
            title = modalTitle,
            query = state.query,
            ownedTags = remember(state.activeDocument, activeCategory) {
                state.tagsFor(activeCategory).mapTo(HashSet()) { it.name }
            },
            onQueryChange = { q -> onQueryChange(q, activeCategory) },
            existingSuggestions = state.existingSuggestions,
            referenceSuggestions = state.referenceSuggestions,
            onDismiss = {
                addingCategory = null
                onQueryChange("", null)
            },
            onSave = { selectedTagNames ->
                addingCategory = null
                onQueryChange("", null)
                val entries = selectedTagNames.map { TagEntry(activeCategory, it) }
                onAddBatch(entries)
            },
        )
    }

    val captionTarget = editingCaption
    if (captionTarget != null) {
        CaptionEditorDialog(
            target = captionTarget,
            onDismiss = { editingCaption = null },
            onSave = { newText ->
                editingCaption = null
                onSaveCaption(newText)
            },
            onDelete = captionTarget.sourceModelId?.let { modelId ->
                {
                    editingCaption = null
                    onDeleteCaption(modelId)
                }
            },
        )
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.tag_delete_title)) },
            text = { Text(stringResource(R.string.tag_delete_body, toDelete.second)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        onDelete(toDelete.first, toDelete.second)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.tag_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.tag_cancel))
                }
            },
        )
    }

    if (pickingRating) {
        AlertDialog(
            onDismissRequest = { pickingRating = false },
            title = { Text(stringResource(R.string.tag_pick_rating)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (rating in RATINGS) {
                        TextButton(
                            onClick = {
                                pickingRating = false
                                onUpdateRating(rating)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = ratingLabel(rating),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (state.rating == rating) FontWeight.Bold else FontWeight.Normal,
                                color = if (state.rating == rating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    if (state.rating != null) {
                        TextButton(
                            onClick = {
                                pickingRating = false
                                onUpdateRating(null)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.tag_clear_rating),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickingRating = false }) {
                    Text(stringResource(R.string.tag_cancel))
                }
            },
        )
    }
}

@Composable
private fun AdaptiveSectionGrid(
    horizontalGap: androidx.compose.ui.unit.Dp,
    verticalGap: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val hGap = horizontalGap.roundToPx()
        val vGap = verticalGap.roundToPx()
        val childConstraints = Constraints(
            minWidth = 0,
            maxWidth = maxWidth,
            minHeight = 0,
            maxHeight = Constraints.Infinity,
        )
        val placeables = measurables.map { it.measure(childConstraints) }
        val rows = computeAdaptiveSectionRows(placeables.map { it.width }, maxWidth, hGap)
        val rowHeights = rows.map { row -> row.maxOf { placeables[it].height } }
        val totalHeight = if (rowHeights.isEmpty()) 0 else rowHeights.sum() + vGap * (rowHeights.size - 1)
        layout(width = maxWidth, height = totalHeight) {
            var y = 0
            for (r in rows.indices) {
                val row = rows[r]
                val rowHeight = rowHeights[r]
                var x = 0
                val extraPerItem = if (row.size > 1) {
                    val used = row.sumOf { placeables[it].width } + hGap * (row.size - 1)
                    ((maxWidth - used) / row.size).coerceAtLeast(0)
                } else {
                    0
                }
                for (idx in row) {
                    val placeable = placeables[idx]
                    placeable.placeRelative(x = x, y = y)
                    x += placeable.width + hGap + extraPerItem
                }
                y += rowHeight + vGap
            }
        }
    }
}

private data class TagChipPalette(
    val container: Color,
    val border: Color,
    val content: Color,
)

private fun tagPalette(category: String, darkTheme: Boolean): TagChipPalette = if (darkTheme) {
    when (category) {
        TagCategory.RATING -> TagChipPalette(Color(0xFF3D1C2E), Color(0xFF9E4472), Color(0xFFFFD6EA))
        TagCategory.ARTIST -> TagChipPalette(Color(0xFF3F1B1D), Color(0xFFA63D42), Color(0xFFFFD9DB))
        TagCategory.CHARACTER -> TagChipPalette(Color(0xFF163B22), Color(0xFF359954), Color(0xFFD4FFE0))
        TagCategory.FRANCHISE -> TagChipPalette(Color(0xFF2E1B42), Color(0xFF7D48B5), Color(0xFFEBDCFF))
        TagCategory.META -> TagChipPalette(Color(0xFF3F2E14), Color(0xFFA8792A), Color(0xFFFFEBC2))
        else -> TagChipPalette(Color(0xFF15344B), Color(0xFF3E89C2), Color(0xFFD6EEFF))
    }
} else {
    when (category) {
        TagCategory.RATING -> TagChipPalette(Color(0xFFFCE7F3), Color(0xFFBE185D), Color(0xFF701A43))
        TagCategory.ARTIST -> TagChipPalette(Color(0xFFFEE2E2), Color(0xFFDC2626), Color(0xFF7F1D1D))
        TagCategory.CHARACTER -> TagChipPalette(Color(0xFFDCFCE7), Color(0xFF16A34A), Color(0xFF14532D))
        TagCategory.FRANCHISE -> TagChipPalette(Color(0xFFF3E8FF), Color(0xFF9333EA), Color(0xFF4C1D95))
        TagCategory.META -> TagChipPalette(Color(0xFFFEF3C7), Color(0xFFD97706), Color(0xFF78350F))
        else -> TagChipPalette(Color(0xFFE0F2FE), Color(0xFF0284C7), Color(0xFF0C4A6E))
    }
}

@Composable
private fun RatingSectionBlock(
    rating: String?,
    ratingConfidence: Double?,
    isManual: Boolean,
    confidenceStyle: String,
    palette: TagChipPalette,
    editing: Boolean,
    enabled: Boolean,
    onEditClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.tag_rating),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (editing) {
                Surface(
                    onClick = onEditClick,
                    enabled = enabled,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(22.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (rating == null) Icons.Filled.Add else Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.edit_rating),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
        if (rating != null) {
            val scoreText = formatConfidenceText(ratingConfidence, confidenceStyle)
            val showBar = ratingConfidence != null && confidenceStyle == UserPreferences.CONFIDENCE_BAR
            Surface(
                onClick = onEditClick,
                enabled = enabled && editing,
                shape = CircleShape,
                color = palette.container,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.defaultMinSize(minHeight = 32.dp),
            ) {
                Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isManual) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.tag_manual),
                                tint = palette.content,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        Text(
                            text = ratingLabel(rating),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.content,
                            maxLines = 1,
                        )
                        if (scoreText != null) {
                            Text(
                                text = scoreText,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.content.copy(alpha = 0.8f),
                            )
                        }
                    }
                    if (showBar) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratingConfidence.toFloat().coerceIn(0f, 1f))
                                .height(2.5.dp)
                                .background(palette.border),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerCategoryBlock(
    title: String,
    category: String,
    addDescription: String,
    tags: List<TagLabel>,
    confidenceStyle: String,
    palette: TagChipPalette,
    editing: Boolean,
    enabled: Boolean,
    onAddClick: () -> Unit,
    onCopy: (String) -> Unit,
    onAskDelete: (String) -> Unit,
    onSearchTag: (category: String, name: String, everywhere: Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (editing) {
                Surface(
                    onClick = onAddClick,
                    enabled = enabled,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(22.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = addDescription,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (tag in tags) {
                    key(tag.name) {
                        TagPillChip(
                            tag = tag,
                            palette = palette,
                            confidenceStyle = confidenceStyle,
                            enabled = enabled,
                            onCopy = { onCopy(tag.name) },
                            onDelete = { onAskDelete(tag.name) },
                            onSearchAlbum = { onSearchTag(category, tag.name, false) },
                            onSearchEverywhere = { onSearchTag(category, tag.name, true) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TagPillChip(
    tag: TagLabel,
    palette: TagChipPalette,
    confidenceStyle: String,
    enabled: Boolean,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onSearchAlbum: () -> Unit,
    onSearchEverywhere: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val scoreText = formatConfidenceText(tag.confidence, confidenceStyle)
    val showBar = tag.confidence != null && confidenceStyle == UserPreferences.CONFIDENCE_BAR
    Box {
        Surface(
            onClick = { open = true },
            enabled = enabled,
            shape = CircleShape,
            color = palette.container,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .defaultMinSize(minHeight = 32.dp)
                .widthIn(max = 360.dp),
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (tag.isManual) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.tag_manual),
                            tint = palette.content,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = tag.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = palette.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (scoreText != null) {
                        Text(
                            text = scoreText,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.content.copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                    }
                }
                if (showBar) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(tag.confidence!!.toFloat().coerceIn(0f, 1f))
                            .height(2.5.dp)
                            .background(palette.border),
                    )
                }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            // Show full unwrapped tag name so truncated long tags are always readable.
            Text(
                text = tag.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tag_copy)) },
                onClick = {
                    open = false
                    onCopy()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tag_search_album)) },
                onClick = {
                    open = false
                    onSearchAlbum()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tag_search_everywhere)) },
                onClick = {
                    open = false
                    onSearchEverywhere()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tag_delete)) },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun CaptionsBlock(
    captions: Map<String, com.akoshreyu.seiri.tags.SeiriCaptionEntry>,
    showAdd: Boolean,
    enabled: Boolean,
    onAddCaption: () -> Unit,
    onEditCaption: (modelId: String, text: String) -> Unit,
    onCopy: (String) -> Unit,
    onNotify: (String) -> Unit,
) {
    val copiedLabel = stringResource(R.string.tag_captions)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.tag_captions),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showAdd) {
                Surface(
                    onClick = onAddCaption,
                    enabled = enabled,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(22.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.caption_add_cd),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
        for ((modelId, entry) in captions.toSortedMap()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onCopy(entry.text)
                                onNotify("$copiedLabel copied")
                            }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = modelId,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = entry.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = { onEditCaption(modelId, entry.text) },
                        enabled = enabled,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.caption_edit_cd),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptsBlock(
    transcripts: Map<String, com.akoshreyu.seiri.tags.SeiriTranscriptEntry>,
    onCopy: (String) -> Unit,
    onNotify: (String) -> Unit,
) {
    val copiedLabel = stringResource(R.string.tag_transcripts)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.tag_transcripts),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        for ((modelId, entry) in transcripts.toSortedMap()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        onCopy(entry.text)
                        onNotify("$copiedLabel copied")
                    },
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = modelId,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        entry.lang?.takeIf { it.isNotBlank() }?.let { lang ->
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = lang.uppercase(Locale.US),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun CollapsibleFileDetailsCard(
    item: MediaItem,
    document: SidecarDocument,
    expanded: Boolean,
    hideFilename: Boolean,
    showRelativeDate: Boolean,
    showLastTaggedRelative: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleRelativeDate: () -> Unit,
    onToggleLastTaggedRelative: () -> Unit,
    onCopyName: () -> Unit,
    onCopyPath: () -> Unit,
    onRename: () -> Unit,
) {
    val whenMillis = item.sortTimeMillis()
    val shortDate = remember(whenMillis) { formatWhen(whenMillis).ifBlank { "Unknown" } }
    val relativeDate = remember(whenMillis) { formatRelativeTime(whenMillis) }
    val resText = if (item.width > 0 && item.height > 0) {
        stringResource(R.string.tag_resolution_value, item.width, item.height)
    } else {
        stringResource(R.string.tag_unknown)
    }
    val parentDir = remember(item.path) { item.path.substringBeforeLast('/').ifBlank { item.path } }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!hideFilename) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onCopyName),
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MetaPillBadge(text = FileSize.format(item.sizeBytes))
                        MetaPillBadge(text = resText)
                        MetaPillBadge(
                            text = if (showRelativeDate) relativeDate else shortDate,
                            onClick = onToggleRelativeDate,
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.tag_collapse_details else R.string.tag_expand_details,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    val modelsLine = document.modelsUsed.joinToString(", ")
                    val lastTaggedRaw = document.lastTaggedAt?.takeIf { it.isNotBlank() }
                    if (modelsLine.isNotEmpty() || lastTaggedRaw != null) {
                        val lastTaggedEpoch = remember(lastTaggedRaw) {
                            lastTaggedRaw?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrDefault(0L) } ?: 0L
                        }
                        val taggedLabel = when {
                            lastTaggedRaw == null -> null
                            lastTaggedEpoch > 0L -> stringResource(
                                R.string.tag_last_tagged_inline,
                                if (showLastTaggedRelative) formatRelativeTime(lastTaggedEpoch) else formatWhen(lastTaggedEpoch),
                            )
                            else -> stringResource(R.string.tag_last_tagged_inline, lastTaggedRaw)
                        }
                        val summary = listOfNotNull(
                            modelsLine.takeIf { it.isNotEmpty() },
                            taggedLabel,
                        ).joinToString(" • ")
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = lastTaggedEpoch > 0L, onClick = onToggleLastTaggedRelative),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = parentDir,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onCopyPath),
                        )
                        if (!hideFilename) {
                            IconButton(
                                onClick = onRename,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = stringResource(com.akoshreyu.seiri.ui.R.string.action_rename),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = onCopyPath,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.tag_path),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaPillBadge(
    text: String,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
        modifier = if (onClick != null) {
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onClick)
        } else {
            Modifier
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

private data class CaptionEditTarget(
    val sourceModelId: String?,
    val initialText: String,
)

@Composable
private fun CaptionEditorDialog(
    target: CaptionEditTarget,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var text by remember(target) { mutableStateOf(target.initialText) }
    val isNew = target.sourceModelId == null
    val isEditingModelCaption = target.sourceModelId != null && target.sourceModelId != SidecarDocument.MANUAL_CAPTION_KEY
    val trimmed = text.trim()
    val canSave = trimmed.isNotEmpty() && (isEditingModelCaption || trimmed != target.initialText.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (isNew) R.string.add_caption_title else R.string.edit_caption_title))
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isEditingModelCaption) {
                    Text(
                        text = stringResource(R.string.caption_saved_as_manual_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.caption_text_hint)) },
                    minLines = 3,
                    maxLines = 8,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(trimmed) },
                enabled = canSave,
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(stringResource(R.string.caption_delete))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.tag_cancel))
                }
            }
        },
    )
}

@Composable
private fun AddTagModal(
    title: String = stringResource(R.string.add_tags_title),
    query: String,
    ownedTags: Set<String>,
    onQueryChange: (String) -> Unit,
    existingSuggestions: List<TagSuggestion>,
    referenceSuggestions: List<TagSuggestion>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    var stagedTags by remember { mutableStateOf(setOf<String>()) }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        onQueryChange("")
    }

    val filteredExisting = remember(existingSuggestions, stagedTags) {
        existingSuggestions.filterNot { it.name in stagedTags }
    }
    val filteredReference = remember(referenceSuggestions, stagedTags, filteredExisting) {
        val existingNames = filteredExisting.mapTo(HashSet()) { it.name }
        referenceSuggestions.filterNot { it.name in stagedTags || it.name in existingNames }
    }
    val newCandidate = remember(query, ownedTags, stagedTags, existingSuggestions, referenceSuggestions) {
        resolveNewTagCandidate(
            rawQuery = query,
            ownedTags = ownedTags,
            stagedTags = stagedTags,
            existingNames = existingSuggestions.mapTo(HashSet()) { it.name },
            referenceNames = referenceSuggestions.mapTo(HashSet()) { it.name },
        )
    }

    val selectChip: (String) -> Unit = { tagName ->
        stagedTags = stagedTags + tagName
        onQueryChange("")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.tag_modal_hint)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.clear_search),
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { keyboardController?.hide() }),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (stagedTags.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.tags_to_add, stagedTags.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (tag in stagedTags) {
                                FilterChip(
                                    selected = true,
                                    onClick = { stagedTags = stagedTags - tag },
                                    label = { Text(tag) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                )
                            }
                        }
                    }

                    if (filteredExisting.isNotEmpty()) {
                        SuggestionSection(
                            label = stringResource(R.string.tag_category_existing),
                            names = filteredExisting.map { it.name },
                            onSelect = selectChip,
                        )
                    }

                    if (filteredReference.isNotEmpty()) {
                        SuggestionSection(
                            label = stringResource(R.string.tag_category_tags_db),
                            names = filteredReference.map { it.name },
                            onSelect = selectChip,
                        )
                    }

                    if (newCandidate != null) {
                        SuggestionSection(
                            label = stringResource(R.string.tag_category_new),
                            names = listOf(newCandidate),
                            onSelect = selectChip,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(stagedTags.toList()) },
                enabled = stagedTags.isNotEmpty(),
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.tag_cancel))
            }
        },
    )
}

@Composable
private fun SuggestionSection(
    label: String,
    names: List<String>,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (name in names) {
                FilterChip(
                    selected = false,
                    onClick = { onSelect(name) },
                    label = { Text(name) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
    }
}

internal fun resolveNewTagCandidate(
    rawQuery: String,
    ownedTags: Set<String>,
    stagedTags: Set<String>,
    existingNames: Set<String>,
    referenceNames: Set<String>,
): String? {
    val normalized = TagNormalizer.normalize(rawQuery)
    if (normalized.isEmpty()) return null
    if (normalized in ownedTags || normalized in stagedTags) return null
    if (normalized in existingNames || normalized in referenceNames) return null
    return normalized
}

private fun formatConfidenceText(confidence: Double?, style: String): String? {
    if (confidence == null) return null
    return when (style) {
        UserPreferences.CONFIDENCE_PERCENT -> "${(confidence * 100).toInt()}%"
        UserPreferences.CONFIDENCE_DECIMAL -> String.format(Locale.US, "%.2f", confidence)
        else -> null
    }
}

@Composable
private fun ratingLabel(rating: String): String = when (rating) {
    "general" -> stringResource(R.string.rating_general)
    "sensitive" -> stringResource(R.string.rating_sensitive)
    "questionable" -> stringResource(R.string.rating_questionable)
    "explicit" -> stringResource(R.string.rating_explicit)
    else -> rating
}

private fun formatWhen(millis: Long): String {
    if (millis <= 0L) return ""
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(millis))
}

private fun formatRelativeTime(millis: Long): String {
    if (millis <= 0L) return "Unknown"
    val diff = System.currentTimeMillis() - millis
    val seconds = diff / 1000
    val minutes = seconds / 60
    val hours = minutes / 60
    val days = hours / 24
    return when {
        diff < 60_000 -> "Just now"
        minutes < 60 -> "$minutes min ago"
        hours < 24 -> "$hours hr${if (hours > 1) "s" else ""} ago"
        days < 30 -> "$days day${if (days > 1) "s" else ""} ago"
        days < 365 -> "${days / 30} mo${if (days / 30 > 1) "s" else ""} ago"
        else -> "${days / 365} yr${if (days / 365 > 1) "s" else ""} ago"
    }
}

private fun copyTag(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("tag", text))
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("text", text))
}

private val RATINGS = arrayOf("general", "sensitive", "questionable", "explicit")
