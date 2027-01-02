/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

enum class AlbumSort(val key: String) {
    LastEdited("last_edited"),
    Oldest("oldest"),
    NameAsc("name_asc"),
    NameDesc("name_desc"),
    SizeDesc("size_desc"),
    SizeAsc("size_asc"),
    CountDesc("count_desc"),
    CountAsc("count_asc"),
    Manual("manual"),
    ;

    companion object {
        fun fromKey(key: String?): AlbumSort =
            entries.firstOrNull { it.key == key } ?: LastEdited
    }
}

fun List<Album>.orderedBy(sort: AlbumSort, manualOrder: List<String> = emptyList()): List<Album> = when (sort) {
    AlbumSort.LastEdited -> sortedWith(compareByDescending<Album> { it.cover.sortTimeMillis() }.thenBy { it.path })
    AlbumSort.Oldest -> sortedWith(compareBy<Album> { it.cover.sortTimeMillis() }.thenBy { it.path })
    AlbumSort.NameAsc -> sortedWith(compareBy<Album, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.path })
    AlbumSort.NameDesc -> sortedWith(compareByDescending<Album, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.path })
    AlbumSort.SizeDesc -> sortedWith(compareByDescending<Album> { it.totalSizeBytes }.thenBy { it.path })
    AlbumSort.SizeAsc -> sortedWith(compareBy<Album> { it.totalSizeBytes }.thenBy { it.path })
    AlbumSort.CountDesc -> sortedWith(compareByDescending<Album> { it.count }.thenBy { it.path })
    AlbumSort.CountAsc -> sortedWith(compareBy<Album> { it.count }.thenBy { it.path })
    AlbumSort.Manual -> {
        val rank = manualOrder.withIndex().associate { it.value to it.index }
        sortedWith(
            compareBy<Album> { rank[it.path] ?: Int.MAX_VALUE }
                .thenByDescending { it.cover.sortTimeMillis() }
                .thenBy { it.path },
        )
    }
}
