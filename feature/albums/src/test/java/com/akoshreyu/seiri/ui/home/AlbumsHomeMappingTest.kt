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
import com.akoshreyu.seiri.data.HomePin
import com.akoshreyu.seiri.data.HomePins
import com.akoshreyu.seiri.data.IndexStatus
import com.akoshreyu.seiri.data.LibraryBrowse
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.ui.SeiriShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumsHomeMappingTest {
    @Test
    fun statusLineStaysUpWhileAlbumsAlreadyHaveCovers() {
        val cover = item(id = 7, path = "/storage/emulated/0/Twitter/new.jpg")
        val album = Album(
            path = "/storage/emulated/0/Twitter",
            name = "Twitter",
            count = 500,
            cover = cover,
            untaggedCount = -1,
        )
        val state = mapLibrary(
            LibraryBrowse(
                loading = false,
                allCount = 500,
                allCover = cover,
                albums = listOf(album),
            ),
            indexStatus = IndexStatus(indexed = 500, total = 9372, running = true, firstScan = true),
            untagged = mapOf(album.path to 4),
        )
        assertTrue(state.indexStatus.showLine)
        assertEquals(500, state.indexStatus.indexed)
        assertEquals(9372, state.indexStatus.total)
        assertNotNull(state.shortcuts.first { it.key == AlbumSources.ALL }.cover)
        assertEquals(500, state.shortcuts.first { it.key == AlbumSources.ALL }.count)
        assertEquals(cover.id, state.albums.single().cover.id)
        assertEquals(4, state.albums.single().untaggedCount)
    }

    @Test
    fun defaultShortcutsStayAndHidingFavoritesKeepsThePinnedFolder() {
        val cover = item(id = 3, path = "/storage/emulated/0/Pictures/Pinned/a.jpg")
        val pinned = Album(path = "/storage/emulated/0/Pictures/Pinned", name = "Pinned", count = 2, cover = cover)
        val other = Album(
            path = "/storage/emulated/0/Pictures/Other",
            name = "Other",
            count = 1,
            cover = item(id = 4, path = "/storage/emulated/0/Pictures/Other/b.jpg"),
        )
        val browse = LibraryBrowse(
            loading = false,
            allCount = 3,
            favoritesCount = 1,
            trashCount = 0,
            albums = listOf(pinned, other),
            pinnedPaths = listOf(pinned.path),
        )
        val shown = mapLibrary(browse)
        assertEquals(
            listOf(AlbumSources.ALL, AlbumSources.FAVORITES, AlbumSources.TRASH, AlbumSources.folder(pinned.path)),
            shown.shortcuts.map { it.key },
        )
        assertEquals(listOf(pinned.path, other.path), shown.albums.map { it.path })
        val shortcutKeys = shown.shortcuts.map { it.key }.toSet()
        assertNull(folderCardShareKey(pinned.path, shortcutKeys))
        assertEquals(SeiriShare.album(AlbumSources.folder(other.path)), folderCardShareKey(other.path, shortcutKeys))
    }

    @Test
    fun collectionsLayoutPinsFavouritesScreenshotsAndTrashThenUserPins() {
        val shots = Album(
            path = "/storage/emulated/0/Pictures/Screenshots",
            name = "Screenshots",
            count = 4,
            cover = item(2, "/storage/emulated/0/Pictures/Screenshots/a.jpg"),
        )
        val vacation = Album(
            path = "/storage/emulated/0/Pictures/Vacation",
            name = "Vacation",
            count = 3,
            cover = item(3, "/storage/emulated/0/Pictures/Vacation/a.jpg"),
        )
        val camera = Album(
            path = "/storage/emulated/0/DCIM/Camera",
            name = "Camera",
            count = 8,
            cover = item(4, "/storage/emulated/0/DCIM/Camera/a.jpg"),
        )
        val browse = LibraryBrowse(
            loading = false,
            allCount = 15,
            favoritesCount = 2,
            trashCount = 1,
            albums = listOf(vacation, shots, camera),
            pinnedPaths = listOf(vacation.path),
        )
        val layout = collectionsLayout(mapLibrary(browse))
        assertEquals(
            listOf(
                HomePins.encode(HomePin.Favorites),
                HomePins.encode(HomePin.Screenshots),
                HomePins.encode(HomePin.Trash),
                HomePins.encode(HomePin.Folder(vacation.path)),
            ),
            layout.pinned.map { it.id },
        )
        assertEquals(listOf(camera.path, vacation.path), layout.deviceAlbums.map { it.path })
        assertEquals(
            listOf(
                OtherKind.All,
                OtherKind.Favorites,
                OtherKind.Trash,
                OtherKind.Videos,
                OtherKind.Untagged,
                OtherKind.HiddenFolders,
            ),
            layout.others.map { it.kind },
        )
        assertEquals(VIDEOS_QUERY, layout.others.first { it.kind == OtherKind.Videos }.key)
        assertEquals(UNTAGGED_QUERY, layout.others.first { it.kind == OtherKind.Untagged }.key)
        assertEquals(HomePin.Screenshots, PinnedEntry.ScreenshotsAlbum(shots).toHomePin())
        assertEquals(HomePin.Folder(vacation.path), PinnedEntry.Folder(vacation.path, vacation.name, vacation).toHomePin())
    }

    @Test
    fun hiddenFolderRemainsPinnedAndAppearsInEditor() {
        val secret = "/storage/emulated/0/Pictures/Secret"
        val pins = listOf(HomePin.Favorites, HomePin.Folder(secret))
        val row = pinnedRow(pins, albums = emptyList(), shortcuts = emptyList(), hiddenFolders = setOf(secret))
        assertEquals(listOf(PinnedEntry.Folder(secret, "Secret", null)), row)
        val editor = pinEditorRows(pins = emptyList(), albums = emptyList(), tagCandidates = emptyList(), hiddenFolders = setOf(secret))
        assertTrue(HomePin.Folder(secret) in editor.albums)
    }

    @Test
    fun pinEditorListsPinsThenShortcutsAndAlbumsAndCapsTags() {
        val vacation = Album(
            path = "/storage/emulated/0/Vacation",
            name = "Vacation",
            count = 3,
            cover = item(1, "/storage/emulated/0/Vacation/a.jpg"),
        )
        val kept = HomePin.Tag("general", "kept")
        val pins = listOf(HomePin.Favorites, kept, HomePin.Folder(vacation.path))
        val tags = List(PinTagCandidateLimit + 15) { index ->
            HomePin.Tag("general", "tag-$index")
        } + kept
        val rows = pinEditorRows(pins, listOf(vacation), tags)
        assertEquals(pins, rows.pinned)
        assertEquals(
            listOf(
                HomePin.Screenshots,
                HomePin.Trash,
                HomePin.All,
                HomePin.Videos,
                HomePin.Untagged,
                HomePin.HiddenFolders,
            ),
            rows.shortcuts,
        )
        assertTrue(rows.albums.isEmpty())
        assertEquals(PinTagCandidateLimit, rows.tags.size)
        assertEquals(HomePin.Tag("general", "tag-0"), rows.tags.first())
        assertTrue(kept !in rows.tags)
        assertTrue(rows.tags.none { (it as HomePin.Tag).name == "tag-${PinTagCandidateLimit}" })
    }

    @Test
    fun screenshotsNameMatchesTheFolderIgnoringCase() {
        assertTrue(isScreenshotsFolder("screenshots"))
        assertTrue(isScreenshotsFolder("SCREENSHOTS"))
        assertTrue(!isScreenshotsFolder("Screenshot"))
    }

    private fun item(id: Long, path: String) = MediaItem(
        id = id,
        path = path,
        displayName = path.substringAfterLast('/'),
        mimeType = "image/jpeg",
        dateTakenMillis = 20,
        dateModifiedMillis = 20,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/$id",
    )
}
