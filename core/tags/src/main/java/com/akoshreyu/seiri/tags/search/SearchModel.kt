/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags.search

/** Include, exclude (`-`), or the single any-of group (`~`). */
enum class ChipPolarity {
    Include,
    Exclude,
    AnyOf,
}

/**
 * Inclusive or exclusive ends. A null side is open.
 * Size values are bytes, dates are epoch millis, tag counts are the count.
 */
data class ValueBounds(
    val lower: Long? = null,
    val lowerExclusive: Boolean = false,
    val upper: Long? = null,
    val upperExclusive: Boolean = false,
) {
    fun contains(value: Long): Boolean {
        if (lower != null) {
            if (value < lower || (lowerExclusive && value == lower)) return false
        }
        if (upper != null) {
            if (value > upper || (upperExclusive && value == upper)) return false
        }
        return true
    }

    fun isEmpty(): Boolean {
        if (lower == null || upper == null) return false
        if (lower > upper) return true
        if (lower == upper && (lowerExclusive || upperExclusive)) return true
        return false
    }
}

fun intersect(left: ValueBounds, right: ValueBounds): ValueBounds? {
    val lower = tighterLower(left, right)
    val upper = tighterUpper(left, right)
    val merged = ValueBounds(
        lower = lower?.first,
        lowerExclusive = lower?.second ?: false,
        upper = upper?.first,
        upperExclusive = upper?.second ?: false,
    )
    return if (merged.isEmpty()) null else merged
}

sealed interface SearchChip {
    val polarity: ChipPolarity

    data class Tag(
        val name: String,
        val category: String?,
        override val polarity: ChipPolarity,
    ) : SearchChip

    data class Rating(
        val rating: String,
        override val polarity: ChipPolarity,
    ) : SearchChip

    data class FileName(
        val text: String,
        override val polarity: ChipPolarity,
    ) : SearchChip

    data class Type(
        val type: String,
        override val polarity: ChipPolarity,
    ) : SearchChip

    data class Format(
        val extension: String,
        override val polarity: ChipPolarity,
    ) : SearchChip

    data class Size(
        val bounds: ValueBounds,
        override val polarity: ChipPolarity = ChipPolarity.Include,
    ) : SearchChip

    data class Modified(
        val bounds: ValueBounds,
        override val polarity: ChipPolarity = ChipPolarity.Include,
    ) : SearchChip

    data class Taken(
        val bounds: ValueBounds,
        override val polarity: ChipPolarity = ChipPolarity.Include,
    ) : SearchChip

    data class Folder(
        val name: String,
        override val polarity: ChipPolarity,
    ) : SearchChip

    data class TagStatus(
        val tagged: Boolean,
        override val polarity: ChipPolarity = ChipPolarity.Include,
    ) : SearchChip

    data class TagCount(
        val bounds: ValueBounds,
        override val polarity: ChipPolarity = ChipPolarity.Include,
    ) : SearchChip

    data class Favorite(
        val favorite: Boolean,
        override val polarity: ChipPolarity = ChipPolarity.Include,
    ) : SearchChip

    data class Invalid(
        val text: String,
        val reason: String,
    ) : SearchChip {
        override val polarity: ChipPolarity get() = ChipPolarity.Include
    }
}

/** What a tag-status chip actually requires after `-`. */
fun SearchChip.TagStatus.effectiveTagged(): Boolean = if (polarity == ChipPolarity.Exclude) !tagged else tagged

/** What a favorite chip actually requires after `-`. */
fun SearchChip.Favorite.effectiveFavorite(): Boolean = if (polarity == ChipPolarity.Exclude) !favorite else favorite

fun SearchChip.withPolarity(polarity: ChipPolarity): SearchChip? = when (this) {
    is SearchChip.Tag -> copy(polarity = polarity)
    is SearchChip.Rating -> if (polarity == ChipPolarity.AnyOf) null else copy(polarity = polarity)
    is SearchChip.FileName -> if (polarity == ChipPolarity.AnyOf) null else copy(polarity = polarity)
    is SearchChip.Type -> if (polarity == ChipPolarity.AnyOf) null else copy(polarity = polarity)
    is SearchChip.Format -> if (polarity == ChipPolarity.AnyOf) null else copy(polarity = polarity)
    is SearchChip.Folder -> if (polarity == ChipPolarity.AnyOf) null else copy(polarity = polarity)
    is SearchChip.TagStatus -> if (polarity == ChipPolarity.AnyOf) null else copy(polarity = polarity)
    is SearchChip.Favorite -> if (polarity == ChipPolarity.AnyOf) null else copy(polarity = polarity)
    is SearchChip.Size, is SearchChip.Modified, is SearchChip.Taken, is SearchChip.TagCount -> null
    is SearchChip.Invalid -> null
}

object SearchReasons {
    const val UNKNOWN_TAG = "unknown tag"
    const val UNKNOWN_CHARACTER = "unknown character"
    const val UNKNOWN_RATING = "unknown rating"
    const val UNKNOWN_FILTER = "unknown filter"
    const val WILDCARDS = "wildcards are not supported"
    const val ANY_OF_TAGS_ONLY = "any-of applies to tags only"
    const val EXPECTED_TYPE = "expected image or video"
    const val EXPECTED_STATUS = "expected tagged or untagged"
    const val EXPECTED_FAVORITE = "expected fav"
    const val BAD_SIZE = "bad size"
    const val BAD_DATE = "bad date"
    const val BAD_TAG_COUNT = "bad tag count"
    const val BAD_FORMAT = "bad format"
    const val BAD_FILE = "bad file"
    const val USE_OPPOSITE = "use the opposite comparator"
    const val TAG_BOTH = "tag is both included and excluded"
    const val FILTER_BOTH = "filter is both included and excluded"
    const val STATUS_BOTH = "tag status contradicts itself"
    const val FAVORITE_BOTH = "favorite status contradicts itself"
    const val SIZE_OVERLAP = "size ranges do not overlap"
    const val MODIFIED_OVERLAP = "modified ranges do not overlap"
    const val TAKEN_OVERLAP = "taken ranges do not overlap"
    const val COUNT_OVERLAP = "tag count ranges do not overlap"
    const val UNTAGGED_COUNT = "untagged items have no tags"

    fun noFolder(name: String): String = "no folder named $name"
}

enum class SearchSort {
    Newest,
    Oldest,
    Name,
    NameDesc,
    Size,
    SizeAsc,
    Dimensions,
    DimensionsAsc,
    TagCount,
    TagCountAsc,
    Rating,
    RatingAsc,
    Random,
    ;

    val key: String get() = keyOf(this)

    /** Tag count and rating are not on the MediaStore album query. */
    val usesRoomIndex: Boolean
        get() = this == TagCount || this == TagCountAsc || this == Rating || this == RatingAsc

    companion object {
        fun fromKey(key: String): SearchSort =
            entries.firstOrNull { keyOf(it).equals(key, ignoreCase = true) } ?: Newest

        fun keyOf(sort: SearchSort): String = when (sort) {
            Newest -> "newest"
            Oldest -> "oldest"
            Name -> "name"
            NameDesc -> "name_desc"
            Size -> "size"
            SizeAsc -> "size_asc"
            Dimensions -> "dimensions"
            DimensionsAsc -> "dimensions_asc"
            TagCount -> "tag_count"
            TagCountAsc -> "tag_count_asc"
            Rating -> "rating"
            RatingAsc -> "rating_asc"
            Random -> "random"
        }
    }
}

/** Deterministic 64-bit mixing hash (matches Seiri Windows `splitmix64`) for stable random paging. */
fun splitMix64(x: Long): Long {
    var z = x + -7046029254386353131L // 0x9E3779B97F4A7C15
    z = (z xor (z ushr 30)) * -4658895280553007687L // 0xBF58476D1CE4E5B9
    z = (z xor (z ushr 27)) * -7723592293110705685L // 0x94D049BB133111EB
    return z xor (z ushr 31)
}

/**
 * Global search, or an album the gallery already opens.
 * Keys match [com.akoshreyu.seiri.data.AlbumSources] without depending on that module.
 * An empty chip list matches nothing in every scope. Filter chips on their own are still a query.
 */
sealed interface SearchScope {
    data object Global : SearchScope
    data object All : SearchScope
    data object Favorites : SearchScope
    data object Trash : SearchScope
    data class Folder(val path: String) : SearchScope

    companion object {
        const val GLOBAL_KEY = "global"

        fun fromKey(key: String): SearchScope = when (key) {
            GLOBAL_KEY, "" -> Global
            "all" -> All
            "favorites" -> Favorites
            "trash" -> Trash
            else -> {
                val path = key.removePrefix("folder:")
                if (key.startsWith("folder:") && path.isNotEmpty()) Folder(path) else Global
            }
        }

        fun revealKey(scope: String, query: String, sort: String): String = "search:$scope:$query:$sort"

        fun keyOf(scope: SearchScope): String = when (scope) {
            Global -> GLOBAL_KEY
            All -> "all"
            Favorites -> "favorites"
            Trash -> "trash"
            is Folder -> "folder:${scope.path}"
        }
    }
}

data class SearchState(
    val chips: List<SearchChip> = emptyList(),
    val draft: String = "",
    val selected: Int? = null,
)

/**
 * Album paging when the viewer was opened from an album grid.
 * Search always uses the query, so an empty search query does not list the album.
 * [query], [sort], and [scope] stay on the signature because the route still carries them.
 */
@Suppress("UNUSED_PARAMETER")
fun viewerListSource(fromSearch: Boolean, query: String, sort: SearchSort, scope: SearchScope): Boolean {
    return !fromSearch
}

data class DraftSuggestion(
    val polarity: ChipPolarity,
    val category: String?,
    val prefix: String,
)

private fun tighterLower(left: ValueBounds, right: ValueBounds): Pair<Long, Boolean>? {
    val a = left.lower
    val b = right.lower
    if (a == null && b == null) return null
    if (a == null) return b!! to right.lowerExclusive
    if (b == null) return a to left.lowerExclusive
    if (a > b) return a to left.lowerExclusive
    if (b > a) return b to right.lowerExclusive
    return a to (left.lowerExclusive || right.lowerExclusive)
}

private fun tighterUpper(left: ValueBounds, right: ValueBounds): Pair<Long, Boolean>? {
    val a = left.upper
    val b = right.upper
    if (a == null && b == null) return null
    if (a == null) return b!! to right.upperExclusive
    if (b == null) return a to left.upperExclusive
    if (a < b) return a to left.upperExclusive
    if (b < a) return b to right.upperExclusive
    return a to (left.upperExclusive || right.upperExclusive)
}
