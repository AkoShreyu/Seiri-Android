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

/** Device folder whose display name is the Photos Screenshots collection. */
internal const val SCREENSHOTS_FOLDER_NAME = "Screenshots"

internal const val VIDEOS_QUERY = "type:video"
internal const val UNTAGGED_QUERY = "tag_status:untagged"

internal fun isScreenshotsFolder(name: String): Boolean =
    name.equals(SCREENSHOTS_FOLDER_NAME, ignoreCase = true)

internal sealed interface PinnedEntry {
    val id: String

    data class Library(val shortcut: ShortcutUi) : PinnedEntry {
        override val id: String get() = shortcut.key
    }

    data class Folder(val album: Album) : PinnedEntry {
        override val id: String get() = AlbumSources.folder(album.path)
    }
}

internal enum class OtherKind { All, Favorites, Trash, Videos, Untagged, HiddenFolders }

internal data class OtherCollection(val kind: OtherKind, val key: String)

internal data class CollectionsLayout(
    val pinned: List<PinnedEntry>,
    val deviceAlbums: List<Album>,
    val others: List<OtherCollection>,
)

/**
 * Pinned row matches the Photos home: Favourites, the Screenshots folder when one exists,
 * Bin (trash), then folders the user pinned. The Screenshots folder is omitted from the
 * device carousel so its name is not shown twice; View all still lists every folder.
 * Other collections keep All, Favourites, and Trash when those shortcuts are not hidden,
 * plus videos, untagged, and hidden folders.
 */
internal fun collectionsLayout(state: AlbumsHomeUiState): CollectionsLayout {
    val screenshots = state.albums.firstOrNull { isScreenshotsFolder(it.name) }
    val favorites = state.shortcuts.find { it.key == AlbumSources.FAVORITES }
    val trash = state.shortcuts.find { it.key == AlbumSources.TRASH }
    val pinned = buildList {
        if (favorites != null) add(PinnedEntry.Library(favorites))
        if (screenshots != null) add(PinnedEntry.Folder(screenshots))
        if (trash != null) add(PinnedEntry.Library(trash))
        for (path in state.pinnedPaths) {
            if (screenshots != null && path == screenshots.path) continue
            val album = state.albums.find { it.path == path } ?: continue
            add(PinnedEntry.Folder(album))
        }
    }
    val device = if (screenshots == null) {
        state.albums
    } else {
        state.albums.filter { it.path != screenshots.path }
    }
    return CollectionsLayout(
        pinned = pinned,
        deviceAlbums = device,
        others = otherCollections(state.shortcuts),
    )
}

internal fun otherCollections(shortcuts: List<ShortcutUi>): List<OtherCollection> = buildList {
    fun has(key: String) = shortcuts.any { it.key == key }
    if (has(AlbumSources.ALL)) add(OtherCollection(OtherKind.All, AlbumSources.ALL))
    if (has(AlbumSources.FAVORITES)) add(OtherCollection(OtherKind.Favorites, AlbumSources.FAVORITES))
    if (has(AlbumSources.TRASH)) add(OtherCollection(OtherKind.Trash, AlbumSources.TRASH))
    add(OtherCollection(OtherKind.Videos, VIDEOS_QUERY))
    add(OtherCollection(OtherKind.Untagged, UNTAGGED_QUERY))
    add(OtherCollection(OtherKind.HiddenFolders, "hidden"))
}

internal fun PinnedEntry.removablePin(pinnedPaths: Set<String>): Boolean = when (this) {
    is PinnedEntry.Library -> true
    is PinnedEntry.Folder -> album.path in pinnedPaths && !isScreenshotsFolder(album.name)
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
