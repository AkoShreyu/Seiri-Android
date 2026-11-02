/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.home

import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.MediaLibrary
import com.akoshreyu.seiri.data.newestOrNull

internal fun mapLibrary(library: MediaLibrary, menuPath: String?): AlbumsHomeUiState {
    val nonTrashed = library.items.filter { !it.isTrashed }
    val favorites = nonTrashed.filter { it.isFavorite }
    val trashed = library.items.filter { it.isTrashed }
    val shortcuts = buildList {
        add(ShortcutUi(AlbumSources.ALL, AlbumTitle.All, nonTrashed.size, nonTrashed.newestOrNull()))
        add(ShortcutUi(AlbumSources.FAVORITES, AlbumTitle.Favorites, favorites.size, favorites.newestOrNull()))
        add(ShortcutUi(AlbumSources.TRASH, AlbumTitle.Trash, trashed.size, trashed.newestOrNull()))
        for (path in library.pinnedPaths) {
            val album = library.albums.find { it.path == path } ?: continue
            add(ShortcutUi(AlbumSources.folder(album.path), AlbumTitle.Folder(album.name), album.count, album.cover))
        }
    }
    val openMenu = menuPath?.takeIf { path -> library.albums.any { it.path == path } }
    return AlbumsHomeUiState(
        loading = library.loading,
        shortcuts = shortcuts,
        albums = library.albums,
        pinnedPaths = library.pinnedPaths.toSet(),
        menuAlbumPath = openMenu,
        indexStatus = library.indexStatus,
    )
}
