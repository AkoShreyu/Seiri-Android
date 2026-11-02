package com.akoshreyu.seiri.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumGroupingTest {
    @Test
    fun groupsByParentFolderAndUsesNewestCover() {
        val olderTaken = item(
            id = 1,
            path = "/storage/emulated/0/DCIM/Camera/old.jpg",
            taken = 10,
            modified = 900,
        )
        val fallbackModified = item(
            id = 2,
            path = "/storage/emulated/0/DCIM/Camera/new.jpg",
            taken = 0,
            modified = 50,
        )
        val screenshots = item(
            id = 3,
            path = "/storage/emulated/0/DCIM/Screenshots/s.jpg",
            taken = 40,
            modified = 1,
        )
        val albums = AlbumGrouping.group(listOf(olderTaken, screenshots, fallbackModified))
        assertEquals(listOf("Camera", "Screenshots"), albums.map { it.name })
        assertEquals("/storage/emulated/0/DCIM/Camera", albums[0].path)
        assertEquals(2, albums[0].count)
        assertEquals(2L, albums[0].cover.id)
        assertEquals(1, albums[1].count)
        assertEquals(3L, albums[1].cover.id)
    }

    @Test
    fun positiveDateTakenBeatsALaterDateModified() {
        val takenLater = item(id = 2, path = "/storage/emulated/0/A/b.jpg", taken = 30, modified = 1)
        val modifiedLater = item(id = 1, path = "/storage/emulated/0/A/a.jpg", taken = 10, modified = 500)
        val album = AlbumGrouping.group(listOf(modifiedLater, takenLater)).single()
        assertEquals(2L, album.cover.id)
        assertEquals(2, album.count)
    }

    @Test
    fun equalTimestampsPreferTheHigherIdAndAlbumsBreakTiesByPath() {
        val lowId = item(id = 1, path = "/storage/emulated/0/B/b.jpg", taken = 10, modified = 0)
        val highId = item(id = 5, path = "/storage/emulated/0/B/a.jpg", taken = 10, modified = 0)
        val other = item(id = 2, path = "/storage/emulated/0/A/a.jpg", taken = 10, modified = 0)
        val folder = AlbumGrouping.group(listOf(lowId, highId)).single()
        assertEquals(5L, folder.cover.id)
        val albums = AlbumGrouping.group(listOf(lowId, other))
        assertEquals(listOf("/storage/emulated/0/A", "/storage/emulated/0/B"), albums.map { it.path })
    }

    @Test
    fun nestedFolderIsItsOwnAlbumAndOrphansAreDropped() {
        val parent = item(id = 1, path = "/storage/emulated/0/DCIM/Camera/b.jpg", taken = 2, modified = 0)
        val nested = item(id = 2, path = "/storage/emulated/0/DCIM/Camera/sub/a.jpg", taken = 3, modified = 0)
        val orphan = item(id = 3, path = "orphan.jpg", taken = 9, modified = 0)
        val albums = AlbumGrouping.group(listOf(parent, nested, orphan))
        assertEquals(2, albums.size)
        assertTrue(albums.any { it.path == "/storage/emulated/0/DCIM/Camera" && it.count == 1 })
        assertTrue(albums.any { it.path == "/storage/emulated/0/DCIM/Camera/sub" && it.count == 1 })
    }

    private fun item(id: Long, path: String, taken: Long, modified: Long) = MediaItem(
        id = id,
        path = path,
        relativePath = "",
        bucketName = "",
        displayName = path.substringAfterLast('/'),
        mimeType = "image/jpeg",
        dateTakenMillis = taken,
        dateModifiedMillis = modified,
        sizeBytes = 1,
        width = 10,
        height = 10,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/$id",
    )
}
