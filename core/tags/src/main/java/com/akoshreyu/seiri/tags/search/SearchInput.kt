/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags.search

import com.akoshreyu.seiri.tags.TagCategory
import com.akoshreyu.seiri.tags.TagNormalizer
import java.time.ZoneId

/** Draft field edits. Chips live beside the field, so this only changes [SearchState.draft] plus commits. */
object SearchInput {
    fun replaceText(state: SearchState, next: String, lexicon: SearchLexicon, zone: ZoneId): SearchState {
        if (next == state.draft) return state.copy(selected = null)
        val typedOne = state.selected == null &&
            next.length == state.draft.length + 1 &&
            next.startsWith(state.draft)
        if (typedOne) {
            val added = next.last()
            if (added != ' ') return state.copy(draft = next, selected = null)
            return when (val outcome = SearchGrammar.onSpace(state.draft, lexicon, zone)) {
                is SearchGrammar.SpaceResult.Commit -> state.copy(
                    chips = SearchGrammar.add(state.chips, outcome.chip),
                    draft = "",
                    selected = null,
                )
                SearchGrammar.SpaceResult.Keep -> state.copy(draft = next, selected = null)
            }
        }
        if (next.length < state.draft.length && state.draft.startsWith(next)) {
            return state.copy(draft = next, selected = null)
        }
        val pasted = SearchGrammar.parsePaste(next, lexicon, zone)
        var chips = state.chips
        for (chip in pasted.chips) chips = SearchGrammar.add(chips, chip)
        return state.copy(chips = chips, draft = pasted.draft, selected = null)
    }

    /** Exact tag becomes a chip. Anything else becomes an invalid chip and must not run a search. */
    fun enter(state: SearchState, lexicon: SearchLexicon, zone: ZoneId): SearchState {
        if (state.draft.isBlank()) return state
        var chips = state.chips
        for (chip in SearchGrammar.parse(state.draft, lexicon, zone)) {
            chips = SearchGrammar.add(chips, chip)
        }
        return state.copy(chips = chips, draft = "", selected = null)
    }

    fun backspace(state: SearchState): SearchState {
        if (state.draft.isNotEmpty()) {
            return state.copy(draft = state.draft.dropLast(1), selected = null)
        }
        if (state.chips.isEmpty()) return state
        val selected = state.selected
        if (selected == null) return state.copy(selected = state.chips.lastIndex)
        val index = selected.coerceIn(0, state.chips.lastIndex)
        return state.copy(
            chips = state.chips.filterIndexed { chipIndex, _ -> chipIndex != index },
            selected = null,
        )
    }

    fun pick(state: SearchState, name: String, category: String, lexicon: SearchLexicon): SearchState {
        val polarity = SearchGrammar.suggestion(state.draft)?.polarity ?: ChipPolarity.Include
        val normalized = TagNormalizer.normalize(name)
        val chip = if (category == TagCategory.RATING) {
            val rating = TagNormalizer.canonicalRating(normalized) ?: normalized
            SearchChip.Rating(rating, polarity)
        } else {
            SearchChip.Tag(normalized, category, polarity)
        }
        if (chip is SearchChip.Tag && !lexicon.hasExact(chip.name, chip.category)) return state
        return state.copy(chips = SearchGrammar.add(state.chips, chip), draft = "", selected = null)
    }

    fun setPolarity(state: SearchState, index: Int, polarity: ChipPolarity): SearchState {
        val chip = state.chips.getOrNull(index) ?: return state
        val updated = chip.withPolarity(polarity) ?: return state
        return state.copy(chips = place(state.chips, index, updated), selected = null)
    }

    fun remove(state: SearchState, index: Int): SearchState {
        if (index !in state.chips.indices) return state
        return state.copy(
            chips = state.chips.filterIndexed { chipIndex, _ -> chipIndex != index },
            selected = null,
        )
    }

    private fun place(chips: List<SearchChip>, index: Int, chip: SearchChip): List<SearchChip> {
        val without = chips.filterIndexed { chipIndex, _ -> chipIndex != index }
        val merged = SearchGrammar.add(without, chip)
        if (merged.size == without.size) return merged
        val body = merged.dropLast(1).toMutableList()
        body.add(index.coerceIn(0, body.size), merged.last())
        return body
    }
}
