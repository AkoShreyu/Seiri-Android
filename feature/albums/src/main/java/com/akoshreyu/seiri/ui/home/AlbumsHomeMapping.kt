/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.home

import com.akoshreyu.seiri.data.Album
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.IndexStatus
import com.akoshreyu.seiri.data.LibraryBrowse
import com.akoshreyu.seiri.ui.SeiriShare

internal fun mapLibrary(
    browse: LibraryBrowse,
    indexStatus: IndexStatus = IndexStatus.Idle,
    untagged: Map<String, Int> = emptyMap(),
    hiddenShortcuts: Set<String> = emptySet(),
): AlbumsHomeUiState {
    val albums = applyUntagged(browse.albums, untagged)
    val shortcuts = buildList {
        if (AlbumSources.ALL !in hiddenShortcuts) {
            add(ShortcutUi(AlbumSources.ALL, AlbumTitle.All, browse.allCount, browse.allCover))
        }
        if (AlbumSources.FAVORITES !in hiddenShortcuts) {
            add(ShortcutUi(AlbumSources.FAVORITES, AlbumTitle.Favorites, browse.favoritesCount, browse.favoritesCover))
        }
        if (AlbumSources.TRASH !in hiddenShortcuts) {
            add(ShortcutUi(AlbumSources.TRASH, AlbumTitle.Trash, browse.trashCount, browse.trashCover))
        }
        for (path in browse.pinnedPaths) {
            val album = albums.find { it.path == path } ?: continue
            add(ShortcutUi(AlbumSources.folder(album.path), AlbumTitle.Folder(album.name), album.count, album.backdrop ?: album.cover))
        }
    }
    return AlbumsHomeUiState(
        loading = browse.loading,
        shortcuts = shortcuts,
        albums = albums,
        pinnedPaths = browse.pinnedPaths.toSet(),
        indexStatus = indexStatus,
    )
}

/** Folder cards that are also pinned shortcuts must not register a second shared element. */
internal fun folderCardShareKey(path: String, shortcutKeys: Set<String>): String? {
    val key = AlbumSources.folder(path)
    return if (key in shortcutKeys) null else SeiriShare.album(key)
}

internal fun applyUntagged(albums: List<Album>, untagged: Map<String, Int>): List<Album> {
    if (untagged.isEmpty()) return albums
    var changed = false
    val mapped = albums.map { album ->
        val count = untagged[album.path]
        if (count == null || count == album.untaggedCount) {
            album
        } else {
            changed = true
            album.copy(untaggedCount = count)
        }
    }
    return if (changed) mapped else albums
}
