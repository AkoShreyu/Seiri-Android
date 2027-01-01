/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import androidx.room.withTransaction
import com.akoshreyu.seiri.data.db.IndexedSidecar
import com.akoshreyu.seiri.data.db.ItemTagEntity
import com.akoshreyu.seiri.data.db.LibraryDao
import com.akoshreyu.seiri.data.db.ReferenceTagEntity
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.data.db.TagEntity
import com.akoshreyu.seiri.data.db.TagSuggestion
import com.akoshreyu.seiri.tags.ParsedSidecar
import com.akoshreyu.seiri.tags.SidecarFiles
import com.akoshreyu.seiri.tags.SidecarParser
import com.akoshreyu.seiri.tags.TagCategory
import com.akoshreyu.seiri.tags.TagNormalizer
import com.akoshreyu.seiri.tags.search.SearchSql
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader

sealed interface SidecarSaveResult {
    data class Saved(val parsed: ParsedSidecar, val stat: SidecarStat, val text: String) : SidecarSaveResult
    data class Conflict(val parsed: ParsedSidecar, val stat: SidecarStat, val text: String) : SidecarSaveResult
    data object Failed : SidecarSaveResult
}

data class LoadedSidecar(
    val text: String?,
    val parsed: ParsedSidecar,
    val hasFile: Boolean,
)

data class CategorizedTagSuggestions(
    val existing: List<TagSuggestion> = emptyList(),
    val reference: List<TagSuggestion> = emptyList(),
)

/** Index stamp matches the file currently on disk. */
fun sidecarMatchesIndex(
    indexedPath: String?,
    indexedMtime: Long,
    indexedSize: Long,
    stat: SidecarStat,
): Boolean {
    val indexedExists = indexedPath != null
    if (indexedExists != stat.exists) return false
    if (!stat.exists) return true
    return indexedMtime == stat.mtimeMillis && indexedSize == stat.sizeBytes
}

/** LIKE prefix with `%`, `_`, and `\` escaped, then a trailing `%`. */
fun tagLikePrefix(prefix: String): String = buildString(prefix.length + 1) {
    for (character in prefix) {
        if (character == '\\' || character == '%' || character == '_') append('\\')
        append(character)
    }
    append('%')
}

/**
 * Writes a sidecar only when its mtime and size still match the Room index, then updates the
 * item, tags, usage counts, and FTS in one transaction. A failed write leaves both alone.
 * An external change is reloaded into Room instead of being overwritten.
 */
class SidecarEditor(
    private val database: SeiriDatabase,
    private val sidecars: SidecarStore,
    private val gate: suspend (suspend () -> Unit) -> Unit = { block -> block() },
    private val openReferenceTsv: (() -> InputStream?)? = null,
) {
    private val referenceSeedMutex = Mutex()
    @Volatile private var referenceSeeded = false

    suspend fun load(mediaPath: String): LoadedSidecar = withContext(Dispatchers.IO) {
        val path = SidecarFiles.originalMediaPath(mediaPath)
        val stat = sidecars.stat(path)
        if (!stat.exists) {
            return@withContext LoadedSidecar(text = null, parsed = EMPTY, hasFile = false)
        }
        val text = sidecars.read(path)
        LoadedSidecar(text = text, parsed = SidecarParser.parse(text), hasFile = true)
    }

    suspend fun ensureReferenceTagsSeeded() {
        if (referenceSeeded) return
        val opener = openReferenceTsv ?: return
        withContext(Dispatchers.IO) {
            referenceSeedMutex.withLock {
                if (referenceSeeded) return@withLock
                val dao = database.library()
                if (dao.referenceTagCount() > 0) {
                    referenceSeeded = true
                    return@withLock
                }
                val stream = try {
                    opener()
                } catch (_: IOException) {
                    null
                } ?: run {
                    referenceSeeded = true
                    return@withLock
                }
                val batch = ArrayList<ReferenceTagEntity>(REFERENCE_BATCH_SIZE)
                database.withTransaction {
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { lines ->
                        for (line in lines) {
                            val parts = line.split('\t')
                            if (parts.size < 3) continue
                            val name = TagNormalizer.normalize(parts[0])
                            val category = parts[1].trim()
                            val count = parts[2].toIntOrNull() ?: 0
                            if (name.isEmpty() || category.isEmpty()) continue
                            batch.add(ReferenceTagEntity(name = name, category = category, postCount = count))
                            if (batch.size >= REFERENCE_BATCH_SIZE) {
                                dao.insertReferenceTags(batch.toList())
                                batch.clear()
                            }
                        }
                    }
                    if (batch.isNotEmpty()) {
                        dao.insertReferenceTags(batch)
                    }
                }
                referenceSeeded = true
            }
        }
    }

    suspend fun suggest(category: String, prefix: String, limit: Int = 8): List<TagSuggestion> =
        withContext(Dispatchers.IO) {
            val (prefixLike, wordLike) = SearchSql.suggestionLikes(TagNormalizer.normalize(prefix))
            database.library().tagsWithPrefix(category, prefixLike, wordLike, limit)
        }

    suspend fun suggestCategorized(
        category: String,
        prefix: String,
        excludedNames: Set<String> = emptySet(),
        existingLimit: Int = 12,
        referenceLimit: Int = 16,
    ): CategorizedTagSuggestions = withContext(Dispatchers.IO) {
        val normalized = TagNormalizer.normalize(prefix)
        val (prefixLike, wordLike) = SearchSql.suggestionLikes(normalized)
        val dao = database.library()
        val existing = dao.tagsWithPrefix(
            category = category,
            prefixLike = prefixLike,
            wordLike = wordLike,
            limit = (existingLimit + excludedNames.size).coerceAtMost(MAX_SUGGEST_QUERY),
        ).filterNot { it.name in excludedNames }
            .take(existingLimit)
        if (normalized.isEmpty()) {
            return@withContext CategorizedTagSuggestions(existing = existing, reference = emptyList())
        }
        ensureReferenceTagsSeeded()
        val seen = HashSet<String>(excludedNames.size + existing.size)
        seen.addAll(excludedNames)
        for (item in existing) seen.add(item.name)
        val reference = dao.referenceTagsMatching(
            category = category,
            prefixLike = prefixLike,
            wordLike = wordLike,
            limit = (referenceLimit + seen.size).coerceAtMost(MAX_SUGGEST_QUERY),
        ).filterNot { it.name in seen }
            .take(referenceLimit)
        CategorizedTagSuggestions(existing = existing, reference = reference)
    }

    suspend fun save(itemId: Long, mediaPath: String, text: String): SidecarSaveResult =
        withContext(Dispatchers.IO) {
            var result: SidecarSaveResult = SidecarSaveResult.Failed
            gate {
                val stamp = database.library().sidecarStamp(itemId)
                // No row means the photo was deleted. That used to match a missing sidecar and
                // write an orphan .seiri.json beside the old path.
                if (stamp == null) {
                    result = SidecarSaveResult.Failed
                    return@gate
                }
                val path = SidecarFiles.originalMediaPath(mediaPath, stamp.sidecarPath)
                val stat = sidecars.stat(path)
                if (!matches(stamp, stat)) {
                    result = reload(itemId, path, stat)
                    return@gate
                }
                if (text.isBlank()) {
                    val deleted = try {
                        sidecars.delete(path)
                    } catch (_: IOException) {
                        result = SidecarSaveResult.Failed
                        return@gate
                    }
                    updateIndex(itemId, EMPTY, deleted)
                    result = SidecarSaveResult.Saved(EMPTY, deleted, "")
                    return@gate
                }
                val parsed = SidecarParser.parseOrNull(text) ?: run {
                    result = SidecarSaveResult.Failed
                    return@gate
                }
                if (parsed.isEmpty) {
                    val deleted = try {
                        sidecars.delete(path)
                    } catch (_: IOException) {
                        result = SidecarSaveResult.Failed
                        return@gate
                    }
                    updateIndex(itemId, EMPTY, deleted)
                    result = SidecarSaveResult.Saved(EMPTY, deleted, "")
                    return@gate
                }
                val written = try {
                    sidecars.write(path, text)
                } catch (_: IOException) {
                    result = SidecarSaveResult.Failed
                    return@gate
                }
                updateIndex(itemId, parsed, written)
                result = SidecarSaveResult.Saved(parsed, written, text)
            }
            result
        }

    /** Reads the sidecar now on disk into Room. Does not write the file. Caller holds the write lock. */
    suspend fun reloadFromDisk(itemId: Long, mediaPath: String) {
        val stamp = database.library().sidecarStamp(itemId)
        val path = SidecarFiles.originalMediaPath(mediaPath, stamp?.sidecarPath)
        reload(itemId, path, sidecars.stat(path))
    }

    private suspend fun reload(itemId: Long, mediaPath: String, stat: SidecarStat): SidecarSaveResult {
        val text = if (stat.exists) {
            try {
                sidecars.read(mediaPath)
            } catch (_: IOException) {
                return SidecarSaveResult.Failed
            }
        } else {
            ""
        }
        val parsed = if (text.isEmpty() && !stat.exists) EMPTY else SidecarParser.parse(text)
        updateIndex(itemId, parsed, stat)
        return SidecarSaveResult.Conflict(parsed, stat, text)
    }

    private fun matches(stamp: IndexedSidecar?, stat: SidecarStat): Boolean = sidecarMatchesIndex(
        indexedPath = stamp?.sidecarPath,
        indexedMtime = stamp?.sidecarMtime ?: 0L,
        indexedSize = stamp?.sidecarSize ?: 0L,
        stat = stat,
    )

    private suspend fun updateIndex(itemId: Long, parsed: ParsedSidecar, stat: SidecarStat) {
        val dao = database.library()
        if (dao.sidecarStamp(itemId) == null) return
        database.withTransaction {
            dao.updateSidecar(
                id = itemId,
                sidecarPath = stat.path,
                sidecarMtime = if (stat.exists) stat.mtimeMillis else 0L,
                sidecarSize = if (stat.exists) stat.sizeBytes else 0L,
                rating = parsed.rating,
                tagCount = parsed.tagCount,
            )
            // Diff this item only. Room's FTS content triggers follow tag inserts, usage updates,
            // and deletes, which is the same path the indexer uses.
            val previous = dao.itemTagIds(itemId).toSet()
            val next = LinkedHashSet<Long>()
            for (ref in tagRefs(parsed)) next += tagId(dao, ref)
            val removed = (previous - next).toList()
            val added = (next - previous).toList()
            if (removed.isNotEmpty()) {
                dao.deleteItemTagLinks(itemId, removed)
                dao.adjustUsage(removed, -1)
                dao.deleteTagsIfUnused(removed)
            }
            if (added.isNotEmpty()) {
                dao.insertItemTags(added.map { ItemTagEntity(itemId = itemId, tagId = it) })
                dao.adjustUsage(added, 1)
            }
        }
    }

    private fun tagRefs(parsed: ParsedSidecar): List<TagRef> {
        val refs = ArrayList<TagRef>(parsed.tagCount + 1)
        val rating = parsed.rating
        if (rating != null) refs += TagRef(rating, TagCategory.RATING)
        for (category in TagCategory.TAG_CATEGORIES) {
            for (tag in parsed.tagsFor(category)) refs += TagRef(tag.name, category)
        }
        return refs
    }

    private data class TagRef(val name: String, val category: String)

    private suspend fun tagId(dao: LibraryDao, ref: TagRef): Long {
        dao.findTag(ref.name, ref.category)?.let { return it }
        return dao.insertTag(
            TagEntity(name = ref.name, displayName = ref.name, category = ref.category, usageCount = 0),
        )
    }

    private companion object {
        const val REFERENCE_BATCH_SIZE = 1000
        const val MAX_SUGGEST_QUERY = 48
        val EMPTY = ParsedSidecar.EMPTY
    }
}
