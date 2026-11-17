/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomePinsTest {
    @Test
    fun missingStoreUsesDefaultThenLegacyFolders() {
        assertEquals(
            listOf(HomePin.Favorites, HomePin.Screenshots, HomePin.Trash),
            HomePins.resolve(null),
        )
        val vacation = "/storage/emulated/0/Pictures/Vacation"
        assertEquals(
            HomePins.Default + HomePin.Folder(vacation),
            HomePins.resolve(null, listOf("$vacation/")),
        )
    }

    @Test
    fun explicitListRoundTripsIncludingAnEmptyOne() {
        val pins = listOf(
            HomePin.Trash,
            HomePin.Folder("/storage/emulated/0/DCIM/Camera"),
            HomePin.Tag("character", "hatsune miku"),
            HomePin.Favorites,
        )
        assertEquals(pins, HomePins.decodeAll(HomePins.encodeAll(pins)))
        assertEquals(emptyList<HomePin>(), HomePins.resolve(emptyList(), listOf("/storage/emulated/0/Pictures/Vacation")))
    }

    @Test
    fun toggleAppendsAndRemovesWithoutReorderingTheRest() {
        val start = listOf(HomePin.Favorites, HomePin.Trash)
        val added = HomePins.toggle(start, HomePin.Screenshots)
        assertEquals(listOf(HomePin.Favorites, HomePin.Trash, HomePin.Screenshots), added)
        assertEquals(listOf(HomePin.Trash, HomePin.Screenshots), HomePins.toggle(added, HomePin.Favorites))
    }

    @Test
    fun moveReordersAndIgnoresABadIndex() {
        val pins = listOf(HomePin.Favorites, HomePin.Screenshots, HomePin.Trash)
        assertEquals(
            listOf(HomePin.Screenshots, HomePin.Trash, HomePin.Favorites),
            HomePins.move(pins, from = 0, to = 2),
        )
        assertEquals(pins, HomePins.move(pins, from = -1, to = 1))
        assertEquals(pins, HomePins.move(pins, from = 1, to = 1))
    }

    @Test
    fun rewriteAndRemoveFollowTheFolderPath() {
        val kept = "/storage/emulated/0/Pictures/Twit/kept"
        val pins = listOf(HomePin.Favorites, HomePin.Folder(kept), HomePin.Tag("general", "solo"))
        val renamed = HomePins.rewriteFolder(pins, "/storage/emulated/0/Pictures/Twit", "/storage/emulated/0/Pictures/Renamed")
        assertEquals(
            listOf(HomePin.Favorites, HomePin.Folder("/storage/emulated/0/Pictures/Renamed/kept"), HomePin.Tag("general", "solo")),
            renamed,
        )
        assertEquals(
            listOf(HomePin.Favorites, HomePin.Tag("general", "solo")),
            HomePins.withoutFolder(renamed, "/storage/emulated/0/Pictures/Renamed/kept"),
        )
    }

    @Test
    fun unknownTokensAreDropped() {
        assertNull(HomePins.decode("nope"))
        assertNull(HomePins.decode("tag:"))
        assertEquals(listOf(HomePin.Favorites), HomePins.decodeAll(listOf("nope", "favorites", "favorites")))
    }
}
