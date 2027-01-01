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
import com.akoshreyu.seiri.tags.TagCategory
import com.akoshreyu.seiri.tags.search.ChipPolarity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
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
    val ratingTiles: List<TagTile> = emptyList(),
    val artistTiles: List<TagTile> = emptyList(),
    val franchiseTiles: List<TagTile> = emptyList(),
    val characterTiles: List<TagTile> = emptyList(),
    val metaTiles: List<TagTile> = emptyList(),
    val generalTiles: List<TagTile> = emptyList(),
    val selected: Map<TagKey, ChipPolarity> = emptyMap(),
    val selectedLabels: Map<TagKey, String> = emptyMap(),
    val collapsedCategories: Set<String> = emptySet(),
    val showCounts: Boolean = true,
    val groupByCategory: Boolean = true,
)

private data class TagDisplayConfig(
    val sort: TagSort,
    val collapsedCategories: Set<String>,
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
    private val collapsedCategories = MutableStateFlow<Set<String>>(emptySet())
    private val showCounts = MutableStateFlow(true)
    private val groupByCategory = MutableStateFlow(true)
    private val loading = MutableStateFlow(repository.tagCatalogFlow.value == null)
    private var loadedOnce = repository.tagCatalogFlow.value != null
    private var refreshJob: Job? = null

    init {
        repository.tagCatalogFlow.value?.let { cached ->
            catalog.value = cached.map { it.toTile() }
        }
    }

    private val displayConfig = combine(sort, collapsedCategories, showCounts, groupByCategory) { s, c, sc, g ->
        TagDisplayConfig(s, c, sc, g)
    }

    val ui: StateFlow<TagsUiState> = combine(catalog, query, selected, displayConfig, loading) { tags, text, chosen, config, busy ->
        val needle = text.trim()
        val filtered = ArrayList<TagTile>(tags.size)
        for (tag in tags) {
            if (tag.count <= 0) continue
            if (needle.isEmpty() || TagDirectory.matchesQuery(tag.displayName, tag.name, needle)) {
                filtered.add(tag)
            }
        }
        val sortedTiles = when (config.sort) {
            TagSort.Count -> filtered.sortedWith(tileByCount)
            TagSort.Name -> filtered.sortedWith(tileByName)
        }
        val rating = ArrayList<TagTile>()
        val artists = ArrayList<TagTile>()
        val franchises = ArrayList<TagTile>()
        val characters = ArrayList<TagTile>()
        val meta = ArrayList<TagTile>()
        val general = ArrayList<TagTile>()
        val chosenLabels = if (chosen.isEmpty()) emptyMap() else HashMap<TagKey, String>(chosen.size)
        for (tile in sortedTiles) {
            if (chosen.isNotEmpty() && tile.key in chosen) {
                (chosenLabels as MutableMap)[tile.key] = tile.displayName
            }
            when (tile.category) {
                TagCategory.RATING -> rating.add(tile)
                TagCategory.ARTIST -> artists.add(tile)
                TagCategory.FRANCHISE -> franchises.add(tile)
                TagCategory.CHARACTER -> characters.add(tile)
                TagCategory.META -> meta.add(tile)
                else -> general.add(tile)
            }
        }
        TagsUiState(
            loading = busy && !loadedOnce,
            query = text,
            sort = config.sort,
            tiles = sortedTiles,
            ratingTiles = rating,
            artistTiles = artists,
            franchiseTiles = franchises,
            characterTiles = characters,
            metaTiles = meta,
            generalTiles = general,
            selected = chosen,
            selectedLabels = chosenLabels,
            collapsedCategories = config.collapsedCategories,
            showCounts = config.showCounts,
            groupByCategory = config.groupByCategory,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TagsUiState(loading = !loadedOnce))

    init {
        viewModelScope.launch {
            repository.tagCatalogFlow.collect { cached ->
                if (cached != null) {
                    catalog.value = cached.map { it.toTile() }
                    loadedOnce = true
                    loading.value = false
                }
            }
        }
        if (preferences != null) {
            viewModelScope.launch {
                val defaultSort = preferences.tagDefaultSort.first()
                sort.value = if (defaultSort == "name") TagSort.Name else TagSort.Count
            }
            viewModelScope.launch {
                preferences.tagShowCounts.collect { showCounts.value = it }
            }
            viewModelScope.launch {
                preferences.tagCollapsedCategories.collect { collapsedCategories.value = it }
            }
            viewModelScope.launch {
                preferences.tagGroupByCategory.collect { groupByCategory.value = it }
            }
        }
        if (!loadedOnce) refresh()
    }

    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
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

    fun toggleCategoryCollapsed(category: String) {
        val current = collapsedCategories.value
        val nextCollapsed = category !in current
        collapsedCategories.value = if (nextCollapsed) current + category else current - category
        if (preferences != null) {
            viewModelScope.launch {
                preferences.setTagCategoryCollapsed(category, nextCollapsed)
            }
        }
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

    private fun TagTile.label(): String = displayName.ifBlank { name }

    companion object {
        private val tileByCount = Comparator<TagTile> { a, b ->
            val countCmp = b.count.compareTo(a.count)
            if (countCmp != 0) return@Comparator countCmp
            val labelA = a.displayName.ifBlank { a.name }
            val labelB = b.displayName.ifBlank { b.name }
            val labelCmp = String.CASE_INSENSITIVE_ORDER.compare(labelA, labelB)
            if (labelCmp != 0) return@Comparator labelCmp
            val catCmp = a.category.compareTo(b.category)
            if (catCmp != 0) return@Comparator catCmp
            a.name.compareTo(b.name)
        }

        private val tileByName = Comparator<TagTile> { a, b ->
            val labelA = a.displayName.ifBlank { a.name }
            val labelB = b.displayName.ifBlank { b.name }
            val labelCmp = String.CASE_INSENSITIVE_ORDER.compare(labelA, labelB)
            if (labelCmp != 0) return@Comparator labelCmp
            val catCmp = a.category.compareTo(b.category)
            if (catCmp != 0) return@Comparator catCmp
            a.name.compareTo(b.name)
        }

        fun factory(repository: MediaRepository, preferences: UserPreferences? = null): ViewModelProvider.Factory = viewModelFactory {
            initializer { TagsViewModel(repository, preferences) }
        }
    }
}
