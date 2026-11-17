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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.data.FileSize
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.SidecarSaveResult
import com.akoshreyu.seiri.data.db.TagSuggestion
import com.akoshreyu.seiri.tags.ParsedSidecar
import com.akoshreyu.seiri.tags.ParsedTagInput
import com.akoshreyu.seiri.tags.SidecarDocument
import com.akoshreyu.seiri.tags.SidecarSerializer
import com.akoshreyu.seiri.tags.TagCategory
import com.akoshreyu.seiri.tags.TagEntry
import com.akoshreyu.seiri.tags.TagInput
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

data class TagSheetUiState(
    val loading: Boolean = true,
    val saving: Boolean = false,
    val hasSidecar: Boolean = false,
    val rating: String? = null,
    val characters: List<String> = emptyList(),
    val general: List<String> = emptyList(),
    val query: String = "",
    val suggestions: List<TagSuggestion> = emptyList(),
)

sealed interface TagSheetEvent {
    data class Deleted(val name: String, val previousText: String) : TagSheetEvent
    data object Conflict : TagSheetEvent
    data object WriteFailed : TagSheetEvent
    data object UnknownRating : TagSheetEvent
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
class TagInfoViewModel(
    private val repository: MediaRepository,
    private val item: MediaItem,
) : ViewModel() {
    private val writes = Mutex()
    private val draft = MutableStateFlow("")
    private val eventsChannel = Channel<TagSheetEvent>(capacity = Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private val _state = MutableStateFlow(TagSheetUiState())
    val state: StateFlow<TagSheetUiState> = _state.asStateFlow()
    private val documentKeys = _state
        .map { Triple(it.rating, it.characters, it.general) }
        .distinctUntilChanged()

    init {
        viewModelScope.launch {
            // Re-query when the sidecar loads or changes, so owned tags drop out of the list.
            draft.debounce(SUGGEST_DEBOUNCE_MS).combine(documentKeys) { raw, _ -> raw }.mapLatest { raw ->
                raw to suggestionsFor(raw)
            }.collect { (raw, suggestions) ->
                _state.update { current ->
                    if (current.query != raw) current else current.copy(suggestions = suggestions)
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            writes.withLock {
                val loaded = repository.loadSidecar(item.path)
                apply(loaded.parsed, loaded.hasFile)
            }
        }
    }

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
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
                val previous = repository.loadSidecar(item.path).text ?: return@withLock
                val updated = document().remove(category, name)
                if (updated == document()) return@withLock
                _state.update { it.copy(saving = true) }
                when (val result = repository.saveSidecar(item.id, item.path, SidecarSerializer.serialize(updated))) {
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

    fun create(rating: String) {
        val created = SidecarDocument.create(rating) ?: return
        write(SidecarSerializer.serialize(created), submittedQuery = _state.value.query)
    }

    private fun add(entries: List<TagEntry>) {
        if (_state.value.saving) return
        val submitted = _state.value.query
        var updated = document()
        for (entry in entries) {
            updated = updated.add(entry.category, listOf(entry.name))
        }
        if (updated == document()) {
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
                when (val result = repository.saveSidecar(item.id, item.path, text)) {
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

    private suspend fun suggestionsFor(raw: String): List<TagSuggestion> {
        val query = TagInput.suggestionQuery(raw) ?: return emptyList()
        val owned = ownedNames(query.category)
        // Room fills from the top of the index. Ask for the owned names as well so filtering
        // them out still leaves a full page.
        val fetched = repository.suggestTags(query.category, query.prefix, SUGGEST_LIMIT + owned.size)
        return fetched.filterNot { it.name in owned }.take(SUGGEST_LIMIT)
    }

    private fun ownedNames(category: String): Set<String> = when (category) {
        TagCategory.CHARACTER -> _state.value.characters.toSet()
        TagCategory.GENERAL -> _state.value.general.toSet()
        TagCategory.RATING -> setOfNotNull(_state.value.rating)
        else -> emptySet()
    }

    private fun document(): SidecarDocument {
        val current = _state.value
        return SidecarDocument(current.rating, current.characters, current.general)
    }

    private fun apply(parsed: ParsedSidecar, hasFile: Boolean) {
        val document = SidecarDocument.fromParsed(parsed)
        _state.update {
            it.copy(
                loading = false,
                hasSidecar = hasFile,
                rating = document.rating,
                characters = document.characters,
                general = document.general,
            )
        }
    }

    private fun clearSubmittedQuery(submitted: String) {
        if (_state.value.query == submitted) clearQuery()
    }

    private fun clearQuery() {
        draft.value = ""
        _state.update { it.copy(query = "", suggestions = emptyList()) }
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
) {
    val repository = LocalSeiriGraph.current.repository
    // One model per media id, so reopening info after a swipe cannot show the previous photo's tags.
    val viewModel: TagInfoViewModel = viewModel(
        key = "tags:${item.id}",
        factory = TagInfoViewModel.factory(repository, item),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingEvent by remember { mutableStateOf<TagSheetEvent?>(null) }
    LaunchedEffect(item.id) { viewModel.refresh() }
    LaunchedEffect(restoreGeneration) {
        if (restoreGeneration > 0) viewModel.refresh()
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { pendingEvent = it }
    }
    val event = pendingEvent
    if (event is TagSheetEvent.Deleted) {
        val message = stringResource(R.string.tag_deleted, event.name)
        val action = stringResource(R.string.tag_undo)
        val previous = event.previousText
        LaunchedEffect(event) {
            onDeleted(message, action, previous)
            pendingEvent = null
        }
    } else if (event != null) {
        val message = when (event) {
            TagSheetEvent.Conflict -> stringResource(R.string.tag_conflict)
            TagSheetEvent.WriteFailed -> stringResource(R.string.tag_write_failed)
            TagSheetEvent.UnknownRating -> stringResource(R.string.tag_bad_rating)
        }
        LaunchedEffect(event) {
            snackbarHostState.showSnackbar(message)
            pendingEvent = null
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
                onDelete = viewModel::delete,
                onCreate = viewModel::create,
                onCopy = { copyTag(context, it) },
                onSearchTag = onSearchTag,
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
    onQueryChange: (String) -> Unit,
    onCommit: () -> Unit,
    onSuggestion: (String, String) -> Unit,
    onDelete: (String, String) -> Unit,
    onCreate: (String) -> Unit,
    onCopy: (String) -> Unit,
    onSearchTag: (category: String, name: String, everywhere: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pending by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pickingRating by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = ViewerMotion.SHEET_HEADER_PADDING_DP.dp)
            .navigationBarsPadding()
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MetaRow(stringResource(R.string.tag_name), item.displayName)
        MetaRow(stringResource(R.string.tag_path), item.path)
        MetaRow(stringResource(R.string.tag_size), FileSize.format(item.sizeBytes))
        MetaRow(
            stringResource(R.string.tag_resolution),
            if (item.width > 0 && item.height > 0) {
                stringResource(R.string.tag_resolution_value, item.width, item.height)
            } else {
                stringResource(R.string.tag_unknown)
            },
        )
        val whenMillis = item.sortTimeMillis()
        MetaRow(
            stringResource(R.string.tag_date),
            formatWhen(whenMillis).ifBlank { stringResource(R.string.tag_unknown) },
        )
        if (state.loading) {
            CircularProgressIndicator(modifier = Modifier.padding(vertical = 12.dp))
        } else if (!state.hasSidecar) {
            if (!item.isVideo) {
                FilledTonalButton(
                    onClick = { pickingRating = true },
                    enabled = !state.saving,
                ) {
                    Text(stringResource(R.string.tag_create))
                }
            }
        } else {
            val focusRequester = remember { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current
            var holdFocus by remember { mutableIntStateOf(0) }
            LaunchedEffect(holdFocus) {
                if (holdFocus == 0) return@LaunchedEffect
                focusRequester.requestFocus()
                keyboardController?.show()
            }
            val rating = state.rating
            Text(stringResource(R.string.tag_rating), style = MaterialTheme.typography.titleSmall)
            if (rating != null) {
                Surface(color = ratingContainer(rating), shape = MaterialTheme.shapes.small) {
                    Text(
                        text = ratingLabel(rating),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            } else {
                Text(
                    stringResource(R.string.tag_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TagGroup(
                title = stringResource(R.string.tag_characters),
                category = TagCategory.CHARACTER,
                names = state.characters,
                enabled = !state.saving,
                onCopy = onCopy,
                onAskDelete = { pending = TagCategory.CHARACTER to it },
                onSearchTag = onSearchTag,
            )
            TagGroup(
                title = stringResource(R.string.tag_general),
                category = TagCategory.GENERAL,
                names = state.general,
                enabled = !state.saving,
                onCopy = onCopy,
                onAskDelete = { pending = TagCategory.GENERAL to it },
                onSearchTag = onSearchTag,
            )
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                singleLine = true,
                label = { Text(stringResource(R.string.tag_add_label)) },
                placeholder = { Text(stringResource(R.string.tag_add_hint)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    onCommit()
                    holdFocus++
                }),
            )
            if (state.suggestions.isNotEmpty()) {
                Text(stringResource(R.string.tag_suggestions), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (suggestion in state.suggestions) {
                        AssistChip(
                            onClick = {
                                onSuggestion(suggestion.category, suggestion.name)
                                holdFocus++
                            },
                            modifier = Modifier.focusProperties { canFocus = false },
                            enabled = !state.saving,
                            label = { Text(suggestion.name) },
                        )
                    }
                }
            }
        }
    }
    val delete = pending
    if (delete != null) {
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.tag_delete_title)) },
            text = { Text(stringResource(R.string.tag_delete_body, delete.second)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pending = null
                        onDelete(delete.first, delete.second)
                    },
                ) {
                    Text(stringResource(R.string.tag_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) {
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
                Column {
                    for (rating in RATINGS) {
                        TextButton(
                            onClick = {
                                pickingRating = false
                                onCreate(rating)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(ratingLabel(rating))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingRating = false }) {
                    Text(stringResource(R.string.tag_cancel))
                }
            },
        )
    }
}

@Composable
private fun TagGroup(
    title: String,
    category: String,
    names: List<String>,
    enabled: Boolean,
    onCopy: (String) -> Unit,
    onAskDelete: (String) -> Unit,
    onSearchTag: (category: String, name: String, everywhere: Boolean) -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    if (names.isEmpty()) {
        Text(
            stringResource(R.string.tag_none),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (name in names.sortedWith(String.CASE_INSENSITIVE_ORDER)) {
            key(name) {
                TagChip(
                    name = name,
                    enabled = enabled,
                    onCopy = { onCopy(name) },
                    onDelete = { onAskDelete(name) },
                    onSearchAlbum = { onSearchTag(category, name, false) },
                    onSearchEverywhere = { onSearchTag(category, name, true) },
                )
            }
        }
    }
}

@Composable
private fun TagChip(
    name: String,
    enabled: Boolean,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onSearchAlbum: () -> Unit,
    onSearchEverywhere: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(onClick = { open = true }, enabled = enabled, label = { Text(name) })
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

@Composable
private fun MetaRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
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

private fun copyTag(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("tag", text))
}

private val RATINGS = arrayOf("general", "sensitive", "questionable", "explicit")
