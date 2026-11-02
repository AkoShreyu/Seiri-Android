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
import android.os.Bundle
import android.provider.MediaStore

class MediaStoreReader(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    fun query(hiddenFolders: Set<String>): List<ScannedMedia> {
        val visibility = FolderRules.visibilitySelection(MediaStore.MediaColumns.DATA, hiddenFolders)
        val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?) AND ${visibility.clause}"
        val selectionArgs = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
        ) + visibility.args.toTypedArray()
        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
        }
        val cursor = resolver.query(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            PROJECTION,
            queryArgs,
            null,
        ) ?: return emptyList()
        cursor.use { rows ->
            val idIndex = rows.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val dataIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
            val nameIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val takenIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
            val modifiedIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val durationIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
            val favoriteIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_FAVORITE)
            val trashedIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_TRASHED)
            val sizeIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val widthIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
            val heightIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
            val items = ArrayList<ScannedMedia>(rows.count.coerceAtLeast(0))
            while (rows.moveToNext()) {
                val path = rows.optionalString(dataIndex) ?: continue
                if (!FolderRules.isPathVisible(path, hiddenFolders)) continue
                val mime = rows.optionalString(mimeIndex) ?: continue
                if (!mime.startsWith("image/") && !mime.startsWith("video/")) continue
                val id = rows.getLong(idIndex)
                val displayName = rows.optionalString(nameIndex).orEmpty().ifBlank { path.substringAfterLast('/') }
                val modifiedSeconds = rows.optionalLong(modifiedIndex)
                items += ScannedMedia(
                    id = id,
                    path = path,
                    displayName = displayName,
                    mimeType = mime,
                    sizeBytes = rows.optionalLong(sizeIndex),
                    width = rows.optionalInt(widthIndex),
                    height = rows.optionalInt(heightIndex),
                    dateTakenMillis = rows.optionalLong(takenIndex),
                    dateModifiedMillis = modifiedSeconds * 1000L,
                    durationMillis = rows.optionalLong(durationIndex),
                    isFavorite = rows.optionalInt(favoriteIndex) == 1,
                    isTrashed = rows.optionalInt(trashedIndex) == 1,
                )
            }
            return items
        }
    }

    private fun android.database.Cursor.optionalString(index: Int): String? =
        if (isNull(index)) null else getString(index)

    private fun android.database.Cursor.optionalLong(index: Int): Long =
        if (isNull(index)) 0L else getLong(index)

    private fun android.database.Cursor.optionalInt(index: Int): Int =
        if (isNull(index)) 0 else getInt(index)

    private companion object {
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
    }
}
