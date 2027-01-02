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

/**
 * Filter sheet controls and the chips they replace.
 * The sheet does not keep a second query: [apply] writes these controls back onto the chip list.
 * Rating toggles are include-only. An exclude rating stays a chip on the bar.
 */
object FilterSheet {
    data class Controls(
        val tags: List<SearchChip.Tag> = emptyList(),
        val includeRatings: List<String> = emptyList(),
        val includeTypes: List<String> = emptyList(),
        val includeFormats: List<String> = emptyList(),
        val size: ValueBounds? = null,
        val modified: ValueBounds? = null,
        val taken: ValueBounds? = null,
        val includeFolders: List<String> = emptyList(),
        val tagStatus: SearchChip.TagStatus? = null,
        val tagCount: ValueBounds? = null,
        val favorite: SearchChip.Favorite? = null,
        val fileName: String? = null,
    )

    sealed interface FieldEdit {
        data object Clear : FieldEdit
        data object Typing : FieldEdit
        data class Value(val bounds: ValueBounds) : FieldEdit
    }

    fun read(chips: List<SearchChip>): Controls = Controls(
        tags = chips.filterIsInstance<SearchChip.Tag>(),
        includeRatings = chips.filterIsInstance<SearchChip.Rating>()
            .filter { it.polarity == ChipPolarity.Include }
            .map { it.rating }
            .distinct(),
        includeTypes = chips.filterIsInstance<SearchChip.Type>()
            .filter { it.polarity == ChipPolarity.Include }
            .map { it.type }
            .distinct(),
        includeFormats = chips.filterIsInstance<SearchChip.Format>()
            .filter { it.polarity == ChipPolarity.Include }
            .map { it.extension }
            .distinct(),
        size = shownFold(chips.filterIsInstance<SearchChip.Size>().map { it.bounds }) { SearchChip.Size(it) },
        modified = foldBounds(chips.filterIsInstance<SearchChip.Modified>().map { it.bounds }),
        taken = foldBounds(chips.filterIsInstance<SearchChip.Taken>().map { it.bounds }),
        includeFolders = chips.filterIsInstance<SearchChip.Folder>()
            .filter { it.polarity == ChipPolarity.Include }
            .map { it.name }
            .distinctBy { it.lowercase() },
        tagStatus = chips.filterIsInstance<SearchChip.TagStatus>()
            .firstOrNull { it.polarity == ChipPolarity.Include },
        tagCount = shownFold(chips.filterIsInstance<SearchChip.TagCount>().map { it.bounds }) { SearchChip.TagCount(it) },
        favorite = chips.filterIsInstance<SearchChip.Favorite>().firstOrNull(),
        fileName = chips.filterIsInstance<SearchChip.FileName>()
            .firstOrNull { it.polarity == ChipPolarity.Include }
            ?.text,
    )

    fun toChips(controls: Controls): List<SearchChip> = buildList {
        addAll(controls.tags)
        controls.includeRatings.mapNotNull { TagNormalizer.canonicalRating(it) }
            .distinct()
            .sortedBy { ratingRank(it) }
            .forEach { add(SearchChip.Rating(it, ChipPolarity.Include)) }
        controls.includeTypes.map { it.lowercase() }
            .filter { it in types }
            .distinct()
            .sortedBy { typeRank(it) }
            .forEach { add(SearchChip.Type(it, ChipPolarity.Include)) }
        controls.includeFormats.map { cleanExtension(it) }
            .filter { extension.matches(it) }
            .distinct()
            .sorted()
            .forEach { add(SearchChip.Format(it, ChipPolarity.Include)) }
        controls.size?.let { add(SearchChip.Size(it)) }
        controls.modified?.let { add(SearchChip.Modified(it)) }
        controls.taken?.let { add(SearchChip.Taken(it)) }
        distinctNames(controls.includeFolders).forEach { add(SearchChip.Folder(it, ChipPolarity.Include)) }
        controls.tagStatus?.takeIf { it.polarity == ChipPolarity.Include }?.let { add(it) }
        controls.tagCount?.let { add(SearchChip.TagCount(it)) }
        controls.favorite?.let { add(it) }
        controls.fileName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let {
            add(SearchChip.FileName(it, ChipPolarity.Include))
        }
    }

    /**
     * Keeps chips the sheet does not edit, then one copy of [controls].
     * A size or count fold that [SearchGrammar.canonical] cannot parse back to the same bounds is
     * left as the original chips, and so is an empty intersection. Writing either one back would
     * drop the chips or replace them with `0`.
     */
    fun apply(chips: List<SearchChip>, controls: Controls): List<SearchChip> =
        write(chips, controls, forced = emptySet())

    fun addTag(
        chips: List<SearchChip>,
        name: String,
        category: String,
        polarity: ChipPolarity,
        lexicon: SearchLexicon,
    ): List<SearchChip> {
        val normalized = TagNormalizer.normalize(name)
        if (category == TagCategory.RATING) {
            val rating = TagNormalizer.canonicalRating(normalized) ?: return chips
            val use = if (polarity == ChipPolarity.AnyOf) ChipPolarity.Include else polarity
            return SearchGrammar.add(chips, SearchChip.Rating(rating, use))
        }
        if (!lexicon.hasExact(normalized, category)) return chips
        return SearchGrammar.add(chips, SearchChip.Tag(normalized, category, polarity))
    }

    fun removeTag(chips: List<SearchChip>, tag: SearchChip.Tag): List<SearchChip> =
        chips.filterNot { it == tag }

    fun toggleRating(chips: List<SearchChip>, rating: String): List<SearchChip> {
        val canonical = TagNormalizer.canonicalRating(rating) ?: return chips
        val controls = read(chips)
        val next = if (canonical in controls.includeRatings) {
            controls.includeRatings.filterNot { it == canonical }
        } else {
            controls.includeRatings + canonical
        }
        return apply(chips, controls.copy(includeRatings = next))
    }

    fun toggleType(chips: List<SearchChip>, type: String): List<SearchChip> {
        val clean = type.lowercase()
        if (clean !in types) return chips
        val controls = read(chips)
        val next = if (clean in controls.includeTypes) {
            controls.includeTypes.filterNot { it == clean }
        } else {
            controls.includeTypes + clean
        }
        return apply(chips, controls.copy(includeTypes = next))
    }

    fun toggleFormat(chips: List<SearchChip>, raw: String): List<SearchChip> {
        val clean = cleanExtension(raw)
        if (!extension.matches(clean)) return chips
        val controls = read(chips)
        val next = if (clean in controls.includeFormats) {
            controls.includeFormats.filterNot { it == clean }
        } else {
            controls.includeFormats + clean
        }
        return apply(chips, controls.copy(includeFormats = next))
    }

    /** Tri-state cycle for format chip: Inactive -> Include (+) -> Exclude (-) -> Inactive. */
    fun cycleFormat(chips: List<SearchChip>, raw: String): List<SearchChip> {
        val clean = cleanExtension(raw)
        if (!extension.matches(clean)) return chips
        val current = chips.filterIsInstance<SearchChip.Format>().firstOrNull { it.extension == clean }
        return when (current?.polarity) {
            null -> chips + SearchChip.Format(clean, ChipPolarity.Include)
            ChipPolarity.Include -> chips.map { if (it == current) SearchChip.Format(clean, ChipPolarity.Exclude) else it }
            ChipPolarity.Exclude, ChipPolarity.AnyOf -> chips.filterNot { it == current }
        }
    }

    fun toggleFolder(chips: List<SearchChip>, name: String): List<SearchChip> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return chips
        val controls = read(chips)
        val has = controls.includeFolders.any { it.equals(trimmed, ignoreCase = true) }
        val next = if (has) {
            controls.includeFolders.filterNot { it.equals(trimmed, ignoreCase = true) }
        } else {
            controls.includeFolders + trimmed
        }
        return apply(chips, controls.copy(includeFolders = next))
    }

    /** Tri-state cycle for folder chip: Inactive -> Include (+) -> Exclude (-) -> Inactive. */
    fun cycleFolder(chips: List<SearchChip>, name: String): List<SearchChip> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return chips
        val current = chips.filterIsInstance<SearchChip.Folder>().firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
        return when (current?.polarity) {
            null -> chips + SearchChip.Folder(trimmed, ChipPolarity.Include)
            ChipPolarity.Include -> chips.map { if (it == current) SearchChip.Folder(trimmed, ChipPolarity.Exclude) else it }
            ChipPolarity.Exclude, ChipPolarity.AnyOf -> chips.filterNot { it == current }
        }
    }

    fun setStatus(chips: List<SearchChip>, tagged: Boolean?): List<SearchChip> {
        val status = tagged?.let { SearchChip.TagStatus(tagged = it) }
        val controls = read(chips)
        if (controls.tagStatus == status) return chips
        return apply(chips, controls.copy(tagStatus = status))
    }

    fun setFavorite(chips: List<SearchChip>, favorite: Boolean?): List<SearchChip> {
        val without = chips.filterNot { it is SearchChip.Favorite }
        return if (favorite == null) without else without + SearchChip.Favorite(favorite = favorite)
    }

    fun setSize(chips: List<SearchChip>, bounds: ValueBounds?): List<SearchChip> {
        val controls = read(chips)
        if (controls.size == bounds && (bounds == null || chips.count { it is SearchChip.Size } <= 1)) return chips
        return write(chips, controls.copy(size = bounds), forced = setOf(BoundsKind.Size))
    }

    fun setModified(chips: List<SearchChip>, bounds: ValueBounds?): List<SearchChip> {
        val controls = read(chips)
        if (controls.modified == bounds && (bounds == null || chips.count { it is SearchChip.Modified } <= 1)) return chips
        return write(chips, controls.copy(modified = bounds), forced = setOf(BoundsKind.Modified))
    }

    fun setTaken(chips: List<SearchChip>, bounds: ValueBounds?): List<SearchChip> {
        val controls = read(chips)
        if (controls.taken == bounds && (bounds == null || chips.count { it is SearchChip.Taken } <= 1)) return chips
        return write(chips, controls.copy(taken = bounds), forced = setOf(BoundsKind.Taken))
    }

    fun setCount(chips: List<SearchChip>, bounds: ValueBounds?): List<SearchChip> {
        val controls = read(chips)
        if (controls.tagCount == bounds && (bounds == null || chips.count { it is SearchChip.TagCount } <= 1)) return chips
        return write(chips, controls.copy(tagCount = bounds), forced = setOf(BoundsKind.Count))
    }

    fun setFileName(chips: List<SearchChip>, text: String): List<SearchChip> {
        val cleaned = text.trim().lowercase().ifEmpty { null }
        val controls = read(chips)
        if (controls.fileName == cleaned && chips.count { it is SearchChip.FileName && it.polarity == ChipPolarity.Include } <= 1) {
            return chips
        }
        return apply(chips, controls.copy(fileName = cleaned))
    }

    fun sizeField(text: String): FieldEdit = boundsField("size", text) { (it as? SearchChip.Size)?.bounds }

    fun countField(text: String): FieldEdit = boundsField("tag_count", text) { (it as? SearchChip.TagCount)?.bounds }

    fun modifiedField(text: String, zone: ZoneId): FieldEdit =
        boundsField("modified", text, zone) { (it as? SearchChip.Modified)?.bounds }

    fun takenField(text: String, zone: ZoneId): FieldEdit =
        boundsField("taken", text, zone) { (it as? SearchChip.Taken)?.bounds }

    /** Extensions on visible file names. No built-in format list. */
    fun extensionsIn(names: Iterable<String>): List<String> {
        val found = LinkedHashSet<String>()
        for (name in names) {
            val clean = cleanExtension(name.substringAfterLast('.', missingDelimiterValue = ""))
            if (name.lastIndexOf('.') <= 0) continue
            if (extension.matches(clean)) found += clean
        }
        return found.sorted()
    }

    /** Library extensions plus any extension already on a chip. */
    fun formatChoices(extensions: Iterable<String>, chips: List<SearchChip>): List<String> {
        val extra = chips.filterIsInstance<SearchChip.Format>().map { it.extension }
        return (extensions + extra)
            .map { cleanExtension(it) }
            .filter { extension.matches(it) }
            .distinct()
            .sorted()
    }

    /** Body of one chip, without the prefix, so a field can show the token the bar uses. */
    fun fieldText(chip: SearchChip, zone: ZoneId): String {
        val token = SearchGrammar.canonical(listOf(chip), zone)
        val colon = token.indexOf(':')
        val body = if (colon < 0) token else token.substring(colon + 1)
        if ((chip is SearchChip.Size || chip is SearchChip.TagCount) && !prints(chip)) return ""
        if (misleadingZero(chip, body)) return ""
        return body
    }

    private fun boundsField(
        prefix: String,
        text: String,
        zone: ZoneId = SearchGrammar.UTC,
        boundsOf: (SearchChip) -> ValueBounds?,
    ): FieldEdit {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return FieldEdit.Clear
        val parsed = SearchGrammar.parse("$prefix:$trimmed", SearchLexicon.EMPTY, zone)
        val bounds = parsed.singleOrNull()?.let(boundsOf) ?: return FieldEdit.Typing
        return FieldEdit.Value(bounds)
    }

    private fun owned(chip: SearchChip): Boolean = when (chip) {
        is SearchChip.Tag -> true
        is SearchChip.Rating -> chip.polarity == ChipPolarity.Include
        is SearchChip.Type -> chip.polarity == ChipPolarity.Include
        is SearchChip.Format -> chip.polarity == ChipPolarity.Include
        is SearchChip.Folder -> chip.polarity == ChipPolarity.Include
        is SearchChip.FileName -> chip.polarity == ChipPolarity.Include
        is SearchChip.TagStatus -> chip.polarity == ChipPolarity.Include
        is SearchChip.Favorite -> true
        is SearchChip.Size, is SearchChip.Modified, is SearchChip.Taken, is SearchChip.TagCount -> true
        is SearchChip.Invalid -> false
    }

    /** One bounds for every chip of a kind. An empty intersection cannot be shown as one chip. */
    private fun foldBounds(bounds: List<ValueBounds>): ValueBounds? {
        if (bounds.isEmpty()) return null
        var folded = bounds[0]
        for (index in 1 until bounds.size) {
            folded = intersect(folded, bounds[index]) ?: return null
        }
        return folded
    }

    /** Like [foldBounds], but null when several chips fold into a token that does not parse back. */
    private fun shownFold(bounds: List<ValueBounds>, toChip: (ValueBounds) -> SearchChip): ValueBounds? {
        val folded = foldBounds(bounds) ?: return null
        if (bounds.size > 1 && !prints(toChip(folded))) return null
        return folded
    }

    private enum class BoundsKind { Size, Modified, Taken, Count }

    private fun write(chips: List<SearchChip>, controls: Controls, forced: Set<BoundsKind>): List<SearchChip> {
        val kept = HashSet<BoundsKind>()
        fun consider(
            kind: BoundsKind,
            existing: Int,
            desired: ValueBounds?,
            checkPrint: Boolean,
            toChip: (ValueBounds) -> SearchChip,
        ) {
            if (kind in forced || existing == 0) return
            if (desired == null || (checkPrint && !prints(toChip(desired)))) kept += kind
        }
        consider(BoundsKind.Size, chips.count { it is SearchChip.Size }, controls.size, true) { SearchChip.Size(it) }
        consider(BoundsKind.Modified, chips.count { it is SearchChip.Modified }, controls.modified, false) { SearchChip.Modified(it) }
        consider(BoundsKind.Taken, chips.count { it is SearchChip.Taken }, controls.taken, false) { SearchChip.Taken(it) }
        consider(BoundsKind.Count, chips.count { it is SearchChip.TagCount }, controls.tagCount, true) { SearchChip.TagCount(it) }
        val desired = toChips(controls).filterNot { boundsKind(it) in kept }
        if (chips.none { replaced(it, kept) }) return chips + desired
        val result = ArrayList<SearchChip>(chips.size + desired.size)
        var placed = false
        for (chip in chips) {
            val kind = boundsKind(chip)
            if (kind != null && kind in kept) {
                result += chip
            } else if (!owned(chip)) {
                result += chip
            } else if (!placed) {
                result += desired
                placed = true
            }
        }
        return result
    }

    private fun replaced(chip: SearchChip, kept: Set<BoundsKind>): Boolean = owned(chip) && boundsKind(chip) !in kept

    private fun boundsKind(chip: SearchChip): BoundsKind? = when (chip) {
        is SearchChip.Size -> BoundsKind.Size
        is SearchChip.Modified -> BoundsKind.Modified
        is SearchChip.Taken -> BoundsKind.Taken
        is SearchChip.TagCount -> BoundsKind.Count
        else -> null
    }

    /** True when [chip] formats to a token that parses back to the same chip. */
    private fun prints(chip: SearchChip): Boolean {
        val text = SearchGrammar.canonical(listOf(chip), SearchGrammar.UTC)
        val parsed = SearchGrammar.parse(text, SearchLexicon.EMPTY, SearchGrammar.UTC)
        return parsed.size == 1 && parsed[0] == chip
    }

    private fun misleadingZero(chip: SearchChip, body: String): Boolean {
        val bounds = when (chip) {
            is SearchChip.Size -> chip.bounds
            is SearchChip.Modified -> chip.bounds
            is SearchChip.Taken -> chip.bounds
            is SearchChip.TagCount -> chip.bounds
            else -> return false
        }
        if (bounds.lower == 0L && bounds.upper == 0L && !bounds.lowerExclusive && !bounds.upperExclusive) return false
        return body == "0" || body.matches(zeroUnit)
    }

    private fun distinctNames(names: List<String>): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        for (name in names) {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) continue
            if (seen.add(trimmed.lowercase())) out += trimmed
        }
        return out
    }

    private fun cleanExtension(raw: String): String = raw.trim().lowercase().removePrefix(".")

    private fun ratingRank(rating: String): Int = ratingOrder.indexOf(rating).let { if (it < 0) ratingOrder.size else it }

    private fun typeRank(type: String): Int = typeOrder.indexOf(type).let { if (it < 0) typeOrder.size else it }

    private val ratingOrder = listOf("general", "sensitive", "questionable", "explicit")
    private val typeOrder = listOf("image", "video")
    private val types = setOf("image", "video")
    private val extension = Regex("[a-z0-9]{1,8}")
    private val zeroUnit = Regex("0(b|kb|mb|gb)")
}
