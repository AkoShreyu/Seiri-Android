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
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.data.db.TagEntity
import com.akoshreyu.seiri.tags.TagCategory
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SearchBenchmarkTest {
    private lateinit var database: SeiriDatabase
    private lateinit var store: MemorySidecars

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java).build()
        store = MemorySidecars()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test(timeout = 180_000)
    fun searchAndSuggestionsStayWithinLooseLimits() = runBlocking {
        val indexer = LibraryIndexer(database, store)
        val media = ArrayList<ScannedMedia>(10_000)
        for (index in 0 until 10_000) {
            val item = ScannedMedia(
                id = index + 1L,
                path = "/storage/emulated/0/Pictures/Batch${index % 20}/img_$index.jpg",
                displayName = "img_$index.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 1_000L + index,
                width = 8,
                height = 8,
                dateTakenMillis = 1_000L + index,
                dateModifiedMillis = 1_000L + index,
                durationMillis = 0,
                isFavorite = false,
                isTrashed = false,
            )
            media += item
            store.put(item.path, sidecarFor(index))
        }
        indexer.index(media, FolderSync(emptySet(), emptyList()))
        val runner = SearchRunner(database.library())
        val lexicon = lexicon()
        val ids = ids()
        val query = runner.prepare(
            chips = SearchGrammar.parse("tag_0 tag_1 -tag_50 ~tag_2 ~tag_3 type:image size:>=1000b", lexicon, SearchGrammar.UTC),
            lexicon = lexicon,
            scope = SearchScope.Global,
            folderId = null,
            sort = SearchSort.Newest,
        ) { name, category -> ids[name to category].orEmpty() }!!

        val searchStarted = System.nanoTime()
        val page = runner.page(query, limit = 60, offset = 0)
        val searchMs = elapsedMs(searchStarted)
        val countStarted = System.nanoTime()
        val count = runner.count(query)
        val countMs = elapsedMs(countStarted)
        val full = runner.list(query)
        assertEquals(full.take(60).map { it.id }, page.map { it.id })
        assertEquals(full.drop(60).first().id, runner.page(query, limit = 1, offset = 60).single().id)
        assertEquals(full.size.toLong(), count)
        assertTrue(page.isNotEmpty())

        database.withTransaction {
            val dao = database.library()
            for (index in 0 until 20_000) {
                dao.insertTag(
                    TagEntity(
                        name = "alpha$index beta${index % 80}",
                        displayName = "alpha$index beta${index % 80}",
                        category = TagCategory.GENERAL,
                        usageCount = 20_000 - index,
                    ),
                )
            }
        }
        val suggestStarted = System.nanoTime()
        val suggestions = runner.suggest(TagCategory.GENERAL, "beta", 8)
        val suggestMs = elapsedMs(suggestStarted)
        assertEquals(8, suggestions.size)
        assertTrue(suggestions.zipWithNext().all { (left, right) ->
            left.usageCount > right.usageCount || (left.usageCount == right.usageCount && left.name <= right.name)
        })

        println("SEIRI_BENCH search=${searchMs}ms count=${countMs}ms suggest=${suggestMs}ms")
        assertTrue("search took ${searchMs}ms", searchMs < 1_000)
        assertTrue("count took ${countMs}ms", countMs < 1_000)
        assertTrue("suggest took ${suggestMs}ms", suggestMs < 300)
    }

    @Test(timeout = 60_000)
    fun tagCatalogQueryScalesQuicklyToTenThousandTags() = runBlocking {
        val dao = database.library()
        database.withTransaction {
            for (index in 0 until 10_000) {
                dao.insertTag(
                    TagEntity(
                        name = "tag_catalog_$index",
                        displayName = "Tag Catalog $index",
                        category = if (index % 10 == 0) TagCategory.CHARACTER else TagCategory.GENERAL,
                        usageCount = 10_000 - index,
                    ),
                )
            }
        }
        val started = System.nanoTime()
        val catalog = dao.tagCatalog()
        val catalogMs = elapsedMs(started)
        println("SEIRI_BENCH tagCatalog_10k=${catalogMs}ms size=${catalog.size}")
        assertEquals(10_000, catalog.size)
        assertEquals("tag_catalog_0", catalog.first().name)
        assertEquals(10_000, catalog.first().usageCount)
        assertTrue("10k tagCatalog took ${catalogMs}ms", catalogMs < 1_000)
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

    private fun sidecarFor(index: Int): String {
        val rating = RATINGS[index % RATINGS.size]
        val entries = (0 until 10).joinToString(",") { offset ->
            val number = (index + offset) % 300
            """"tag_$number":0.8"""
        }
        return """{"rating":{"$rating":0.95},"general":{$entries}}"""
    }

    private fun elapsedMs(started: Long): Long = (System.nanoTime() - started) / 1_000_000

    private class MemorySidecars : SidecarStore {
        private val files = HashMap<String, String>()
        fun put(path: String, text: String) {
            files[path] = text
        }
        override fun stat(mediaPath: String): SidecarStat =
            if (mediaPath in files) SidecarStat("${mediaPath.substringBeforeLast('.')}.seiri.json", 1, 8) else SidecarStat(null, 0, 0)
        override fun read(mediaPath: String): String = files.getValue(mediaPath)
        override fun write(mediaPath: String, text: String): SidecarStat = stat(mediaPath)
    }

    private companion object {
        val RATINGS = arrayOf("general", "sensitive", "questionable", "explicit")
    }
}
