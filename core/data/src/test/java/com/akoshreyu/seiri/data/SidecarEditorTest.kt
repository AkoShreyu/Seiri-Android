/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.app.Application
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.tags.SeiriCaptionEntry
import com.akoshreyu.seiri.tags.SeiriManualTags
import com.akoshreyu.seiri.tags.SidecarDocument
import com.akoshreyu.seiri.tags.SidecarFiles
import com.akoshreyu.seiri.tags.SidecarSerializer
import com.akoshreyu.seiri.tags.TagCategory
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SidecarEditorTest {
    private lateinit var database: SeiriDatabase
    private lateinit var store: MutableSidecars
    private lateinit var editor: SidecarEditor

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java).build()
        store = MutableSidecars()
        editor = SidecarEditor(database, store)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun saveDoesNotWriteWhenTheRowIsGone() = runBlocking {
        val before = store.writes
        val result = editor.save(99, "/storage/emulated/0/Pictures/Album/gone.jpg", """{"general":{"solo":1.0}}""")
        assertEquals(SidecarSaveResult.Failed, result)
        assertEquals(before, store.writes)
        assertNull(store.stat("/storage/emulated/0/Pictures/Album/gone.jpg").path)
    }

    @Test
    fun saveUpdatesRoomAllCategoriesUsageAndFtsAndDeletesWhenEmpty() = runBlocking {
        val first = media(1, "/storage/emulated/0/Pictures/Album/a.jpg")
        val second = media(2, "/storage/emulated/0/Pictures/Album/b.jpg")
        store.set(
            first.path,
            """{"rating":{"sensitive":0.9},"character":{"hatsune_miku":0.8},"general":{"1girl":0.9,"solo":0.7}}""",
            5,
            40,
        )
        store.set(second.path, """{"rating":{"general":0.95},"general":{"1girl":0.8}}""", 6, 20)
        LibraryIndexer(database, store).index(listOf(first, second), FolderSync(emptySet(), emptyList()))

        val edited = SidecarDocument(
            manualTags = SeiriManualTags(
                rating = "sensitive",
                character = listOf("hatsune miku", "megurine luka"),
                artist = listOf("some artist"),
                franchise = listOf("vocaloid"),
                meta = listOf("highres"),
                general = listOf("solo"),
            ),
            captions = mapOf("florence" to SeiriCaptionEntry("A caption that is not indexed", "2026-12-31T00:00:00Z")),
        )
        val text = SidecarSerializer.serialize(edited)
        val saved = editor.save(first.id, first.path, text)
        assertTrue(saved is SidecarSaveResult.Saved)
        val row = itemRow(first.id)
        assertEquals("sensitive", row.rating)
        // tagCount skips rating and captions.
        assertEquals(6, row.tagCount)
        assertEquals(store.stat(first.path).mtimeMillis, row.mtime)
        assertEquals(store.stat(first.path).sizeBytes, row.size)
        assertEquals(
            setOf(
                "sensitive" to TagCategory.RATING,
                "hatsune miku" to TagCategory.CHARACTER,
                "megurine luka" to TagCategory.CHARACTER,
                "some artist" to TagCategory.ARTIST,
                "vocaloid" to TagCategory.FRANCHISE,
                "highres" to TagCategory.META,
                "solo" to TagCategory.GENERAL,
            ),
            tagsFor(first.id),
        )
        assertTrue(matchFts("caption").isEmpty())
        assertEquals(1, usage("1girl", TagCategory.GENERAL))
        assertEquals(1, usage("vocaloid", TagCategory.FRANCHISE))
        assertEquals(1, usage("some artist", TagCategory.ARTIST))
        assertEquals(1, usage("highres", TagCategory.META))
        assertEquals(listOf("hatsune miku"), editor.suggest(TagCategory.CHARACTER, "hat").map { it.name })
        assertEquals(listOf("sensitive"), editor.suggest(TagCategory.RATING, "s").map { it.name })

        // Saving empty document deletes the sidecar file instead of writing {}.
        val deleted = editor.save(second.id, second.path, "")
        assertTrue(deleted is SidecarSaveResult.Saved)
        assertFalse(store.stat(second.path).exists)
        assertNull(itemRow(second.id).path)
        assertNull(itemRow(second.id).rating)
        assertEquals(0, itemRow(second.id).tagCount)
        assertNull(usage("1girl", TagCategory.GENERAL))
        assertTrue(matchFts("1girl").isEmpty())
    }

    @Test
    fun createSidecarInsertsManualRatingWithZeroTagCount() = runBlocking {
        val item = media(3, "/storage/emulated/0/Pictures/Album/c.jpg")
        LibraryIndexer(database, store).index(listOf(item), FolderSync(emptySet(), emptyList()))
        assertNull(itemRow(item.id).path)
        val text = SidecarSerializer.serialize(SidecarDocument.create("q")!!)
        val saved = editor.save(item.id, item.path, text) as SidecarSaveResult.Saved
        assertEquals("questionable", saved.parsed.rating)
        assertEquals(0, saved.parsed.tagCount)
        val row = itemRow(item.id)
        assertEquals("questionable", row.rating)
        assertEquals(0, row.tagCount)
        assertTrue(row.path != null)
        assertEquals(setOf("questionable" to TagCategory.RATING), tagsFor(item.id))
    }

    @Test
    fun conflictReloadsExternalFileAndDoesNotOverwrite() = runBlocking {
        val item = media(4, "/storage/emulated/0/Pictures/Album/d.jpg")
        store.set(item.path, """{"rating":{"general":0.9},"general":{"solo":0.8}}""", 5, 10)
        LibraryIndexer(database, store).index(listOf(item), FolderSync(emptySet(), emptyList()))
        store.set(item.path, """{"rating":{"explicit":0.99},"character":{"hatsune_miku":0.8},"general":{"1girl":0.9}}""", 9, 30)
        val writesBefore = store.writes
        val result = editor.save(item.id, item.path, """{"manual_tags":{"rating":"sensitive"}}""")
        assertTrue(result is SidecarSaveResult.Conflict)
        assertEquals(writesBefore, store.writes)
        assertTrue(store.read(item.path).contains("explicit"))
        val row = itemRow(item.id)
        assertEquals("explicit", row.rating)
        assertEquals(2, row.tagCount)
        assertEquals(9L, row.mtime)
        assertEquals(30L, row.size)
        assertEquals(
            setOf(
                "explicit" to TagCategory.RATING,
                "hatsune miku" to TagCategory.CHARACTER,
                "1girl" to TagCategory.GENERAL,
            ),
            tagsFor(item.id),
        )
    }

    @Test
    fun trashedPathLoadsAndSavesTheOriginalSidecar() = runBlocking {
        val item = media(8, "/storage/emulated/0/Pictures/Album/a.jpg")
        store.set(item.path, """{"rating":{"general":0.9},"general":{"stay":0.8}}""", 5, 8)
        LibraryIndexer(database, store).index(listOf(item), FolderSync(emptySet(), emptyList()))
        val trashed = "/storage/emulated/0/Pictures/Album/.trashed-9-a.jpg"
        val loaded = editor.load(trashed)
        assertTrue(loaded.hasFile)
        assertTrue(loaded.text!!.contains("stay"))
        val saved = editor.save(item.id, trashed, """{"rating":{"explicit":0.99},"general":{"solo":0.8}}""")
        assertTrue(saved is SidecarSaveResult.Saved)
        assertTrue(store.read(item.path).contains("explicit"))
        assertNull(store.stat(trashed).path)
    }

    @Test
    fun trashStorageSaveUpdatesTheAlbumSidecar() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory("seiri-trash-side").toFile()
        try {
            val album = File(root, "Pictures/Album").apply { mkdirs() }
            val mediaFile = File(album, "a.jpg").apply { writeText("img") }
            FileSidecarStore.write(mediaFile.absolutePath, """{"rating":{"general":0.9},"general":{"stay":0.8}}""")
            val item = media(9, mediaFile.absolutePath)
            LibraryIndexer(database, FileSidecarStore).index(listOf(item), FolderSync(emptySet(), emptyList()))
            val trashed = File(root, ".trash-storage/.trashed-9-a.jpg")
            val onDisk = SidecarEditor(database, FileSidecarStore)
            val kept = database.library().item(item.id)!!.sidecarPath
            val loaded = onDisk.load(SidecarFiles.originalMediaPath(trashed.path, kept))
            assertTrue(loaded.hasFile)
            assertTrue(loaded.text!!.contains("stay"))
            val updatedText = """{"rating":{"explicit":0.99},"general":{"solo":0.8}}""" + "\n"
            val saved = onDisk.save(item.id, trashed.path, updatedText)
            assertTrue(saved is SidecarSaveResult.Saved)
            assertEquals(updatedText, SidecarFiles.fileFor(mediaFile.path).readText())
            assertFalse(File(trashed.parentFile, "a.seiri.json").exists())
            assertFalse(File(trashed.parentFile, ".trashed-9-a.seiri.json").exists())
            val restored = media(9, mediaFile.absolutePath)
            onDisk.reloadFromDisk(restored.id, restored.path)
            val row = database.library().item(item.id)!!
            assertEquals("explicit", row.rating)
            assertTrue(row.sidecarPath!!.endsWith("a.seiri.json"))
            assertTrue(SidecarFiles.fileFor(mediaFile.path).exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun failedWriteLeavesFileAndRoomUntouched() = runBlocking {
        val item = media(5, "/storage/emulated/0/Pictures/Album/e.jpg")
        val original = """{"rating":{"sensitive":0.9},"general":{"1girl":0.8}}"""
        store.set(item.path, original, 8, 16)
        LibraryIndexer(database, store).index(listOf(item), FolderSync(emptySet(), emptyList()))
        val before = itemRow(item.id)
        store.fail = true
        val result = editor.save(item.id, item.path, """{"manual_tags":{"rating":"explicit"}}""")
        assertTrue(result is SidecarSaveResult.Failed)
        assertEquals(0, store.writes)
        assertEquals(original, store.read(item.path))
        assertEquals(before, itemRow(item.id))
        assertEquals(setOf("sensitive" to TagCategory.RATING, "1girl" to TagCategory.GENERAL), tagsFor(item.id))
    }

    @Test
    fun suggestCategorizedSeedsReferenceTagsAndDedupesAgainstExisting() = runBlocking {
        val tsv = """
            ganyu (genshin impact)	character	16652
            gawr gura	character	11448
            1girl	general	500000
        """.trimIndent()
        val seededEditor = SidecarEditor(
            database = database,
            sidecars = store,
            openReferenceTsv = { ByteArrayInputStream(tsv.toByteArray(Charsets.UTF_8)) },
        )
        val item = media(6, "/storage/emulated/0/Pictures/Album/f.jpg")
        store.set(item.path, """{"character":{"ganyu_(genshin_impact)":0.9},"general":{"blue_hair":0.8}}""", 9, 32)
        LibraryIndexer(database, store).index(listOf(item), FolderSync(emptySet(), emptyList()))

        val suggestions = seededEditor.suggestCategorized(TagCategory.CHARACTER, "ga")
        assertEquals(listOf("ganyu (genshin impact)"), suggestions.existing.map { it.name })
        assertEquals(listOf("gawr gura"), suggestions.reference.map { it.name })

        val filtered = seededEditor.suggestCategorized(
            category = TagCategory.CHARACTER,
            prefix = "ga",
            excludedNames = setOf("gawr gura"),
        )
        assertEquals(listOf("ganyu (genshin impact)"), filtered.existing.map { it.name })
        assertTrue(filtered.reference.isEmpty())
    }

    @Test
    fun migration3To4ClearsStaleTxtSidecarStamps() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE items (id INTEGER PRIMARY KEY, sidecar_path TEXT, sidecar_mtime INTEGER, sidecar_size INTEGER, rating TEXT, tag_count INTEGER)")
                        db.execSQL("CREATE TABLE tags (id INTEGER PRIMARY KEY, name TEXT, usage_count INTEGER)")
                        db.execSQL("CREATE TABLE item_tags (item_id INTEGER, tag_id INTEGER)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        helper.use {
            val db = it.writableDatabase
            db.execSQL("INSERT INTO items VALUES (1, '/a.txt', 10, 20, 'general', 2)")
            db.execSQL("INSERT INTO items VALUES (2, '/b.seiri.json', 10, 20, 'sensitive', 1)")
            db.execSQL("INSERT INTO tags VALUES (1, 'old', 1)")
            db.execSQL("INSERT INTO tags VALUES (2, 'keep', 1)")
            db.execSQL("INSERT INTO item_tags VALUES (1, 1)")
            db.execSQL("INSERT INTO item_tags VALUES (2, 2)")
            SeiriDatabase.MIGRATION_3_4.migrate(db)
            db.query("SELECT id, sidecar_path, rating, tag_count FROM items ORDER BY id").use { c ->
                assertTrue(c.moveToFirst())
                assertNull(c.getString(1))
                assertNull(c.getString(2))
                assertEquals(0, c.getInt(3))
                assertTrue(c.moveToNext())
                assertEquals("/b.seiri.json", c.getString(1))
                assertEquals("sensitive", c.getString(2))
                assertEquals(1, c.getInt(3))
            }
            db.query("SELECT name FROM tags").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("keep", c.getString(0))
                assertFalse(c.moveToNext())
            }
        }
    }

    @Test
    fun migration1To2CreatesReferenceTagsTable() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS tags (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        helper.use {
            val db = it.writableDatabase
            SeiriDatabase.MIGRATION_1_2.migrate(db)
            db.execSQL("INSERT INTO reference_tags (name, category, post_count) VALUES ('gawr gura', 'character', 11448)")
            db.query("SELECT name, category, post_count FROM reference_tags").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("gawr gura", cursor.getString(0))
                assertEquals("character", cursor.getString(1))
                assertEquals(11448, cursor.getInt(2))
            }
        }
    }

    private fun media(id: Long, path: String) = ScannedMedia(
        id = id,
        path = path,
        displayName = path.substringAfterLast('/'),
        mimeType = "image/jpeg",
        sizeBytes = 100,
        width = 100,
        height = 80,
        dateTakenMillis = 1_000,
        dateModifiedMillis = 1_000,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
    )

    private data class ItemRow(
        val rating: String?,
        val tagCount: Int,
        val path: String?,
        val mtime: Long,
        val size: Long,
    )

    private fun itemRow(id: Long): ItemRow =
        database.openHelper.readableDatabase
            .query(
                "SELECT rating, tag_count, sidecar_path, sidecar_mtime, sidecar_size FROM items WHERE id = ?",
                arrayOf<Any>(id),
            )
            .use { cursor ->
                check(cursor.moveToFirst())
                ItemRow(
                    rating = cursor.getString(0),
                    tagCount = cursor.getInt(1),
                    path = cursor.getString(2),
                    mtime = cursor.getLong(3),
                    size = cursor.getLong(4),
                )
            }

    private fun tagsFor(id: Long): Set<Pair<String, String>> =
        database.openHelper.readableDatabase
            .query(
                """
                SELECT tags.name, tags.category FROM item_tags
                JOIN tags ON tags.id = item_tags.tag_id
                WHERE item_tags.item_id = ?
                """.trimIndent(),
                arrayOf<Any>(id),
            )
            .use { cursor ->
                val tags = HashSet<Pair<String, String>>()
                while (cursor.moveToNext()) tags += cursor.getString(0) to cursor.getString(1)
                tags
            }

    private fun usage(name: String, category: String): Int? =
        database.openHelper.readableDatabase
            .query(
                "SELECT usage_count FROM tags WHERE name = ? AND category = ?",
                arrayOf(name, category),
            )
            .use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else null }

    private fun matchFts(match: String): List<String> =
        database.openHelper.readableDatabase
            .query("SELECT name FROM tags_fts WHERE tags_fts MATCH ?", arrayOf(match))
            .use { cursor ->
                val names = ArrayList<String>()
                while (cursor.moveToNext()) names += cursor.getString(0)
                names
            }

    private class MutableSidecars : SidecarStore {
        private val files = HashMap<String, Entry>()
        var writes: Int = 0
        var fail: Boolean = false

        fun key(path: String) = path.replace('\\', '/')

        fun set(path: String, text: String?, mtime: Long, size: Long) {
            val k = key(path)
            if (text == null) files.remove(k) else files[k] = Entry(text, mtime, size)
        }

        override fun stat(mediaPath: String): SidecarStat {
            val k = key(mediaPath)
            val entry = files[k] ?: return SidecarStat(null, 0, 0)
            return SidecarStat("${k.substringBeforeLast('.')}.seiri.json", entry.mtime, entry.size)
        }

        override fun read(mediaPath: String): String = files.getValue(key(mediaPath)).text

        override fun write(mediaPath: String, text: String): SidecarStat {
            if (fail) throw IOException("disk")
            writes += 1
            val k = key(mediaPath)
            files[k] = Entry(text, mtime = (files[k]?.mtime ?: 0L) + 1, size = text.toByteArray().size.toLong())
            return stat(k)
        }

        override fun delete(mediaPath: String): SidecarStat {
            files.remove(key(mediaPath))
            return SidecarStat(null, 0, 0)
        }

        private data class Entry(val text: String, val mtime: Long, val size: Long)
    }
}
