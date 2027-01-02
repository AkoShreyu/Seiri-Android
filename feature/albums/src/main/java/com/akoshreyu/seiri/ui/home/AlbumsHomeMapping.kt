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
import com.akoshreyu.seiri.data.AlbumSort
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.HomePin
import com.akoshreyu.seiri.data.HomePins
import com.akoshreyu.seiri.data.IndexStatus
import com.akoshreyu.seiri.data.LibraryBrowse
import com.akoshreyu.seiri.data.orderedBy
import com.akoshreyu.seiri.ui.SeiriShare

internal fun mapLibrary(
    browse: LibraryBrowse,
    indexStatus: IndexStatus = IndexStatus.Idle,
    untagged: Map<String, Int> = emptyMap(),
): AlbumsHomeUiState {
    val albums = applyUntagged(browse.albums, untagged)
    val shortcuts = buildList {
        add(ShortcutUi(AlbumSources.ALL, AlbumTitle.All, browse.allCount, browse.allCover))
        add(ShortcutUi(AlbumSources.FAVORITES, AlbumTitle.Favorites, browse.favoritesCount, browse.favoritesCover))
        add(ShortcutUi(AlbumSources.TRASH, AlbumTitle.Trash, browse.trashCount, browse.trashCover))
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

    data class ScreenshotsAlbum(val album: Album) : PinnedEntry {
        override val id: String get() = HomePins.SCREENSHOTS
    }

    data class Folder(
        val path: String,
        val name: String,
        val album: Album? = null,
    ) : PinnedEntry {
        override val id: String get() = HomePins.encode(HomePin.Folder(path))
    }

    data class TagPin(val category: String, val name: String) : PinnedEntry {
        override val id: String get() = HomePins.encode(HomePin.Tag(category, name))
    }

    data object All : PinnedEntry {
        override val id: String get() = HomePins.ALL
    }

    data object Videos : PinnedEntry {
        override val id: String get() = HomePins.VIDEOS
    }

    data object Untagged : PinnedEntry {
        override val id: String get() = HomePins.UNTAGGED
    }

    data object HiddenFolders : PinnedEntry {
        override val id: String get() = HomePins.HIDDEN_FOLDERS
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
 * Pinned row follows [AlbumsHomeUiState.homePins] when set, otherwise Favourites, Screenshots,
 * Bin, then legacy folder pins. A pinned Screenshots folder is left out of the carousel so its
 * name is not shown twice. View all still lists every folder.
 */
internal fun collectionsLayout(state: AlbumsHomeUiState): CollectionsLayout {
    val pins = state.homePins ?: HomePins.resolve(null, state.pinnedPaths.toList())
    val pinned = pinnedRow(pins, state.albums, state.shortcuts, state.hiddenFolders)
    val screenshotsPath = pinned.filterIsInstance<PinnedEntry.ScreenshotsAlbum>().firstOrNull()?.album?.path
    val unordered = if (screenshotsPath == null) state.albums else state.albums.filter { it.path != screenshotsPath }
    val device = unordered.orderedBy(state.albumSort, state.albumManualOrder)
    return CollectionsLayout(
        pinned = pinned,
        deviceAlbums = device,
        others = otherCollections(state.shortcuts),
    )
}

/** Tag rows offered in the pin editor. The query itself is a limited count-ordered lookup. */
internal const val PinTagCandidateLimit = 40

internal data class PinEditorRows(
    val pinned: List<HomePin>,
    val shortcuts: List<HomePin>,
    val albums: List<HomePin>,
    val tags: List<HomePin>,
)

/**
 * Pinned order is the user's order. Shortcuts and albums are the ones not already pinned.
 * [tagCandidates] is already matched and ordered by count; this only drops pins and caps the list.
 */
internal fun pinEditorRows(
    pins: List<HomePin>,
    albums: List<Album>,
    tagCandidates: List<HomePin.Tag>,
    hiddenFolders: Set<String> = emptySet(),
): PinEditorRows {
    val pinnedSet = pins.toSet()
    val shortcuts = listOf(
        HomePin.Favorites,
        HomePin.Screenshots,
        HomePin.Trash,
        HomePin.All,
        HomePin.Videos,
        HomePin.Untagged,
        HomePin.HiddenFolders,
    ).filter { it !in pinnedSet }
    val allFolderPaths = (albums.map { it.path } + hiddenFolders).distinct()
    val nameByPath = albums.associate { it.path to it.name }
    val albumPins = allFolderPaths
        .sortedBy { (nameByPath[it] ?: it.substringAfterLast('/')).lowercase() }
        .map { HomePin.Folder(it) }
        .filter { it !in pinnedSet }
    val tags = tagCandidates.filter { it !in pinnedSet }.distinct().take(PinTagCandidateLimit)
    return PinEditorRows(pins, shortcuts, albumPins, tags)
}

internal fun pinnedRow(
    pins: List<HomePin>,
    albums: List<Album>,
    shortcuts: List<ShortcutUi>,
    hiddenFolders: Set<String> = emptySet(),
): List<PinnedEntry> = pins.mapNotNull { pin ->
    when (pin) {
        HomePin.Favorites -> shortcuts.find { it.key == AlbumSources.FAVORITES }?.let { PinnedEntry.Library(it) }
        HomePin.Trash -> shortcuts.find { it.key == AlbumSources.TRASH }?.let { PinnedEntry.Library(it) }
        HomePin.Screenshots -> albums.firstOrNull { isScreenshotsFolder(it.name) }?.let { PinnedEntry.ScreenshotsAlbum(it) }
        HomePin.All -> PinnedEntry.All
        HomePin.Videos -> PinnedEntry.Videos
        HomePin.Untagged -> PinnedEntry.Untagged
        HomePin.HiddenFolders -> PinnedEntry.HiddenFolders
        is HomePin.Folder -> {
            val found = albums.find { it.path == pin.path }
            when {
                found != null -> PinnedEntry.Folder(found.path, found.name, found)
                pin.path in hiddenFolders -> PinnedEntry.Folder(
                    path = pin.path,
                    name = pin.path.substringAfterLast('/').ifEmpty { pin.path },
                    album = null,
                )
                else -> null
            }
        }
        is HomePin.Tag -> PinnedEntry.TagPin(pin.category, pin.name)
    }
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

internal fun PinnedEntry.toHomePin(): HomePin? = when (this) {
    is PinnedEntry.Library -> when (shortcut.key) {
        AlbumSources.FAVORITES -> HomePin.Favorites
        AlbumSources.TRASH -> HomePin.Trash
        else -> null
    }
    is PinnedEntry.ScreenshotsAlbum -> HomePin.Screenshots
    is PinnedEntry.Folder -> HomePin.Folder(path)
    is PinnedEntry.TagPin -> HomePin.Tag(category, name)
    PinnedEntry.All -> HomePin.All
    PinnedEntry.Videos -> HomePin.Videos
    PinnedEntry.Untagged -> HomePin.Untagged
    PinnedEntry.HiddenFolders -> HomePin.HiddenFolders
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
