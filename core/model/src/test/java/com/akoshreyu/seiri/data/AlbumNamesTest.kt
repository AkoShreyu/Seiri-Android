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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumNamesTest {
    private val internal = "Internal storage"

    @Test
    fun recognizesEmulatedAndUuidVolumeRootsOnly() {
        assertTrue(AlbumNames.isStorageVolumeRoot("/storage/emulated/0"))
        assertTrue(AlbumNames.isStorageVolumeRoot("/storage/emulated/10/"))
        assertTrue(AlbumNames.isStorageVolumeRoot("/storage/ABCD-1234"))
        assertFalse(AlbumNames.isStorageVolumeRoot("/storage/emulated/0/DCIM"))
        assertFalse(AlbumNames.isStorageVolumeRoot("/storage/emulated/0/DCIM/Camera"))
        assertFalse(AlbumNames.isStorageVolumeRoot("/storage/ABCD-1234/Photos"))
        assertFalse(AlbumNames.isStorageVolumeRoot("/storage/emulated"))
        assertFalse(AlbumNames.isStorageVolumeRoot("/storage/self"))
        assertFalse(AlbumNames.isStorageVolumeRoot("/storage/emulated/0extra"))
        assertFalse(AlbumNames.isStorageVolumeRoot("/Pictures/0"))
    }

    @Test
    fun primaryVolumeRootUsesInternalStorageLabel() {
        val volumes = listOf(
            VolumeRoot("/storage/emulated/0", isPrimary = true, description = "Internal shared storage"),
        )
        assertEquals(internal, AlbumNames.displayName("/storage/emulated/0", volumes, internal))
        assertEquals("DCIM", AlbumNames.displayName("/storage/emulated/0/DCIM", volumes, internal))
        assertEquals("0", AlbumNames.displayName("/Pictures/0", volumes, internal))
    }

    @Test
    fun otherVolumeRootsUseTheirDescription() {
        val volumes = listOf(
            VolumeRoot("/storage/emulated/0/", isPrimary = true, description = "Internal shared storage"),
            VolumeRoot("/storage/emulated/10", isPrimary = false, description = "Work"),
            VolumeRoot("/storage/ABCD-1234", isPrimary = false, description = "SD card"),
        )
        assertEquals(internal, AlbumNames.displayName("/storage/emulated/0", volumes, internal))
        assertEquals("Work", AlbumNames.displayName("/storage/emulated/10", volumes, internal))
        assertEquals("SD card", AlbumNames.displayName("/storage/ABCD-1234", volumes, internal))
        assertEquals("Photos", AlbumNames.displayName("/storage/ABCD-1234/Photos", volumes, internal))
    }

    @Test
    fun volumeRootDoesNotMatchASiblingWithTheSamePrefix() {
        val volumes = listOf(
            VolumeRoot("/storage/emulated/0", isPrimary = true, description = "Internal"),
        )
        assertEquals("00", AlbumNames.displayName("/storage/emulated/00", volumes, internal))
        assertEquals("0extra", AlbumNames.displayName("/storage/emulated/0extra", volumes, internal))
        assertEquals("Twitter", AlbumNames.displayName("/storage/emulated/0/Twitter", volumes, internal))
    }

    @Test
    fun blankDescriptionFallsBackToTheFolderName() {
        val volumes = listOf(
            VolumeRoot("/storage/ABCD-1234", isPrimary = false, description = "  "),
        )
        assertEquals("ABCD-1234", AlbumNames.displayName("/storage/ABCD-1234", volumes, internal))
    }

    @Test
    fun sharedChipLabelUsesInternalStorageOnlyWhenEveryPathAgrees() {
        val volumes = listOf(
            VolumeRoot("/storage/emulated/0", isPrimary = true, description = "Internal shared storage"),
        )
        assertEquals(
            internal,
            AlbumNames.sharedDisplayName("0", listOf("/storage/emulated/0"), volumes, internal),
        )
        assertEquals(
            "0",
            AlbumNames.sharedDisplayName("0", listOf("/Pictures/0"), volumes, internal),
        )
        assertEquals(
            "0",
            AlbumNames.sharedDisplayName(
                "0",
                listOf("/storage/emulated/0", "/Pictures/0"),
                volumes,
                internal,
            ),
        )
    }

    @Test
    fun groupingNamesAFileInThePrimaryVolumeRoot() {
        val item = MediaItem(
            id = 1,
            path = "/storage/emulated/0/x.jpg",
            displayName = "x.jpg",
            mimeType = "image/jpeg",
            dateTakenMillis = 5,
            dateModifiedMillis = 5,
            durationMillis = 0,
            isFavorite = false,
            isTrashed = false,
            contentUri = "content://media/external/file/1",
        )
        val volumes = listOf(VolumeRoot("/storage/emulated/0", isPrimary = true, description = "Internal shared storage"))
        val album = AlbumGrouping.group(listOf(item), volumes, internal).single()
        assertEquals("/storage/emulated/0", album.path)
        assertEquals(internal, album.name)
        assertEquals(1, album.count)
    }
}
