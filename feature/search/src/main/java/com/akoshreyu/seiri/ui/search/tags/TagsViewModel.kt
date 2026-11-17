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
    val chips: List<TagTile> = emptyList(),
    val tiles: List<TagTile> = emptyList(),
    val selected: Set<TagKey> = emptySet(),
)

class TagsViewModel(
    private val repository: MediaRepository,
) : ViewModel() {
    private val catalog = MutableStateFlow<List<TagTile>>(emptyList())
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(TagSort.Count)
    private val selected = MutableStateFlow<Set<TagKey>>(emptySet())
    private val loading = MutableStateFlow(true)
    private var loadedOnce = false

    val ui: StateFlow<TagsUiState> = combine(catalog, query, sort, selected, loading) { tags, text, order, chosen, busy ->
        val view = TagDirectory.present(tags.map { it.toRef() }, text, order)
        val byKey = tags.associateBy { it.key }
        TagsUiState(
            loading = busy && !loadedOnce,
            query = text,
            sort = order,
            chips = view.chips.mapNotNull { byKey[TagKey(it.name, it.category)] },
            tiles = view.tiles.mapNotNull { byKey[TagKey(it.name, it.category)] },
            selected = chosen,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TagsUiState())

    init {
        viewModelScope.launch {
            // Viewer saves publish a new badge map. Reload without flashing the spinner.
            repository.tagBadges.drop(1).collect { refresh() }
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

    fun toggle(key: TagKey) {
        selected.value = if (key in selected.value) selected.value - key else selected.value + key
    }

    fun clearSelection() {
        selected.value = emptySet()
    }

    /** AND query for the current selection. Empty when nothing is selected. */
    fun selectedQuery(): String = TagDirectory.andQuery(chosenRefs())

    fun queryFor(key: TagKey): String =
        catalog.value.firstOrNull { it.key == key }?.let { TagDirectory.andQuery(listOf(it.toRef())) }.orEmpty()

    private fun chosenRefs(): List<TagRef> =
        catalog.value.filter { it.key in selected.value }.map { it.toRef() }

    private fun TagCatalogEntry.toTile() = TagTile(
        name = name,
        displayName = displayName,
        category = category,
        count = count,
        cover = cover,
    )

    companion object {
        fun factory(repository: MediaRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { TagsViewModel(repository) }
        }
    }
}
