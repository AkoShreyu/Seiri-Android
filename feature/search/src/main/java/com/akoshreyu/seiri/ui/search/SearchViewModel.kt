/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.akoshreyu.seiri.data.ItemActionController
import com.akoshreyu.seiri.data.ItemSelection
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.db.TagSuggestion
import com.akoshreyu.seiri.tags.search.ChipPolarity
import com.akoshreyu.seiri.tags.search.FilterSheet
import com.akoshreyu.seiri.tags.search.SearchChip
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchInput
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.SearchState
import com.akoshreyu.seiri.tags.search.ValueBounds
import com.akoshreyu.seiri.ui.AlbumGrouping
import com.akoshreyu.seiri.ui.SectionGrain
import com.akoshreyu.seiri.ui.albumGroupingFromKey
import com.akoshreyu.seiri.ui.timeBucket
import com.akoshreyu.seiri.ui.verifiedLoadedSpanIds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

enum class SearchScreenMode {
    Builder,
    Results,
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SearchViewModel(
    private val repository: MediaRepository,
    private val preferences: UserPreferences,
    private val savedState: SavedStateHandle,
    albumKey: String,
    initialScope: String,
    initialQuery: String,
    initialSort: String,
) : ViewModel() {
    val albumKey: String = albumKey
    private val zone = ZoneId.systemDefault()
    private val lexicon = MutableStateFlow(SearchLexicon.EMPTY)

    private val mode = MutableStateFlow(
        savedState.get<String>(CHOSEN_MODE)?.let { runCatching { SearchScreenMode.valueOf(it) }.getOrNull() }
            ?: if (initialQuery.isNotBlank()) SearchScreenMode.Results else SearchScreenMode.Builder,
    )
    val modeState: StateFlow<SearchScreenMode> = mode.asStateFlow()

    private val userGrouping = MutableStateFlow<AlbumGrouping?>(
        savedState.get<String>(CHOSEN_GROUPING)?.let { runCatching { AlbumGrouping.valueOf(it) }.getOrNull() },
    )
    val groupingState: StateFlow<AlbumGrouping> = combine(preferences.albumGrouping, userGrouping) { pref, user ->
        user ?: albumGroupingFromKey(pref)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AlbumGrouping.Day)

    val pinnedSearches: StateFlow<List<String>> = preferences.searchPinned
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentSearches: StateFlow<List<String>> = preferences.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Navigation copies route args into this handle under "scope", "query", and "sort".
    // Those values are the raw route strings (and the defaults when a folder key does not
    // survive). The screen passes the decoded route, so a user choice is stored separately.
    private val scope = MutableStateFlow(SearchScope.fromKey(savedState.get<String>(CHOSEN_SCOPE) ?: initialScope))
    private val sort = MutableStateFlow(SearchSort.fromKey(savedState.get<String>(CHOSEN_SORT) ?: initialSort))
    private val randomSeedState = MutableStateFlow(0L)
    val randomSeed: StateFlow<Long> = randomSeedState.asStateFlow()
    private val state = MutableStateFlow(
        SearchState(draft = savedState["draft"] ?: ""),
    )
    private val suggestions = MutableStateFlow<List<TagSuggestion>>(emptyList())
    private val sheetSuggestionState = MutableStateFlow<List<TagSuggestion>>(emptyList())
    private val formats = MutableStateFlow<List<String>>(emptyList())
    private val countState = MutableStateFlow<Int?>(null)
    private val selectionState = MutableStateFlow(ItemSelection())
    private val actions = ItemActionController(repository, viewModelScope, onChanged = ::clearSelection)
    val actionPrompts = actions.prompts
    private var sheetSuggestJob: Job? = null

    val scopeState: StateFlow<SearchScope> = scope.asStateFlow()
    val sortState: StateFlow<SearchSort> = sort.asStateFlow()
    val lexiconState: StateFlow<SearchLexicon> = lexicon.asStateFlow()
    val editor: StateFlow<SearchState> = state.asStateFlow()
    val suggestionState: StateFlow<List<TagSuggestion>> = suggestions.asStateFlow()
    val sheetSuggestions: StateFlow<List<TagSuggestion>> = sheetSuggestionState.asStateFlow()
    val formatState: StateFlow<List<String>> = formats.asStateFlow()
    val index = repository.indexStatus

    val contradictions: StateFlow<List<String>> = combine(state, lexicon) { editor, words ->
        SearchGrammar.contradictions(editor.chips, words)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val count: StateFlow<Int?> = countState.asStateFlow()
    val selection: StateFlow<ItemSelection> = selectionState.asStateFlow()

    val pages: Flow<PagingData<MediaItem>> = combine(state, scope, sort, lexicon, randomSeedState) { editor, scope, sort, words, seed ->
        QuerySnap(editor, scope, sort, words, seed)
    }.flatMapLatest { snap ->
        val problems = SearchGrammar.contradictions(snap.editor.chips, snap.words)
        if (!SearchGrammar.canRun(snap.editor.chips, problems, snap.scope)) {
            return@flatMapLatest flowOf(PagingData.empty())
        }
        val bound = repository.bindSearch(snap.editor.chips, snap.scope, snap.sort)
            ?: return@flatMapLatest flowOf(PagingData.empty())
        repository.searchPages(bound, snap.seed)
    }.cachedIn(viewModelScope)

    init {
        val storedQuery = savedState.get<String>(CHOSEN_QUERY) ?: initialQuery
        viewModelScope.launch {
            val words = repository.searchLexicon()
            lexicon.value = words
            if (storedQuery.isNotBlank() && state.value.chips.isEmpty()) {
                publish(state.value.copy(chips = SearchGrammar.chipsFrom(storedQuery, words, zone)))
            } else if (storedQuery.isBlank() && state.value.chips.isEmpty() && albumKey.isNotEmpty()) {
                val folderName = albumKey.removePrefix("folder:").substringAfterLast('/').ifEmpty { albumKey.removePrefix("folder:") }
                if (folderName.isNotEmpty() && folderName != "all" && folderName != "favorites" && folderName != "trash" && folderName != "global") {
                    publish(state.value.copy(chips = listOf(SearchChip.Folder(folderName, ChipPolarity.Include))))
                }
            }
        }
        viewModelScope.launch {
            formats.value = repository.visibleExtensions()
        }
        viewModelScope.launch {
            repository.indexStatus.collect { status ->
                if (!status.running) {
                    val words = repository.searchLexicon()
                    lexicon.value = words
                    publish(state.value.copy(chips = SearchGrammar.reconcile(state.value.chips, words)))
                }
            }
        }
        viewModelScope.launch {
            combine(state, scope, sort, lexicon) { editor, scope, sort, words ->
                CountSnap(editor, scope, sort, words)
            }.collect { snap ->
                countState.value = countFor(snap.editor, snap.scope, snap.sort, snap.words)
            }
        }
        viewModelScope.launch {
            repository.browse.collect {
                val checked = selectionState.value.ids
                if (checked.isEmpty()) return@collect
                val present = repository.idsPresent(checked, scope.value is SearchScope.Trash)
                selectionState.update { state -> state.pruneAbsent(checked, present) }
            }
        }
        viewModelScope.launch {
            combine(
                state.map { it.draft }.distinctUntilChanged(),
                scope,
            ) { draft, current -> draft to current }
                .debounce(75)
                .collect { (draft, current) ->
                    val query = SearchGrammar.suggestion(draft)
                    suggestions.value = if (query == null) {
                        emptyList()
                    } else {
                        repository.searchSuggestions(query.category, query.prefix, current)
                    }
                }
        }
    }

    fun setMode(next: SearchScreenMode) {
        mode.value = next
        savedState[CHOSEN_MODE] = next.name
    }

    fun setGrouping(next: AlbumGrouping) {
        userGrouping.value = next
        savedState[CHOSEN_GROUPING] = next.name
    }

    fun pinSearch(query: String) {
        viewModelScope.launch { preferences.pinSearch(query) }
    }

    fun unpinSearch(query: String) {
        viewModelScope.launch { preferences.unpinSearch(query) }
    }

    fun deleteSearch(query: String) {
        viewModelScope.launch {
            preferences.removeSearchHistory(query)
            preferences.unpinSearch(query)
        }
    }

    fun executeSearch(query: String? = null) {
        if (query != null) {
            val chips = SearchGrammar.chipsFrom(query, lexicon.value, zone)
            publish(state.value.copy(chips = chips, draft = ""))
            viewModelScope.launch { preferences.addSearchHistory(query) }
            setMode(SearchScreenMode.Results)
            return
        }
        if (state.value.draft.isNotBlank()) {
            commitDraft()
        }
        val currentChips = state.value.chips
        val problems = SearchGrammar.contradictions(currentChips, lexicon.value)
        if (SearchGrammar.canRun(currentChips, problems, scope.value)) {
            val canonical = canonicalQuery()
            if (canonical.isNotBlank()) {
                viewModelScope.launch { preferences.addSearchHistory(canonical) }
            }
            setMode(SearchScreenMode.Results)
        }
    }

    fun replaceDraft(next: String) = publish(SearchInput.replaceText(state.value, next, lexicon.value, zone))

    fun commitDraft() = publish(SearchInput.enter(state.value, lexicon.value, zone))

    fun applyQuery(query: String) {
        val chips = SearchGrammar.chipsFrom(query, lexicon.value, zone)
        publish(state.value.copy(chips = chips, draft = ""))
    }

    fun backspace() = publish(SearchInput.backspace(state.value))

    fun pickSuggestion(name: String, category: String) {
        val next = SearchInput.pick(state.value, name, category, lexicon.value)
        publish(next.copy(draft = ""))
    }

    fun setPolarity(index: Int, polarity: ChipPolarity) =
        publish(SearchInput.setPolarity(state.value, index, polarity))

    fun removeChip(index: Int) = publish(SearchInput.remove(state.value, index))

    fun replaceChips(next: List<SearchChip>) {
        if (next == state.value.chips) return
        publish(state.value.copy(chips = next, selected = null))
    }

    fun setType(type: String?) {
        val current = state.value.chips.filterNot { it is SearchChip.Type }
        val next = if (type == null) current else current + SearchChip.Type(type, ChipPolarity.Include)
        publish(state.value.copy(chips = next))
    }

    fun cycleFormat(extension: String) {
        val next = FilterSheet.cycleFormat(state.value.chips, extension)
        publish(state.value.copy(chips = next))
    }

    fun cycleFolder(name: String) {
        val next = FilterSheet.cycleFolder(state.value.chips, name)
        publish(state.value.copy(chips = next))
    }

    fun setSize(bounds: ValueBounds?) {
        val next = FilterSheet.setSize(state.value.chips, bounds)
        publish(state.value.copy(chips = next))
    }

    fun setModified(bounds: ValueBounds?) {
        val next = FilterSheet.setModified(state.value.chips, bounds)
        publish(state.value.copy(chips = next))
    }

    fun setTaken(bounds: ValueBounds?) {
        val next = FilterSheet.setTaken(state.value.chips, bounds)
        publish(state.value.copy(chips = next))
    }

    fun setStatus(tagged: Boolean?) {
        val next = FilterSheet.setStatus(state.value.chips, tagged)
        publish(state.value.copy(chips = next))
    }

    fun setTagCount(bounds: ValueBounds?) {
        val next = FilterSheet.setCount(state.value.chips, bounds)
        publish(state.value.copy(chips = next))
    }

    fun openFilters() {
        sheetSuggestJob?.cancel()
        sheetSuggestionState.value = emptyList()
        viewModelScope.launch {
            formats.value = repository.visibleExtensions()
        }
    }

    fun longPressItem(id: Long) {
        selectionState.update { it.longPress(id) }
    }

    fun dragTo(order: List<Long>, underId: Long) {
        selectionState.update { it.dragTo(order, underId) }
    }

    fun endDrag() {
        selectionState.update { it.endDrag() }
    }

    fun toggleItem(id: Long) {
        selectionState.update { it.tap(id) }
    }

    /** Header tap selects these ids, or clears them when they are all already in. */
    fun selectSection(ids: List<Long>) {
        if (ids.isEmpty()) return
        selectionState.update { state ->
            val picked = ids.toSet()
            val base = state.endDrag()
            if (picked.all { it in base.ids }) {
                base.copy(ids = base.ids - picked, active = (base.ids - picked).isNotEmpty())
            } else {
                base.copy(ids = base.ids + picked, active = true)
            }
        }
    }

    /**
     * Header tap when the paging snapshot does not already prove the section.
     * Loads the current result once. Selects the span only when that load is still
     * the page the user tapped.
     */
    fun selectSpan(
        start: Int,
        endExclusive: Int,
        pageCount: Int,
        snapshotIds: List<Long?>,
        grain: SectionGrain,
    ) {
        if (endExclusive <= start || start < 0 || pageCount <= 0) return
        val epochAtTap = searchEpoch()
        val editor = state.value
        val scopeAtTap = scope.value
        val sortAtTap = sort.value
        viewModelScope.launch {
            if (searchEpoch() != epochAtTap) return@launch
            if (state.value.chips != editor.chips || scope.value != scopeAtTap || sort.value != sortAtTap) return@launch
            val bound = repository.bindSearch(editor.chips, scopeAtTap, sortAtTap) ?: return@launch
            val items = repository.loadSearch(bound)
            if (searchEpoch() != epochAtTap) return@launch
            if (state.value.chips != editor.chips || scope.value != scopeAtTap || sort.value != sortAtTap) return@launch
            val ids = verifiedLoadedSpanIds(
                start = start,
                endExclusive = endExclusive,
                pageCountAtTap = pageCount,
                generationAtTap = epochAtTap,
                generationNow = searchEpoch(),
                snapshotIdAt = { index -> snapshotIds.getOrNull(index) },
                loadedIds = LongArray(items.size) { items[it].id },
                loadedTimes = LongArray(items.size) { items[it].sortTimeMillis() },
                bucketOfTime = { time -> timeBucket(time, grain, zone) },
            )
            if (ids.isEmpty()) return@launch
            selectSection(ids)
        }
    }

    private fun searchEpoch(): Long {
        val library = repository.libraryGeneration().toLong() and 0xffffffffL
        val search = repository.searchGenerationNow().toLong() and 0xffffffffL
        return library shl 32 or search
    }

    fun clearSelection() {
        selectionState.value = ItemSelection()
    }

    fun selectUntagged() {
        val current = scope.value
        viewModelScope.launch {
            val ids = repository.untaggedIds(current).toSet()
            selectionState.update { state ->
                if (!state.active) state else state.select(ids)
            }
        }
    }

    fun selectAll() {
        val currentEditor = state.value
        val currentScope = scope.value
        val currentSort = sort.value
        viewModelScope.launch {
            val bound = repository.bindSearch(currentEditor.chips, currentScope, currentSort) ?: return@launch
            val ids = repository.allSearchIds(bound).toSet()
            selectionState.update { itemState ->
                if (!itemState.active) itemState else itemState.select(ids)
            }
        }
    }

    fun requestRename() {
        val id = selectionState.value.ids.singleOrNull() ?: return
        actions.requestRename(id)
    }

    fun rename(id: Long, baseName: String) = actions.rename(id, baseName)

    fun requestMove() = actions.requestMove(selectionState.value.ids)

    fun requestCopy() = actions.requestCopy(selectionState.value.ids)

    fun relocate(copy: Boolean, ids: List<Long>, dest: String) = actions.relocate(ids, dest, copy)

    fun favouriteSelection() = actions.favourite(selectionState.value.ids)

    fun trashSelection() = actions.trash(selectionState.value.ids, trashed = scope.value !is SearchScope.Trash)

    fun deleteSelection() = actions.delete(selectionState.value.ids)

    fun shareSelection() = actions.share(selectionState.value.ids)

    fun requestTagOnPc() {
        val ids = selectionState.value.ids
        if (ids.isEmpty()) return
        val currentScope = scope.value
        val albumPath = (currentScope as? SearchScope.Folder)?.path.orEmpty()
        val albumName = if (albumPath.isNotEmpty()) albumPath.substringAfterLast('/') else "Search selection"
        actions.requestTagOnPc(ids, albumPath, albumName)
    }

    fun onLaunchFinished(ok: Boolean) = actions.onLaunchFinished(ok)

    fun suggestForSheet(draft: String) {
        sheetSuggestJob?.cancel()
        if (draft.isBlank()) {
            sheetSuggestionState.value = emptyList()
            return
        }
        sheetSuggestJob = viewModelScope.launch {
            delay(75)
            val query = SearchGrammar.suggestion(draft)
            sheetSuggestionState.value = if (query == null) {
                emptyList()
            } else {
                repository.searchSuggestions(query.category, query.prefix, scope.value)
            }
        }
    }

    fun setScope(next: SearchScope) {
        scope.value = next
        savedState[CHOSEN_SCOPE] = SearchScope.keyOf(next)
    }

    fun enterSelection() {
        selectionState.update { it.enter() }
    }

    fun setFavorite(favorite: Boolean?) {
        publish(state.value.copy(chips = FilterSheet.setFavorite(state.value.chips, favorite)))
    }

    fun setSort(next: SearchSort) {
        if (next == SearchSort.Random) {
            randomSeedState.value = kotlin.random.Random.Default.nextLong()
        }
        sort.value = next
        savedState[CHOSEN_SORT] = SearchSort.keyOf(next)
    }

    fun canonicalQuery(): String = SearchGrammar.canonical(state.value.chips, zone)

    private fun publish(next: SearchState) {
        state.value = next
        savedState[CHOSEN_QUERY] = SearchGrammar.canonical(next.chips, zone)
        savedState["draft"] = next.draft
    }

    private suspend fun countFor(
        editor: SearchState,
        scope: SearchScope,
        sort: SearchSort,
        words: SearchLexicon,
    ): Int? {
        val problems = SearchGrammar.contradictions(editor.chips, words)
        if (!SearchGrammar.canRun(editor.chips, problems, scope)) return null
        val bound = repository.bindSearch(editor.chips, scope, sort) ?: return 0
        return repository.searchCount(bound).toInt()
    }

    private data class CountSnap(
        val editor: SearchState,
        val scope: SearchScope,
        val sort: SearchSort,
        val words: SearchLexicon,
    )

    private data class QuerySnap(
        val editor: SearchState,
        val scope: SearchScope,
        val sort: SearchSort,
        val words: SearchLexicon,
        val seed: Long,
    )

    companion object {
        private const val CHOSEN_SCOPE = "chosenScope"
        private const val CHOSEN_SORT = "chosenSort"
        private const val CHOSEN_QUERY = "chosenQuery"
        private const val CHOSEN_MODE = "chosenMode"
        private const val CHOSEN_GROUPING = "chosenGrouping"

        fun factory(
            repository: MediaRepository,
            preferences: UserPreferences,
            albumKey: String,
            initialScope: String,
            initialQuery: String,
            initialSort: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SearchViewModel(
                    repository = repository,
                    preferences = preferences,
                    savedState = createSavedStateHandle(),
                    albumKey = albumKey,
                    initialScope = initialScope,
                    initialQuery = initialQuery,
                    initialSort = initialSort,
                )
            }
        }
    }
}
