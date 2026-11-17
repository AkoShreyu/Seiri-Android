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
import org.junit.Test

class FoldersExceptCurrentTest {
    private val pictures = LibraryFolder("Pictures", "/storage/emulated/0/Pictures")
    private val camera = LibraryFolder("Camera", "/storage/emulated/0/DCIM/Camera")
    private val root = LibraryFolder("Internal storage", "/storage/emulated/0")

    @Test
    fun oneFolderDropsTheAlbumTheItemsAlreadyLiveIn() {
        val left = foldersExceptCurrent(listOf(pictures, camera, root), listOf("/storage/emulated/0/Pictures/"))
        assertEquals(listOf(camera, root), left)
    }

    @Test
    fun aMixedSelectionKeepsEveryFolder() {
        val paths = listOf("/storage/emulated/0/Pictures", "/storage/emulated/0/DCIM/Camera")
        assertEquals(listOf(pictures, camera, root), foldersExceptCurrent(listOf(pictures, camera, root), paths))
    }
}
