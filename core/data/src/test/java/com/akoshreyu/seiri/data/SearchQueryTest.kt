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
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.tags.TagCategory
import com.akoshreyu.seiri.tags.search.SearchChip
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.ChipPolarity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SearchQueryTest {
    private val zone = ZoneOffset.UTC
    private lateinit var database: SeiriDatabase
    private lateinit var runner: SearchRunner
    private lateinit var store: MemorySidecars

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java).build()
        runner = SearchRunner(database.library())
        store = MemorySidecars()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun filtersSortsPagesAndSuggestions() = runBlocking {
        val indexer = LibraryIndexer(database, store)
        val media = ArrayList<ScannedMedia>()
        media += item(1, "/storage/emulated/0/Pictures/Twitter/miku_photo.jpg", taken = day("2024-01-15"), size = 2L * 1024 * 1024, favorite = true)
        media += item(2, "/storage/emulated/0/Pictures/Twitter/solo.jpg", taken = day("2023-05-01"), size = 100)
        media += item(3, "/storage/emulated/0/Pictures/Camera/plain.jpg", taken = day("2022-01-01"), size = 50)
        media += item(4, "/storage/emulated/0/Pictures/Camera/clip.mp4", taken = day("2024-06-01"), size = 9L * 1024 * 1024, video = true)
        media += item(5, "/storage/emulated/0/Download/Twitter/also.jpg", taken = day("2024-02-02"), size = 3000)
        media += item(6, "/storage/emulated/0/Pictures/Twitter/gone.jpg", taken = day("2024-03-03"), size = 4000, trashed = true)
        media += item(7, "/storage/emulated/0/Pictures/Hidden/secret.jpg", taken = day("2024-04-04"), size = 5000)
        media += item(8, "/storage/emulated/0/Pictures/Camera/old.jpeg", taken = day("2021-01-01"), size = 800)
        store.put(media[0].path, """{"rating":{"sensitive":0.9},"character":{"hatsune_miku":0.8},"general":{"long_hair":0.9,"smile":0.8,"blue_eyes":0.7}}""")
        store.put(media[1].path, """{"rating":{"explicit":0.95},"general":{"solo":0.8}}""")
        store.put(media[3].path, """{"rating":{"general":0.9},"general":{"smile":0.8,"blush":0.7}}""")
        store.put(media[4].path, """{"rating":{"sensitive":0.9},"general":{"smile":0.8}}""")
        store.put(media[5].path, """{"rating":{"sensitive":0.9},"general":{"smile":0.8}}""")
        store.put(media[6].path, """{"rating":{"general":0.9},"general":{"smile":0.8}}""")
        store.put(media[7].path, """{"rating":{"general":0.9},"general":{"blush":0.8,"long blue hair":0.7}}""")
        indexer.index(media, FolderSync(setOf("/storage/emulated/0/Pictures/Hidden"), emptyList()))

        val lexicon = lexicon()
        val ids = ids()

        val andQuery = bound("hatsune_miku long_hair", lexicon, ids)
        assertEquals(listOf(1L), runner.list(andQuery).map { it.id })

        val excluded = bound("smile -solo", lexicon, ids)
        assertEquals(setOf(1L, 4L, 5L), runner.list(excluded).map { it.id }.toSet())

        val anyOf = bound("~smile ~blush -smile", lexicon, ids)
        assertEquals(listOf(8L), runner.list(anyOf).map { it.id })

        val bare = bound("hatsune miku", lexicon, ids)
        assertEquals(listOf(1L), runner.list(bare).map { it.id })

        val ratings = runner.list(bound("rating:g rating:s", lexicon, ids)).map { it.id }
        assertTrue(ratings.containsAll(listOf(1L, 4L, 5L, 8L)))
        assertTrue(2L !in ratings)
        assertTrue(3L !in ratings)
        val notExplicit = runner.list(bound("-rating:e", lexicon, ids)).map { it.id }
        assertTrue(3L in notExplicit)
        assertTrue(2L !in notExplicit)

        assertEquals(listOf(1L), runner.list(bound("file:miku_photo", lexicon, ids)).map { it.id })
        assertEquals(emptyList<Long>(), runner.list(bound("file:mi%ku", lexicon, ids)).map { it.id })
        assertEquals(listOf(4L), runner.list(bound("type:video", lexicon, ids)).map { it.id })
        assertEquals(listOf(8L), runner.list(bound("format:jpeg", lexicon, ids)).map { it.id })
        assertTrue(1L !in runner.list(bound("format:jpeg", lexicon, ids)).map { it.id })
        assertEquals(listOf(1L), runner.list(bound("size:1mb..3mb", lexicon, ids)).map { it.id })
        assertEquals(listOf(1L), runner.list(bound("taken:>=2024-01-01 taken:<2024-02-01 folder:Twitter", lexicon, ids)).map { it.id })
        assertEquals(setOf(1L, 5L), runner.list(bound("folder:Twitter smile", lexicon, ids)).map { it.id }.toSet())
        assertEquals(listOf(3L), runner.list(bound("tag_status:untagged", lexicon, ids)).map { it.id })
        assertTrue(1L in runner.list(bound("tag_status:tagged tag_count:>=4", lexicon, ids)).map { it.id })

        assertNull(runner.prepare(emptyList(), lexicon, SearchScope.Favorites, null, SearchSort.Newest) { _, _ -> emptyList() })
        val favorites = bound("tag_count:>=0", lexicon, ids, SearchScope.Favorites)
        assertEquals(listOf(1L), runner.list(favorites).map { it.id })
        val trash = bound("smile", lexicon, ids, SearchScope.Trash)
        assertEquals(listOf(6L), runner.list(trash).map { it.id })
        val folderId = database.library().folderId("/storage/emulated/0/Pictures/Twitter")!!
        val folder = SearchSqlBind.folder(runner, lexicon, ids, folderId, "smile")
        assertEquals(listOf(1L), runner.list(folder).map { it.id })
        assertTrue(7L !in runner.list(bound("smile", lexicon, ids)).map { it.id })

        val bySize = runner.list(bound("tag_count:>=0", lexicon, ids, SearchScope.All, SearchSort.Size)).map { it.id }
        assertEquals(4L, bySize.first())
        val byName = runner.list(bound("tag_count:>=0", lexicon, ids, SearchScope.All, SearchSort.Name)).map { it.displayName }
        assertEquals(byName.sortedBy { it.lowercase() }, byName)
        val byRating = runner.list(bound("tag_count:>=0", lexicon, ids, SearchScope.All, SearchSort.Rating))
        assertEquals("explicit", byRating.first().rating)

        val newest = runner.list(bound("tag_count:>=0", lexicon, ids, SearchScope.All, SearchSort.Newest)).map { it.id }
        val page = runner.page(bound("tag_count:>=0", lexicon, ids, SearchScope.All, SearchSort.Newest), limit = 2, offset = 2)
        assertEquals(newest.drop(2).take(2), page.map { it.id })
        assertEquals(newest.size.toLong(), runner.count(bound("tag_count:>=0", lexicon, ids, SearchScope.All, SearchSort.Newest)))

        val suggestions = runner.suggest(null, "blue", 8).map { it.name }
        assertEquals(listOf("blue eyes", "long blue hair"), suggestions)
        assertTrue(suggestions.indexOf("blue eyes") < suggestions.indexOf("long blue hair") ||
            runner.suggest(null, "blue", 8).let { rows ->
                rows.first { it.name == "blue eyes" }.usageCount >= rows.first { it.name == "long blue hair" }.usageCount
            })
        assertEquals(listOf("hatsune miku"), runner.suggest(TagCategory.CHARACTER, "hat", 8).map { it.name })
        val smileLibrary = runner.suggest(TagCategory.GENERAL, "smile", 8).first { it.name == "smile" }
        val twitter = "/storage/emulated/0/Pictures/Twitter"
        val twitterId = database.library().folderId(twitter)!!
        val smileInAlbum = runner.suggest(
            TagCategory.GENERAL,
            "smile",
            8,
            SearchScope.Folder(twitter),
            twitterId,
        ).first { it.name == "smile" }
        assertEquals(1, smileInAlbum.usageCount)
        assertTrue(smileLibrary.usageCount > smileInAlbum.usageCount)
        val smileFavorites = runner.suggest(TagCategory.GENERAL, "smile", 8, SearchScope.Favorites)
            .first { it.name == "smile" }
        assertEquals(1, smileFavorites.usageCount)
        val smileTrash = runner.suggest(TagCategory.GENERAL, "smile", 8, SearchScope.Trash)
            .first { it.name == "smile" }
        assertEquals(1, smileTrash.usageCount)
        val editor = database.library().tagsWithPrefix(TagCategory.GENERAL, "blue%", "% blue%", 8).map { it.name }
        assertEquals(listOf("blue eyes", "long blue hair"), editor)

        var lookups = 0
        val blocked = runner.prepare(
            chips = listOf(
                SearchChip.Tag("solo", TagCategory.GENERAL, ChipPolarity.Include),
                SearchChip.Tag("solo", TagCategory.GENERAL, ChipPolarity.Exclude),
            ),
            lexicon = lexicon,
            scope = SearchScope.Global,
            folderId = null,
            sort = SearchSort.Newest,
        ) { _, _ ->
            lookups += 1
            emptyList()
        }
        assertNull(blocked)
        assertEquals(0, lookups)
    }

    private suspend fun lexicon(): SearchLexicon {
        val tags = database.library().tagKeys().map { SearchLexicon.TagHit(it.name, it.category) }
        val folders = database.library().allFolders().filter { !it.hidden }.map { it.name }
        return SearchLexicon(tags, folders)
    }

    private suspend fun ids(): Map<Pair<String, String?>, List<Long>> {
        val grouped = HashMap<Pair<String, String?>, MutableList<Long>>()
        for (tag in database.library().tagKeys()) {
            grouped.getOrPut(tag.name to tag.category) { mutableListOf() }.add(tag.id)
            grouped.getOrPut(tag.name to null) { mutableListOf() }.add(tag.id)
        }
        return grouped
    }

    private fun bound(
        raw: String,
        lexicon: SearchLexicon,
        ids: Map<Pair<String, String?>, List<Long>>,
        scope: SearchScope = SearchScope.Global,
        sort: SearchSort = SearchSort.Newest,
    ) = runner.prepare(
        chips = if (raw.isBlank()) emptyList() else SearchGrammar.parse(raw, lexicon, zone),
        lexicon = lexicon,
        scope = scope,
        folderId = null,
        sort = sort,
    ) { name, category -> ids[name to category].orEmpty() }!!

    private fun item(
        id: Long,
        path: String,
        taken: Long,
        size: Long,
        favorite: Boolean = false,
        trashed: Boolean = false,
        video: Boolean = false,
    ) = ScannedMedia(
        id = id,
        path = path,
        displayName = path.substringAfterLast('/'),
        mimeType = if (video) "video/mp4" else if (path.endsWith(".jpeg")) "image/jpeg" else "image/jpeg",
        sizeBytes = size,
        width = 10,
        height = 10,
        dateTakenMillis = taken,
        dateModifiedMillis = taken,
        durationMillis = if (video) 1000 else 0,
        isFavorite = favorite,
        isTrashed = trashed,
    )

    private fun day(text: String) = LocalDate.parse(text).atStartOfDay(zone).toInstant().toEpochMilli()

    private class MemorySidecars : SidecarStore {
        private val files = HashMap<String, String>()
        fun put(path: String, text: String) {
            files[path] = text
        }
        override fun stat(mediaPath: String): SidecarStat =
            if (mediaPath in files) SidecarStat("${mediaPath.substringBeforeLast('.')}.seiri.json", 1, files.getValue(mediaPath).length.toLong())
            else SidecarStat(null, 0, 0)
        override fun read(mediaPath: String): String = files.getValue(mediaPath)
        override fun write(mediaPath: String, text: String): SidecarStat = stat(mediaPath)
    }
}

private object SearchSqlBind {
    fun folder(
        runner: SearchRunner,
        lexicon: SearchLexicon,
        ids: Map<Pair<String, String?>, List<Long>>,
        folderId: Long,
        raw: String,
    ) = runner.prepare(
        chips = SearchGrammar.parse(raw, lexicon, ZoneOffset.UTC),
        lexicon = lexicon,
        scope = SearchScope.Folder("/storage/emulated/0/Pictures/Twitter"),
        folderId = folderId,
        sort = SearchSort.Newest,
    ) { name, category -> ids[name to category].orEmpty() }!!
}
