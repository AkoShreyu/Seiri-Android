/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search.tags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.TagCatalogEntry
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.tags.search.ChipPolarity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TagKey(val name: String, val category: String)

data class TagTile(
    val name: String,
    val displayName: String,
    val category: String,
    val count: Int,
    val cover: MediaItem?,
) {
    val key: TagKey get() = TagKey(name, category)

    fun toRef(): TagRef = TagRef(name, displayName, category, count)
}

data class TagsUiState(
    val loading: Boolean = true,
    val query: String = "",
    val sort: TagSort = TagSort.Count,
    val tiles: List<TagTile> = emptyList(),
    val selected: Map<TagKey, ChipPolarity> = emptyMap(),
    val charactersCollapsed: Boolean = false,
    val showCounts: Boolean = true,
    val groupByCategory: Boolean = true,
)

private data class TagDisplayConfig(
    val sort: TagSort,
    val charactersCollapsed: Boolean,
    val showCounts: Boolean,
    val groupByCategory: Boolean,
)

class TagsViewModel(
    private val repository: MediaRepository,
    private val preferences: UserPreferences? = null,
) : ViewModel() {
    private val catalog = MutableStateFlow<List<TagTile>>(emptyList())
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(TagSort.Count)
    private val selected = MutableStateFlow<Map<TagKey, ChipPolarity>>(emptyMap())
    private val charactersCollapsed = MutableStateFlow(false)
    private val showCounts = MutableStateFlow(true)
    private val groupByCategory = MutableStateFlow(true)
    private val loading = MutableStateFlow(true)
    private var loadedOnce = false

    private val displayConfig = combine(sort, charactersCollapsed, showCounts, groupByCategory) { s, c, sc, g ->
        TagDisplayConfig(s, c, sc, g)
    }

    val ui: StateFlow<TagsUiState> = combine(catalog, query, selected, displayConfig, loading) { tags, text, chosen, config, busy ->
        val view = TagDirectory.present(tags.map { it.toRef() }, text, config.sort)
        val byKey = tags.associateBy { it.key }
        TagsUiState(
            loading = busy && !loadedOnce,
            query = text,
            sort = config.sort,
            tiles = view.tiles.mapNotNull { byKey[TagKey(it.name, it.category)] },
            selected = chosen,
            charactersCollapsed = config.charactersCollapsed,
            showCounts = config.showCounts,
            groupByCategory = config.groupByCategory,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TagsUiState())

    init {
        viewModelScope.launch {
            // Viewer saves publish a new badge map. Reload without flashing the spinner.
            repository.tagBadges.drop(1).collect { refresh() }
        }
        if (preferences != null) {
            viewModelScope.launch {
                preferences.tagDefaultSort.collect { defaultSort ->
                    if (!loadedOnce) {
                        sort.value = if (defaultSort == "name") TagSort.Name else TagSort.Count
                    }
                }
            }
            viewModelScope.launch {
                preferences.tagShowCounts.collect { showCounts.value = it }
            }
            viewModelScope.launch {
                preferences.tagAutoCollapseCharacters.collect { autoCollapse ->
                    if (!loadedOnce) {
                        charactersCollapsed.value = autoCollapse
                    }
                }
            }
            viewModelScope.launch {
                preferences.tagGroupByCategory.collect { groupByCategory.value = it }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            if (!loadedOnce) loading.value = true
            catalog.value = repository.tagCatalog().map { it.toTile() }
            loadedOnce = true
            loading.value = false
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun toggleSort() {
        sort.value = if (sort.value == TagSort.Count) TagSort.Name else TagSort.Count
    }

    fun toggleCharactersCollapsed() {
        charactersCollapsed.value = !charactersCollapsed.value
    }

    /** Cycles polarity: Unselected -> Include (AND) -> Exclude (NOT) -> AnyOf (OR) -> Unselected. */
    fun cycle(key: TagKey) {
        val current = selected.value[key]
        val updated = selected.value.toMutableMap()
        when (current) {
            null -> updated[key] = ChipPolarity.Include
            ChipPolarity.Include -> updated[key] = ChipPolarity.Exclude
            ChipPolarity.Exclude -> updated[key] = ChipPolarity.AnyOf
            ChipPolarity.AnyOf -> updated.remove(key)
        }
        selected.value = updated
    }

    fun setPolarity(key: TagKey, polarity: ChipPolarity) {
        val updated = selected.value.toMutableMap()
        updated[key] = polarity
        selected.value = updated
    }

    fun removeSelection(key: TagKey) {
        val updated = selected.value.toMutableMap()
        updated.remove(key)
        selected.value = updated
    }

    fun toggle(key: TagKey) {
        cycle(key)
    }

    fun clearSelection() {
        selected.value = emptyMap()
    }

    /** Query string for the current selection honoring polarities. Empty when nothing is selected. */
    fun selectedQuery(): String {
        val byKey = catalog.value.associateBy { it.key }
        val mapped = selected.value.mapNotNull { (key, polarity) ->
            byKey[key]?.toRef()?.let { it to polarity }
        }.toMap()
        return TagDirectory.buildQuery(mapped)
    }

    fun queryFor(key: TagKey): String =
        catalog.value.firstOrNull { it.key == key }?.let { TagDirectory.andQuery(listOf(it.toRef())) }.orEmpty()

    private fun TagCatalogEntry.toTile() = TagTile(
        name = name,
        displayName = displayName,
        category = category,
        count = count,
        cover = cover,
    )

    companion object {
        fun factory(repository: MediaRepository, preferences: UserPreferences? = null): ViewModelProvider.Factory = viewModelFactory {
            initializer { TagsViewModel(repository, preferences) }
        }
    }
}
