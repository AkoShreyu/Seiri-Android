/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

// Adapted from Coon Gallery (https://github.com/BOTPanzer/Coon-Gallery)
// Library.kt — MediaStore files query that includes trashed items.

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.os.Bundle
import android.provider.MediaStore
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.splitMix64

/** Album summaries from one MediaStore pass. Callers must not invoke this on the main thread. */
data class LibraryCatalog(
    val allCount: Int = 0,
    val allSizeBytes: Long = 0L,
    val allCover: MediaItem? = null,
    val favoritesCount: Int = 0,
    val favoritesSizeBytes: Long = 0L,
    val favoritesCover: MediaItem? = null,
    val trashCount: Int = 0,
    val trashSizeBytes: Long = 0L,
    val trashCover: MediaItem? = null,
    val albums: List<Album> = emptyList(),
)

class MediaStoreReader(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    fun query(hiddenFolders: Set<String>): List<ScannedMedia> =
        readRows(librarySelection(hiddenFolders), sort = null, limit = null, offset = null)
            .filter { it.isTrashed || FolderRules.isPathVisible(it.path, hiddenFolders) }

    /** Files under [folder], including nested albums, for a folder-only index. */
    fun queryUnder(folder: String, hiddenFolders: Set<String>): List<ScannedMedia> {
        val scan = FolderRules.libraryScanSelection(
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.IS_TRASHED,
            hiddenFolders,
        )
        val selection = "${mediaTypeClause()} AND ${MediaStore.MediaColumns.DATA} LIKE ? ESCAPE '\\' AND ${scan.clause}"
        val args = mediaTypeArgs() + FolderRules.likePrefix(folder) + scan.args
        return readRows(SqlSelection(selection, args), sort = null, limit = null, offset = null)
            .filter { it.isTrashed || FolderRules.isPathVisible(it.path, hiddenFolders) }
    }

    /**
     * Counts, sizes, and covers for the home screen.
     * MediaStore has no parent-path column, so this streams one cursor into a handful of folder
     * accumulators instead of retaining every photo or grouping in Kotlin on each UI emission.
     */
    fun queryCatalog(hiddenFolders: Set<String>): LibraryCatalog {
        val cursor = queryCursor(librarySelection(hiddenFolders), sort = null, limit = null, offset = null)
            ?: return LibraryCatalog()
        cursor.use { rows ->
            val columns = Columns(rows)
            val all = CoverAcc()
            val favorites = CoverAcc()
            val trash = CoverAcc()
            val folders = HashMap<String, CoverAcc>()
            while (rows.moveToNext()) {
                val item = columns.read(rows) ?: continue
                if (item.isTrashed) {
                    trash.accept(item)
                    continue
                }
                if (!FolderRules.isPathVisible(item.path, hiddenFolders)) continue
                all.accept(item)
                if (item.isFavorite) favorites.accept(item)
                val parent = AlbumGrouping.parentFolderPath(item.path) ?: continue
                folders.getOrPut(parent) { CoverAcc() }.accept(item)
            }
            val albums = folders.mapNotNull { (path, acc) ->
                val cover = acc.cover ?: return@mapNotNull null
                Album(
                    path = path,
                    name = path.substringAfterLast('/').ifEmpty { path },
                    count = acc.count,
                    cover = cover,
                    totalSizeBytes = acc.size,
                    untaggedCount = UNKNOWN_UNTAGGED,
                )
            }.sortedWith(compareByDescending<Album> { it.cover.sortTimeMillis() }.thenBy { it.path })
            return LibraryCatalog(
                allCount = all.count,
                allSizeBytes = all.size,
                allCover = all.cover,
                favoritesCount = favorites.count,
                favoritesSizeBytes = favorites.size,
                favoritesCover = favorites.cover,
                trashCount = trash.count,
                trashSizeBytes = trash.size,
                trashCover = trash.cover,
                albums = albums,
            )
        }
    }

    fun page(
        albumKey: String,
        hiddenFolders: Set<String>,
        limit: Int,
        offset: Int,
        sort: SearchSort = SearchSort.Newest,
        randomSeed: Long = 0L,
    ): List<MediaItem> = loadAlbum(albumKey, hiddenFolders, limit, offset, sort, randomSeed)

    fun listAlbum(
        albumKey: String,
        hiddenFolders: Set<String>,
        sort: SearchSort = SearchSort.Newest,
        randomSeed: Long = 0L,
    ): List<MediaItem> = loadAlbum(albumKey, hiddenFolders, limit = null, offset = null, sort, randomSeed)

    /** Rows in [albumKey], same order as [page]. Empty when [albumKey] is not an album. */
    fun sortTimes(
        albumKey: String,
        hiddenFolders: Set<String>,
        sort: SearchSort = SearchSort.Newest,
    ): LongArray {
        if (sort == SearchSort.Random) return LongArray(0)
        val selection = albumSelection(albumKey, hiddenFolders) ?: return LongArray(0)
        val cursor = queryCursor(
            selection,
            mediaStoreOrder(sort),
            limit = null,
            offset = null,
            projection = TIME_PROJECTION,
        ) ?: return LongArray(0)
        cursor.use { rows ->
            val count = rows.count
            if (count <= 0) return LongArray(0)
            val taken = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
            val modified = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val times = LongArray(count)
            var index = 0
            while (rows.moveToNext() && index < count) {
                val shot = if (rows.isNull(taken)) 0L else rows.getLong(taken)
                val changed = if (rows.isNull(modified)) 0L else rows.getLong(modified) * 1000L
                times[index++] = if (shot > 0L) shot else changed
            }
            return if (index == count) times else times.copyOf(index)
        }
    }

    fun countAlbum(albumKey: String, hiddenFolders: Set<String>): Int {
        val selection = albumSelection(albumKey, hiddenFolders) ?: return 0
        val cursor = queryCursor(selection, sort = null, limit = null, offset = null, projection = ID_PROJECTION)
            ?: return 0
        cursor.use { return it.count }
    }

    /** Ids from [ids] that this album still contains. Chunked to stay under the SQL variable cap. */
    fun idsInAlbum(albumKey: String, hiddenFolders: Set<String>, ids: Collection<Long>): Set<Long> {
        if (ids.isEmpty()) return emptySet()
        val base = albumSelection(albumKey, hiddenFolders) ?: return emptySet()
        return idsMatching(base, ids)
    }

    fun allIdsInAlbum(albumKey: String, hiddenFolders: Set<String>): List<Long> {
        val base = albumSelection(albumKey, hiddenFolders) ?: return emptyList()
        val idColumn = MediaStore.Files.FileColumns._ID
        val cursor = queryCursor(base, sort = null, limit = null, offset = null, projection = ID_PROJECTION)
            ?: return emptyList()
        val ids = ArrayList<Long>(cursor.count.coerceAtLeast(0))
        cursor.use { rows ->
            val column = rows.getColumnIndexOrThrow(idColumn)
            while (rows.moveToNext()) ids += rows.getLong(column)
        }
        return ids
    }

    /** Ids from [ids] that still exist with the requested trash flag. */
    fun idsPresent(ids: Collection<Long>, trashed: Boolean): Set<Long> {
        if (ids.isEmpty()) return emptySet()
        val trash = if (trashed) {
            "${MediaStore.MediaColumns.IS_TRASHED} != 0"
        } else {
            "${MediaStore.MediaColumns.IS_TRASHED} = 0"
        }
        val base = SqlSelection(
            "${mediaTypeClause()} AND $trash",
            mediaTypeArgs(),
        )
        return idsMatching(base, ids)
    }

    private fun idsMatching(base: SqlSelection, ids: Collection<Long>): Set<Long> {
        val found = HashSet<Long>()
        val idColumn = MediaStore.Files.FileColumns._ID
        for (chunk in ids.distinct().chunked(400)) {
            val selection = SqlSelection(
                "(${base.clause}) AND $idColumn IN (${chunk.joinToString(",") { "?" }})",
                base.args + chunk.map { it.toString() },
            )
            val cursor = queryCursor(selection, sort = null, limit = null, offset = null, projection = ID_PROJECTION)
                ?: continue
            cursor.use { rows ->
                val column = rows.getColumnIndexOrThrow(idColumn)
                while (rows.moveToNext()) found += rows.getLong(column)
            }
        }
        return found
    }

    private fun albumSelection(albumKey: String, hiddenFolders: Set<String>): SqlSelection? =
        AlbumQueries.pageSelection(
            key = albumKey,
            hiddenFolders = hiddenFolders,
            imageType = MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            videoType = MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
            dataColumn = MediaStore.MediaColumns.DATA,
            mediaTypeColumn = MediaStore.Files.FileColumns.MEDIA_TYPE,
            favoriteColumn = MediaStore.MediaColumns.IS_FAVORITE,
            trashedColumn = MediaStore.MediaColumns.IS_TRASHED,
        )

    private fun loadAlbum(
        albumKey: String,
        hiddenFolders: Set<String>,
        limit: Int?,
        offset: Int?,
        sort: SearchSort,
        randomSeed: Long = 0L,
    ): List<MediaItem> {
        val selection = albumSelection(albumKey, hiddenFolders) ?: return emptyList()
        if (sort == SearchSort.Random) {
            val all = readRows(selection, sort = null, limit = null, offset = null)
                .map { it.toMediaItem() }
                .sortedWith(compareBy<MediaItem> { splitMix64(it.id xor randomSeed).toULong() }.thenBy { it.id })
            if (limit == null) return all
            val start = (offset ?: 0).coerceAtLeast(0).coerceAtMost(all.size)
            val end = (start + limit.coerceAtLeast(0)).coerceAtMost(all.size)
            return all.subList(start, end)
        }
        return readRows(selection, mediaStoreOrder(sort), limit, offset).map { it.toMediaItem() }
    }

    private fun mediaStoreOrder(sort: SearchSort): String {
        val taken = MediaStore.MediaColumns.DATE_TAKEN
        val modified = MediaStore.MediaColumns.DATE_MODIFIED
        val width = MediaStore.MediaColumns.WIDTH
        val height = MediaStore.MediaColumns.HEIGHT
        val id = MediaStore.Files.FileColumns._ID
        val capture = "CASE WHEN $taken > 0 THEN $taken ELSE $modified * 1000 END"
        val pixels = "(COALESCE($width, 0) * COALESCE($height, 0))"
        return when (sort) {
            SearchSort.Oldest -> "$capture ASC, $id ASC"
            SearchSort.Name -> "${MediaStore.MediaColumns.DISPLAY_NAME} COLLATE NOCASE ASC, $id ASC"
            SearchSort.NameDesc -> "${MediaStore.MediaColumns.DISPLAY_NAME} COLLATE NOCASE DESC, $id DESC"
            SearchSort.Size -> "${MediaStore.MediaColumns.SIZE} DESC, $id DESC"
            SearchSort.SizeAsc -> "${MediaStore.MediaColumns.SIZE} ASC, $id ASC"
            SearchSort.Dimensions -> "$pixels DESC, $id DESC"
            SearchSort.DimensionsAsc -> "$pixels ASC, $id ASC"
            SearchSort.Newest,
            SearchSort.TagCount,
            SearchSort.TagCountAsc,
            SearchSort.Rating,
            SearchSort.RatingAsc,
            SearchSort.Random,
            -> "$capture DESC, $id DESC"
        }
    }

    private fun readRows(selection: SqlSelection, sort: String?, limit: Int?, offset: Int?): List<ScannedMedia> {
        val cursor = queryCursor(selection, sort, limit, offset) ?: return emptyList()
        cursor.use { rows ->
            val columns = Columns(rows)
            val items = ArrayList<ScannedMedia>(rows.count.coerceAtLeast(0))
            while (rows.moveToNext()) {
                columns.read(rows)?.let { items += it }
            }
            return items
        }
    }

    private fun queryCursor(
        selection: SqlSelection,
        sort: String?,
        limit: Int?,
        offset: Int?,
        projection: Array<String> = PROJECTION,
    ): Cursor? {
        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection.clause)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selection.args.toTypedArray())
            if (sort != null) putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sort)
            if (limit != null) putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            if (offset != null) putInt(ContentResolver.QUERY_ARG_OFFSET, offset)
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
        }
        return resolver.query(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            projection,
            queryArgs,
            null,
        )
    }

    private fun librarySelection(hiddenFolders: Set<String>): SqlSelection {
        val scan = FolderRules.libraryScanSelection(
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.IS_TRASHED,
            hiddenFolders,
        )
        return SqlSelection(
            "${mediaTypeClause()} AND ${scan.clause}",
            mediaTypeArgs() + scan.args,
        )
    }

    private fun mediaTypeClause(): String =
        "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?)"

    private fun mediaTypeArgs(): List<String> = listOf(
        MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
        MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
    )

    private fun ScannedMedia.toMediaItem(): MediaItem = MediaItem(
        id = id,
        path = path,
        displayName = displayName,
        mimeType = mimeType,
        dateTakenMillis = dateTakenMillis,
        dateModifiedMillis = dateModifiedMillis,
        durationMillis = durationMillis,
        isFavorite = isFavorite,
        isTrashed = isTrashed,
        contentUri = contentUri(id),
        sizeBytes = sizeBytes,
        width = width,
        height = height,
    )

    private inner class Columns(cursor: Cursor) {
        val id = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
        val data = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
        val name = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
        val mime = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
        val taken = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
        val modified = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
        val duration = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
        val favorite = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_FAVORITE)
        val trashed = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_TRASHED)
        val size = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
        val width = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
        val height = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)

        fun read(rows: Cursor): ScannedMedia? {
            val path = rows.optionalString(data) ?: return null
            val mimeType = rows.optionalString(mime) ?: return null
            if (!mimeType.startsWith("image/") && !mimeType.startsWith("video/")) return null
            val modifiedSeconds = rows.optionalLong(modified)
            return ScannedMedia(
                id = rows.getLong(id),
                path = path,
                displayName = rows.optionalString(name).orEmpty().ifBlank { path.substringAfterLast('/') },
                mimeType = mimeType,
                sizeBytes = rows.optionalLong(size),
                width = rows.optionalInt(width),
                height = rows.optionalInt(height),
                dateTakenMillis = rows.optionalLong(taken),
                dateModifiedMillis = modifiedSeconds * 1000L,
                durationMillis = rows.optionalLong(duration),
                isFavorite = rows.optionalInt(favorite) == 1,
                isTrashed = rows.optionalInt(trashed) == 1,
            )
        }
    }

    /** Keeps only the newest cover plus a count and size. */
    private class CoverAcc {
        var count: Int = 0
        var size: Long = 0L
        var cover: MediaItem? = null

        fun accept(item: ScannedMedia) {
            count += 1
            size += item.sizeBytes
            val current = cover
            if (current == null || newer(item, current)) {
                cover = MediaItem(
                    id = item.id,
                    path = item.path,
                    displayName = item.displayName,
                    mimeType = item.mimeType,
                    dateTakenMillis = item.dateTakenMillis,
                    dateModifiedMillis = item.dateModifiedMillis,
                    durationMillis = item.durationMillis,
                    isFavorite = item.isFavorite,
                    isTrashed = item.isTrashed,
                    contentUri = contentUri(item.id),
                    sizeBytes = item.sizeBytes,
                    width = item.width,
                    height = item.height,
                )
            }
        }

        private fun newer(item: ScannedMedia, current: MediaItem): Boolean {
            val time = if (item.dateTakenMillis > 0L) item.dateTakenMillis else item.dateModifiedMillis
            val currentTime = current.sortTimeMillis()
            if (time != currentTime) return time > currentTime
            return item.id > current.id
        }
    }

    private fun Cursor.optionalString(index: Int): String? = if (isNull(index)) null else getString(index)

    private fun Cursor.optionalLong(index: Int): Long = if (isNull(index)) 0L else getLong(index)

    private fun Cursor.optionalInt(index: Int): Int = if (isNull(index)) 0 else getInt(index)

    private companion object {
        const val UNKNOWN_UNTAGGED = -1

        val ID_PROJECTION = arrayOf(MediaStore.Files.FileColumns._ID)
        val TIME_PROJECTION = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val PROJECTION = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.IS_FAVORITE,
            MediaStore.MediaColumns.IS_TRASHED,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
        )

        fun contentUri(id: Long): String = MediaUris.file(id)
    }
}
