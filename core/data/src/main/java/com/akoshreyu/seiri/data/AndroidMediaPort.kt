/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Bundle
import android.provider.MediaStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** MediaStore requests. Call from a background dispatcher; [scan] waits for the scanner. */
class AndroidMediaPort(context: Context) : MediaPort {
    private val resolver = context.applicationContext.contentResolver
    private val appContext = context.applicationContext

    override fun tryRename(id: Long, displayName: String): StoredFile? {
        val uri = uri(id)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
        }
        val updated = try {
            resolver.update(uri, values, null, null)
        } catch (_: Exception) {
            return null
        }
        if (updated <= 0) return null
        return snapshot(id)
    }

    override fun tryMove(id: Long, displayName: String, relativePath: String): StoredFile? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
        }
        val updated = try {
            resolver.update(uri(id), values, null, null)
        } catch (_: Exception) {
            return null
        }
        if (updated <= 0) return null
        return snapshot(id)
    }

    override fun scan(path: String): StoredFile? {
        val latch = CountDownLatch(1)
        var scannedId: Long? = null
        MediaScannerConnection.scanFile(appContext, arrayOf(path), null) { _, uri ->
            scannedId = uri?.lastPathSegment?.toLongOrNull()
            latch.countDown()
        }
        if (!latch.await(SCAN_SECONDS, TimeUnit.SECONDS)) return null
        val id = scannedId ?: return null
        return snapshot(id)
    }

    override fun snapshot(id: Long): StoredFile? {
        val args = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
        }
        val cursor = try {
            resolver.query(uri(id), PROJECTION, args, null)
        } catch (_: Exception) {
            null
        } ?: return null
        cursor.use { rows ->
            if (!rows.moveToFirst()) return null
            val path = rows.getString(0) ?: return null
            val name = rows.getString(1) ?: path.substringAfterLast('/')
            return StoredFile(
                id = id,
                path = path,
                name = name,
                favorite = rows.getInt(2) != 0,
                trashed = rows.getInt(3) != 0,
                mime = rows.getString(4).orEmpty(),
            )
        }
    }

    override fun favorite(items: List<MediaRef>, favorite: Boolean): MediaStep = request(items) {
        MediaStore.createFavoriteRequest(resolver, it, favorite).intentSender
    }

    override fun trash(items: List<MediaRef>, trash: Boolean): MediaStep = request(items) {
        MediaStore.createTrashRequest(resolver, it, trash).intentSender
    }

    override fun delete(items: List<MediaRef>): MediaStep = request(items) {
        MediaStore.createDeleteRequest(resolver, it).intentSender
    }

    private fun request(items: List<MediaRef>, build: (List<android.net.Uri>) -> android.content.IntentSender): MediaStep {
        if (items.isEmpty()) return MediaStep.Applied(emptyList())
        return try {
            MediaStep.Launch(build(items.map { MediaUris.request(it.id, it.mime) }))
        } catch (error: Exception) {
            MediaStep.Failed(error.message ?: "The media store rejected the request.")
        }
    }

    private fun uri(id: Long) = ContentUris.withAppendedId(
        MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
        id,
    )

    private companion object {
        const val SCAN_SECONDS = 8L
        val PROJECTION = arrayOf(
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.IS_FAVORITE,
            MediaStore.MediaColumns.IS_TRASHED,
            MediaStore.MediaColumns.MIME_TYPE,
        )
    }
}
