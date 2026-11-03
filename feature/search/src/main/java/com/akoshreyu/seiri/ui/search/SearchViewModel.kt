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
import com.akoshreyu.seiri.data.LibraryBrowse
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.db.TagSuggestion
import com.akoshreyu.seiri.tags.search.ChipPolarity
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchInput
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.SearchState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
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
import kotlinx.coroutines.launch
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SearchViewModel(
    private val repository: MediaRepository,
    private val savedState: SavedStateHandle,
    albumKey: String,
    initialScope: String,
    initialQuery: String,
    initialSort: String,
) : ViewModel() {
    val albumKey: String = albumKey
    private val zone = ZoneId.systemDefault()
    private val lexicon = MutableStateFlow(SearchLexicon.EMPTY)

    // Navigation copies route args into this handle under "scope", "query", and "sort".
    // Those values are the raw route strings (and the defaults when a folder key does not
    // survive). The screen passes the decoded route, so a user choice is stored separately.
    private val scope = MutableStateFlow(SearchScope.fromKey(savedState.get<String>(CHOSEN_SCOPE) ?: initialScope))
    private val sort = MutableStateFlow(SearchSort.fromKey(savedState.get<String>(CHOSEN_SORT) ?: initialSort))
    private val state = MutableStateFlow(
        SearchState(draft = savedState["draft"] ?: ""),
    )
    private val suggestions = MutableStateFlow<List<TagSuggestion>>(emptyList())
    private val countState = MutableStateFlow<Int?>(null)

    val scopeState: StateFlow<SearchScope> = scope.asStateFlow()
    val sortState: StateFlow<SearchSort> = sort.asStateFlow()
    val lexiconState: StateFlow<SearchLexicon> = lexicon.asStateFlow()
    val editor: StateFlow<SearchState> = state.asStateFlow()
    val suggestionState: StateFlow<List<TagSuggestion>> = suggestions.asStateFlow()
    val index = repository.indexStatus

    val contradictions: StateFlow<List<String>> = combine(state, lexicon) { editor, words ->
        SearchGrammar.contradictions(editor.chips, words)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val count: StateFlow<Int?> = countState.asStateFlow()

    val pages: Flow<PagingData<MediaItem>> = combine(state, scope, sort, lexicon) { editor, scope, sort, words ->
        QuerySnap(editor, scope, sort, words)
    }.flatMapLatest { snap ->
        val problems = SearchGrammar.contradictions(snap.editor.chips, snap.words)
        if (!SearchGrammar.canRun(snap.editor.chips, problems, snap.scope)) {
            return@flatMapLatest flowOf(PagingData.empty())
        }
        if (snap.editor.chips.isEmpty() && !snap.sort.usesRoomIndex) {
            return@flatMapLatest repository.albumPages(SearchScope.keyOf(snap.scope), snap.sort)
        }
        val bound = repository.bindSearch(snap.editor.chips, snap.scope, snap.sort)
            ?: return@flatMapLatest flowOf(PagingData.empty())
        repository.searchPages(bound)
    }.cachedIn(viewModelScope)

    init {
        val storedQuery = savedState.get<String>(CHOSEN_QUERY) ?: initialQuery
        viewModelScope.launch {
            val words = repository.searchLexicon()
            lexicon.value = words
            if (storedQuery.isNotBlank() && state.value.chips.isEmpty()) {
                publish(state.value.copy(chips = SearchGrammar.chipsFrom(storedQuery, words, zone)))
            }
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
            combine(state, scope, sort, lexicon, repository.browse) { editor, scope, sort, words, browse ->
                CountSnap(editor, scope, sort, words, browse)
            }.collect { snap ->
                countState.value = countFor(snap.editor, snap.scope, snap.sort, snap.words, snap.browse)
            }
        }
        viewModelScope.launch {
            state.map { it.draft }.distinctUntilChanged().debounce(75).collect { draft ->
                val query = SearchGrammar.suggestion(draft)
                suggestions.value = if (query == null) {
                    emptyList()
                } else {
                    repository.searchSuggestions(query.category, query.prefix)
                }
            }
        }
    }

    fun replaceDraft(next: String) = publish(SearchInput.replaceText(state.value, next, lexicon.value, zone))

    fun commitDraft() = publish(SearchInput.enter(state.value, lexicon.value, zone))

    fun backspace() = publish(SearchInput.backspace(state.value))

    fun pickSuggestion(name: String, category: String) =
        publish(SearchInput.pick(state.value, name, category, lexicon.value))

    fun setPolarity(index: Int, polarity: ChipPolarity) =
        publish(SearchInput.setPolarity(state.value, index, polarity))

    fun removeChip(index: Int) = publish(SearchInput.remove(state.value, index))

    fun setScope(next: SearchScope) {
        scope.value = next
        savedState[CHOSEN_SCOPE] = SearchScope.keyOf(next)
    }

    fun setSort(next: SearchSort) {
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
        browse: LibraryBrowse,
    ): Int? {
        val problems = SearchGrammar.contradictions(editor.chips, words)
        if (!SearchGrammar.canRun(editor.chips, problems, scope)) return null
        if (editor.chips.isEmpty() && !sort.usesRoomIndex) return albumCount(scope, browse)
        val bound = repository.bindSearch(editor.chips, scope, sort) ?: return 0
        return repository.searchCount(bound).toInt()
    }

    private data class CountSnap(
        val editor: SearchState,
        val scope: SearchScope,
        val sort: SearchSort,
        val words: SearchLexicon,
        val browse: LibraryBrowse,
    )

    private data class QuerySnap(
        val editor: SearchState,
        val scope: SearchScope,
        val sort: SearchSort,
        val words: SearchLexicon,
    )

    companion object {
        private const val CHOSEN_SCOPE = "chosenScope"
        private const val CHOSEN_SORT = "chosenSort"
        private const val CHOSEN_QUERY = "chosenQuery"

        fun factory(
            repository: MediaRepository,
            albumKey: String,
            initialScope: String,
            initialQuery: String,
            initialSort: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SearchViewModel(
                    repository = repository,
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

fun albumCount(scope: SearchScope, browse: LibraryBrowse): Int = when (scope) {
    SearchScope.Global -> browse.allCount
    SearchScope.All -> browse.allCount
    SearchScope.Favorites -> browse.favoritesCount
    SearchScope.Trash -> browse.trashCount
    is SearchScope.Folder -> browse.albums.find { it.path == scope.path }?.count ?: 0
}
