/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import com.akoshreyu.seiri.tags.SidecarFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class FileSidecarStoreTest {
    @Test
    fun atomicWriteReplacesSiblingDeletesWhenEmptyAndRemovesTemp() {
        val root = Files.createTempDirectory("seiri-sidecar").toFile()
        try {
            val media = File(root, "foo.bar.jpg")
            media.writeText("jpeg")
            val sidecar = SidecarFiles.fileFor(media.path)
            assertEquals("foo.bar.seiri.json", sidecar.name)
            sidecar.writeText("old")
            val firstJson = """{"rating":{"general":0.9},"general":{"solo":0.8}}""" + "\n"
            val first = FileSidecarStore.write(media.path, firstJson)
            assertEquals(firstJson, sidecar.readText(Charsets.UTF_8))
            assertEquals(sidecar.length(), first.sizeBytes)
            assertEquals(sidecar.absolutePath, first.path)
            assertFalse(File(root, "foo.bar.seiri.json.tmp").exists())
            val secondJson = """{"rating":{"explicit":0.99}}""" + "\n"
            val second = FileSidecarStore.write(media.path, secondJson)
            assertEquals(secondJson, sidecar.readText(Charsets.UTF_8))
            assertTrue(second.mtimeMillis >= first.mtimeMillis)
            assertFalse(File(root, "foo.bar.seiri.json.tmp").exists())
            val deleted = FileSidecarStore.delete(media.path)
            assertNull(deleted.path)
            assertFalse(deleted.exists)
            assertFalse(sidecar.exists())
            assertEquals("jpeg", media.readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun failedWriteDoesNotCreateASidecar() {
        val root = Files.createTempDirectory("seiri-sidecar-fail").toFile()
        try {
            val blocker = File(root, "not-a-directory")
            blocker.writeText("x")
            var threw = false
            try {
                FileSidecarStore.write(File(blocker, "a.jpg").path, """{"rating":{"general":1.0}}""" + "\n")
            } catch (_: IOException) {
                threw = true
            }
            assertTrue(threw)
            assertEquals("x", blocker.readText())
            assertFalse(File(blocker, "a.seiri.json").exists())
            assertFalse(File(blocker, "a.seiri.json.tmp").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun stampMatchUsesMtimeAndSize() {
        assertTrue(sidecarMatchesIndex(null, 0, 0, SidecarStat(null, 0, 0)))
        assertFalse(sidecarMatchesIndex(null, 0, 0, SidecarStat("/a.seiri.json", 1, 1)))
        assertTrue(sidecarMatchesIndex("/a.seiri.json", 5, 10, SidecarStat("/a.seiri.json", 5, 10)))
        assertFalse(sidecarMatchesIndex("/a.seiri.json", 5, 10, SidecarStat("/a.seiri.json", 6, 10)))
        assertFalse(sidecarMatchesIndex("/a.seiri.json", 5, 10, SidecarStat("/a.seiri.json", 5, 11)))
        assertFalse(sidecarMatchesIndex("/a.seiri.json", 5, 10, SidecarStat(null, 0, 0)))
        assertEquals("100\\%%", tagLikePrefix("100%"))
        assertEquals("a\\_b%", tagLikePrefix("a_b"))
    }
}
