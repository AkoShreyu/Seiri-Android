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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import com.akoshreyu.seiri.ui.SeiriLoadingIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.ScrollState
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.tags.TagNormalizer
import com.akoshreyu.seiri.ui.R as UiR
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
import com.akoshreyu.seiri.tags.ParsedTagInput
import com.akoshreyu.seiri.tags.SidecarDocument
import com.akoshreyu.seiri.tags.SidecarFiles
import com.akoshreyu.seiri.tags.SidecarSerializer
import com.akoshreyu.seiri.tags.TagCategory
import com.akoshreyu.seiri.tags.TagEntry
import com.akoshreyu.seiri.tags.TagInput
import com.akoshreyu.seiri.tags.TagLabel
import com.akoshreyu.seiri.tags.TagPrefix
import com.akoshreyu.seiri.ui.LocalSeiriGraph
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
    val document: SidecarDocument = SidecarDocument.EMPTY,
    val query: String = "",
    val existingSuggestions: List<TagSuggestion> = emptyList(),
    val referenceSuggestions: List<TagSuggestion> = emptyList(),
) {
    val rating: String? get() = document.effectiveRating
    val ratingConfidence: Double? get() = document.effectiveRatingConfidence
    val ratingIsManual: Boolean get() = document.ratingIsManual
    val artist: List<TagLabel> get() = document.effectiveTags(TagCategory.ARTIST)
    val franchise: List<TagLabel> get() = document.effectiveTags(TagCategory.FRANCHISE)
    val characters: List<TagLabel> get() = document.effectiveTags(TagCategory.CHARACTER)
    val meta: List<TagLabel> get() = document.effectiveTags(TagCategory.META)
    val general: List<TagLabel> get() = document.effectiveTags(TagCategory.GENERAL)

    fun tagsFor(category: String): List<TagLabel> = document.effectiveTags(category)
}

sealed interface TagSheetEvent {
    data class Deleted(val name: String, val previousText: String) : TagSheetEvent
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
    TagSheetEvent.CaptionSaved, TagSheetEvent.CaptionDeleted, TagSheetEvent.Conflict, TagSheetEvent.WriteFailed, TagSheetEvent.UnknownRating -> TagUndoHost.Sheet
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
        .map { it.document }
        .distinctUntilChanged()

    init {
        viewModelScope.launch {
            // Re-query when the sidecar loads or changes, so owned tags drop out of the list.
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
                apply(loaded.parsed, loaded.hasFile)
            }
        }
    }

    fun onQueryChange(value: String, category: String? = null) {
        _state.update { it.copy(query = value) }
        targetCategory.value = category
        draft.value = value
    }

    fun commit() {
        if (_state.value.saving) return
        when (val parsed = TagInput.parse(_state.value.query)) {
            ParsedTagInput.Empty -> Unit
            ParsedTagInput.UnknownRating -> eventsChannel.trySend(TagSheetEvent.UnknownRating)
            is ParsedTagInput.Apply -> add(parsed.entries)
        }
    }

    fun addSuggestion(category: String, name: String) {
        add(listOf(TagEntry(category, name)))
    }

    fun delete(category: String, name: String) {
        viewModelScope.launch {
            writes.withLock {
                val previous = repository.loadSidecar(sidecarMediaPath()).text ?: return@withLock
                val current = document()
                val updated = current.remove(category, name)
                if (updated == current) return@withLock
                _state.update { it.copy(saving = true) }
                val serialized = SidecarSerializer.serialize(updated)
                when (val result = repository.saveSidecar(item.id, sidecarMediaPath(), serialized)) {
                    is SidecarSaveResult.Saved -> {
                        apply(result.parsed, result.stat.exists)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.Deleted(name, previous))
                    }
                    is SidecarSaveResult.Conflict -> {
                        apply(result.parsed, result.stat.exists)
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
        viewModelScope.launch {
            writes.withLock {
                val current = document()
                val updated = current.upsertCaption(
                    modelId = SidecarDocument.MANUAL_CAPTION_KEY,
                    text = text,
                    updatedAt = Instant.now().toString(),
                )
                if (updated == current) return@withLock
                _state.update { it.copy(saving = true) }
                val serialized = SidecarSerializer.serialize(updated)
                when (val result = repository.saveSidecar(item.id, sidecarMediaPath(), serialized)) {
                    is SidecarSaveResult.Saved -> {
                        apply(result.parsed, result.stat.exists)
                        _state.update { it.copy(saving = false) }
                        val event = if (text.isBlank()) TagSheetEvent.CaptionDeleted else TagSheetEvent.CaptionSaved
                        eventsChannel.trySend(event)
                    }
                    is SidecarSaveResult.Conflict -> {
                        apply(result.parsed, result.stat.exists)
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
        viewModelScope.launch {
            writes.withLock {
                val current = document()
                val updated = current.removeCaption(modelId)
                if (updated == current) return@withLock
                _state.update { it.copy(saving = true) }
                val serialized = SidecarSerializer.serialize(updated)
                when (val result = repository.saveSidecar(item.id, sidecarMediaPath(), serialized)) {
                    is SidecarSaveResult.Saved -> {
                        apply(result.parsed, result.stat.exists)
                        _state.update { it.copy(saving = false) }
                        eventsChannel.trySend(TagSheetEvent.CaptionDeleted)
                    }
                    is SidecarSaveResult.Conflict -> {
                        apply(result.parsed, result.stat.exists)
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

    fun updateRating(newRating: String?) {
        val current = document()
        val updated = current.setRating(newRating)
        if (updated == current) return
        write(SidecarSerializer.serialize(updated), submittedQuery = "")
    }

    fun addBatch(entries: List<TagEntry>) {
        add(entries)
    }

    fun create(rating: String) {
        val created = SidecarDocument.create(rating) ?: return
        write(SidecarSerializer.serialize(created), submittedQuery = _state.value.query)
    }

    private fun add(entries: List<TagEntry>) {
        if (_state.value.saving) return
        val submitted = _state.value.query
        val current = document()
        var updated = current
        for (entry in entries) {
            updated = updated.add(entry.category, listOf(entry.name))
        }
        if (updated == current) {
            clearSubmittedQuery(submitted)
            return
        }
        _state.update { it.copy(saving = true) }
        write(SidecarSerializer.serialize(updated), submittedQuery = submitted)
    }

    private fun write(text: String, submittedQuery: String) {
        viewModelScope.launch {
            writes.withLock {
                _state.update { it.copy(saving = true) }
                when (val result = repository.saveSidecar(item.id, sidecarMediaPath(), text)) {
                    is SidecarSaveResult.Saved -> {
                        apply(result.parsed, result.stat.exists)
                        clearSubmittedQuery(submittedQuery)
                        _state.update { it.copy(saving = false) }
                    }
                    is SidecarSaveResult.Conflict -> {
                        apply(result.parsed, result.stat.exists)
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

    private fun document(): SidecarDocument = _state.value.document

    private fun apply(parsed: ParsedSidecar, hasFile: Boolean) {
        val doc = SidecarDocument.fromParsed(parsed)
        _state.update {
            it.copy(
                loading = false,
                hasSidecar = hasFile,
                document = doc,
            )
        }
    }

    private fun clearSubmittedQuery(submitted: String) {
        if (_state.value.query == submitted) clearQuery()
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
        private const val SUGGEST_LIMIT = 8

        fun factory(repository: MediaRepository, item: MediaItem): ViewModelProvider.Factory = viewModelFactory {
            initializer { TagInfoViewModel(repository, item) }
        }
    }
}

@Composable
fun TagInfoSheet(
    item: MediaItem,
    onDismiss: () -> Unit,
    restoreGeneration: Int,
    onDeleted: (message: String, actionLabel: String, previousText: String) -> Unit,
    onSearchTag: (category: String, name: String, everywhere: Boolean) -> Unit,
    onRename: () -> Unit = {},
    viewerInfoOrder: List<String> = UserPreferences.DEFAULT_VIEWER_INFO_ORDER,
    hideFilename: Boolean = false,
    confidenceStyle: String = UserPreferences.CONFIDENCE_PERCENT,
) {
    val repository = LocalSeiriGraph.current.repository
    // One model per media id, so reopening info after a swipe cannot show the previous photo's tags.
    val viewModel: TagInfoViewModel = viewModel(
        key = "tags:${item.id}",
        factory = TagInfoViewModel.factory(repository, item),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingEvent by remember { mutableStateOf<TagSheetEvent?>(null) }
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
    val context = LocalContext.current
    InfoSheetHost(onDismiss = onDismiss) { scrollState ->
        Box(Modifier.fillMaxSize()) {
            TagInfoContent(
                item = item,
                state = state,
                scrollState = scrollState,
                onQueryChange = viewModel::onQueryChange,
                onCommit = viewModel::commit,
                onSuggestion = viewModel::addSuggestion,
                onAddBatch = viewModel::addBatch,
                onUpdateRating = viewModel::updateRating,
                onDelete = viewModel::delete,
                onSaveCaption = viewModel::saveCaption,
                onDeleteCaption = viewModel::deleteCaption,
                onCreate = viewModel::create,
                onCopy = { copyTag(context, it) },
                onSearchTag = onSearchTag,
                onRename = onRename,
                viewerInfoOrder = viewerInfoOrder,
                hideFilename = hideFilename,
                confidenceStyle = confidenceStyle,
                onNotify = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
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
}

@Composable
private fun TagInfoContent(
    item: MediaItem,
    state: TagSheetUiState,
    scrollState: ScrollState,
    onQueryChange: (String, String?) -> Unit,
    onCommit: () -> Unit,
    onSuggestion: (String, String) -> Unit,
    onAddBatch: (List<TagEntry>) -> Unit,
    onUpdateRating: (String?) -> Unit,
    onDelete: (String, String) -> Unit,
    onSaveCaption: (String) -> Unit,
    onDeleteCaption: (String) -> Unit,
    onCreate: (String) -> Unit,
    onCopy: (String) -> Unit,
    onSearchTag: (category: String, name: String, everywhere: Boolean) -> Unit,
    onRename: () -> Unit,
    viewerInfoOrder: List<String>,
    hideFilename: Boolean,
    confidenceStyle: String,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editingCaption by remember { mutableStateOf<CaptionEditTarget?>(null) }
    var pickingRating by remember { mutableStateOf(false) }
    var addingCategory by remember { mutableStateOf<String?>(null) }
    var showRelativeTime by remember { mutableStateOf(false) }
    var showLastTaggedRelative by remember { mutableStateOf(false) }

    val nameCopiedMsg = stringResource(R.string.name_copied)
    val pathCopiedMsg = stringResource(R.string.path_copied)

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
            // Render sections dynamically according to viewerInfoOrder
            val effectiveOrder = if (viewerInfoOrder.isEmpty()) {
                UserPreferences.DEFAULT_VIEWER_INFO_ORDER
            } else {
                viewerInfoOrder
            }

            for (section in effectiveOrder) {
                when (section) {
                    "info" -> {
                        // Section: File Name & Meta
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!hideFilename) {
                                // Name row: clicking name copies name to clipboard; rename & copy path buttons on right
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            copyToClipboard(context, item.displayName)
                                            onNotify(nameCopiedMsg)
                                        }
                                        .padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = onRename) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = stringResource(UiR.string.action_rename),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(onClick = {
                                            copyToClipboard(context, item.path)
                                            onNotify(pathCopiedMsg)
                                        }) {
                                            Icon(
                                                imageVector = Icons.Outlined.ContentCopy,
                                                contentDescription = stringResource(R.string.tag_path),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            // Meta row: size • resolution • date/time (clicks to toggle relative time)
                            val whenMillis = item.sortTimeMillis()
                            val shortDate = remember(whenMillis) { formatWhen(whenMillis).ifBlank { "Unknown" } }
                            val relativeDate = remember(whenMillis) { formatRelativeTime(whenMillis) }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Storage,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = FileSize.format(item.sizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Text("•", color = MaterialTheme.colorScheme.outlineVariant)

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AspectRatio,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val resText = if (item.width > 0 && item.height > 0) {
                                        stringResource(R.string.tag_resolution_value, item.width, item.height)
                                    } else {
                                        stringResource(R.string.tag_unknown)
                                    }
                                    Text(
                                        text = resText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Text("•", color = MaterialTheme.colorScheme.outlineVariant)

                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showRelativeTime = !showRelativeTime }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarToday,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = if (showRelativeTime) relativeDate else shortDate,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }

                    "rating" -> {
                        if (!state.hasSidecar) {
                            if (!item.isVideo) {
                                NoTagsCreateCard(
                                    saving = state.saving,
                                    onCreateClick = { pickingRating = true },
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val rating = state.rating
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "${stringResource(R.string.tag_rating)}: ",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (rating != null) {
                                            Surface(
                                                color = ratingContainer(rating),
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        text = ratingLabel(rating),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                    val scoreText = formatConfidenceText(state.ratingConfidence, confidenceStyle)
                                                    if (scoreText != null) {
                                                        Text(
                                                            text = scoreText,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    } else if (state.ratingIsManual) {
                                                        Text(
                                                            text = stringResource(R.string.tag_manual),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            Text(
                                                text = stringResource(R.string.tag_none),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { pickingRating = true },
                                        enabled = !state.saving,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.edit_rating),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "artist" -> if (state.hasSidecar) {
                        CategorySectionBlock(
                            title = stringResource(R.string.tag_artist),
                            category = TagCategory.ARTIST,
                            addDescription = stringResource(R.string.add_artist_tags_title),
                            tags = state.artist,
                            confidenceStyle = confidenceStyle,
                            enabled = !state.saving,
                            onAddClick = { addingCategory = TagCategory.ARTIST },
                            onCopy = onCopy,
                            onAskDelete = { pendingDelete = TagCategory.ARTIST to it },
                            onSearchTag = onSearchTag,
                        )
                    }

                    "franchise" -> if (state.hasSidecar) {
                        CategorySectionBlock(
                            title = stringResource(R.string.tag_franchise),
                            category = TagCategory.FRANCHISE,
                            addDescription = stringResource(R.string.add_franchise_tags_title),
                            tags = state.franchise,
                            confidenceStyle = confidenceStyle,
                            enabled = !state.saving,
                            onAddClick = { addingCategory = TagCategory.FRANCHISE },
                            onCopy = onCopy,
                            onAskDelete = { pendingDelete = TagCategory.FRANCHISE to it },
                            onSearchTag = onSearchTag,
                        )
                    }

                    "characters" -> if (state.hasSidecar) {
                        CategorySectionBlock(
                            title = stringResource(R.string.tag_characters),
                            category = TagCategory.CHARACTER,
                            addDescription = stringResource(R.string.add_character_tags_title),
                            tags = state.characters,
                            confidenceStyle = confidenceStyle,
                            enabled = !state.saving,
                            onAddClick = { addingCategory = TagCategory.CHARACTER },
                            onCopy = onCopy,
                            onAskDelete = { pendingDelete = TagCategory.CHARACTER to it },
                            onSearchTag = onSearchTag,
                        )
                    }

                    "meta" -> if (state.hasSidecar) {
                        CategorySectionBlock(
                            title = stringResource(R.string.tag_meta),
                            category = TagCategory.META,
                            addDescription = stringResource(R.string.add_meta_tags_title),
                            tags = state.meta,
                            confidenceStyle = confidenceStyle,
                            enabled = !state.saving,
                            onAddClick = { addingCategory = TagCategory.META },
                            onCopy = onCopy,
                            onAskDelete = { pendingDelete = TagCategory.META to it },
                            onSearchTag = onSearchTag,
                        )
                    }

                    "general" -> if (state.hasSidecar) {
                        CategorySectionBlock(
                            title = stringResource(R.string.tag_general),
                            category = TagCategory.GENERAL,
                            addDescription = stringResource(R.string.add_tags_title),
                            tags = state.general,
                            confidenceStyle = confidenceStyle,
                            enabled = !state.saving,
                            onAddClick = { addingCategory = TagCategory.GENERAL },
                            onCopy = onCopy,
                            onAskDelete = { pendingDelete = TagCategory.GENERAL to it },
                            onSearchTag = onSearchTag,
                        )
                    }

                    "details" -> SidecarDetailsSection(
                        document = state.document,
                        enabled = !state.saving,
                        showRelative = showLastTaggedRelative,
                        onToggleRelative = { showLastTaggedRelative = !showLastTaggedRelative },
                        onAddCaption = {
                            editingCaption = CaptionEditTarget(
                                sourceModelId = null,
                                initialText = "",
                            )
                        },
                        onEditCaption = { modelId, text ->
                            editingCaption = CaptionEditTarget(
                                sourceModelId = modelId,
                                initialText = text,
                            )
                        },
                        onCopy = onCopy,
                        onNotify = onNotify,
                    )
                }
            }
        }
    }

    // Modal: Add tags for any non-rating category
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
            ownedTags = remember(state.document, activeCategory) {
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

    // Dialog: Add or Edit Caption (always saves under "manual", keeping AI captions untouched)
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

    // Dialog: Delete Tag confirmation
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

    // Dialog: Rating Picker (4 presets)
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
                                if (state.hasSidecar) {
                                    onUpdateRating(rating)
                                } else {
                                    onCreate(rating)
                                }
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
                    if (state.hasSidecar && state.rating != null) {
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
private fun NoTagsCreateCard(
    saving: Boolean,
    onCreateClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.no_tags_found),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(
            onClick = onCreateClick,
            enabled = !saving,
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.tag_create))
        }
    }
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

@Composable
private fun CategorySectionBlock(
    title: String,
    category: String,
    addDescription: String,
    tags: List<TagLabel>,
    confidenceStyle: String,
    enabled: Boolean,
    onAddClick: () -> Unit,
    onCopy: (String) -> Unit,
    onAskDelete: (String) -> Unit,
    onSearchTag: (category: String, name: String, everywhere: Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(categoryColor(category)),
                )
                Text(
                    text = if (tags.isEmpty()) title else "$title (${tags.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = onAddClick, enabled = enabled) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = addDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        TagChipsFlow(
            category = category,
            tags = tags,
            confidenceStyle = confidenceStyle,
            enabled = enabled,
            onCopy = onCopy,
            onAskDelete = onAskDelete,
            onSearchTag = onSearchTag,
        )
    }
}

@Composable
private fun TagChipsFlow(
    category: String,
    tags: List<TagLabel>,
    confidenceStyle: String,
    enabled: Boolean,
    onCopy: (String) -> Unit,
    onAskDelete: (String) -> Unit,
    onSearchTag: (category: String, name: String, everywhere: Boolean) -> Unit,
) {
    if (tags.isEmpty()) {
        Text(
            text = stringResource(R.string.tag_none),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (tag in tags.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })) {
            key(tag.name) {
                TagChip(
                    tag = tag,
                    category = category,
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

@Composable
private fun TagChip(
    tag: TagLabel,
    category: String,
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
    val barColor = categoryColor(category).copy(alpha = 0.7f)
    Box {
        Surface(
            onClick = { open = true },
            enabled = enabled,
            shape = AssistChipDefaults.shape,
            color = MaterialTheme.colorScheme.surface,
            border = AssistChipDefaults.assistChipBorder(enabled = enabled),
            modifier = Modifier.defaultMinSize(minHeight = 32.dp),
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (tag.isManual) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.tag_manual),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = tag.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (scoreText != null) {
                        Text(
                            text = scoreText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (showBar) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(tag.confidence!!.toFloat().coerceIn(0f, 1f))
                            .height(2.5.dp)
                            .background(barColor),
                    )
                }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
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
            Text(
                stringResource(if (isNew) R.string.add_caption_title else R.string.edit_caption_title),
            )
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
private fun SidecarDetailsSection(
    document: SidecarDocument,
    enabled: Boolean,
    showRelative: Boolean,
    onToggleRelative: () -> Unit,
    onAddCaption: () -> Unit,
    onEditCaption: (modelId: String, text: String) -> Unit,
    onCopy: (String) -> Unit,
    onNotify: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.tag_details),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (document.modelsUsed.isNotEmpty() || !document.lastTaggedAt.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (document.modelsUsed.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = stringResource(R.string.tag_models_used),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = document.modelsUsed.joinToString(", "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    document.lastTaggedAt?.takeIf { it.isNotBlank() }?.let { raw ->
                        val epochMillis = remember(raw) { runCatching { Instant.parse(raw).toEpochMilli() }.getOrDefault(0L) }
                        val shown = if (epochMillis > 0L) {
                            if (showRelative) formatRelativeTime(epochMillis) else formatWhen(epochMillis)
                        } else {
                            raw
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = epochMillis > 0L) { onToggleRelative() },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.tag_last_tagged),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = shown,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (document.captions.isEmpty()) {
                    stringResource(R.string.tag_captions)
                } else {
                    "${stringResource(R.string.tag_captions)} (${document.captions.size})"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(
                onClick = onAddCaption,
                enabled = enabled,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.caption_add_cd),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (document.captions.isEmpty()) {
            Text(
                text = stringResource(R.string.caption_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            for ((modelId, entry) in document.captions.toSortedMap()) {
                val copiedLabel = stringResource(R.string.tag_captions)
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
        if (document.transcripts.isNotEmpty()) {
            Text(
                text = stringResource(R.string.tag_transcripts),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            for ((modelId, entry) in document.transcripts.toSortedMap()) {
                val copiedLabel = stringResource(R.string.tag_transcripts)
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
}

private fun formatConfidenceText(confidence: Double?, style: String): String? {
    if (confidence == null) return null
    return when (style) {
        UserPreferences.CONFIDENCE_PERCENT -> "${(confidence * 100).toInt()}%"
        UserPreferences.CONFIDENCE_DECIMAL -> String.format(Locale.US, "%.2f", confidence)
        else -> null
    }
}

private fun categoryColor(category: String): Color = when (category) {
    TagCategory.ARTIST -> Color(0xFFFF2A2A)
    TagCategory.CHARACTER -> Color(0xFF00AA00)
    TagCategory.FRANCHISE -> Color(0xFFAA00AA)
    TagCategory.META -> Color(0xFFFF8800)
    else -> Color(0xFF0073FF)
}

@Composable
private fun ratingLabel(rating: String): String = when (rating) {
    "general" -> stringResource(R.string.rating_general)
    "sensitive" -> stringResource(R.string.rating_sensitive)
    "questionable" -> stringResource(R.string.rating_questionable)
    "explicit" -> stringResource(R.string.rating_explicit)
    else -> rating
}

@Composable
private fun ratingContainer(rating: String): Color = when (rating) {
    "explicit" -> MaterialTheme.colorScheme.errorContainer
    "questionable" -> MaterialTheme.colorScheme.tertiaryContainer
    "sensitive" -> MaterialTheme.colorScheme.secondaryContainer
    else -> MaterialTheme.colorScheme.primaryContainer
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
