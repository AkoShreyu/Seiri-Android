/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert

data class ItemFingerprint(
    val id: Long,
    val path: String,
    @ColumnInfo(name = "date_modified") val dateModified: Long,
    val size: Long,
    @ColumnInfo(name = "sidecar_path") val sidecarPath: String?,
    @ColumnInfo(name = "sidecar_mtime") val sidecarMtime: Long,
    @ColumnInfo(name = "sidecar_size") val sidecarSize: Long,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
    @ColumnInfo(name = "is_trashed") val isTrashed: Boolean,
    val width: Int,
    val height: Int,
    val mime: String,
    val name: String,
    val duration: Long,
    @ColumnInfo(name = "date_taken") val dateTaken: Long,
)

data class TagKey(
    val id: Long,
    val name: String,
    val category: String,
)

data class TagHit(
    val name: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    val category: String,
    @ColumnInfo(name = "usage_count") val usageCount: Int,
)

@Dao
interface LibraryDao {
    @Query(
        """
        SELECT id, path, date_modified, size, sidecar_path, sidecar_mtime, sidecar_size,
               is_favorite, is_trashed, width, height, mime, name, duration, date_taken
        FROM items
        """,
    )
    suspend fun fingerprints(): List<ItemFingerprint>

    @Query("SELECT * FROM items")
    suspend fun allItems(): List<ItemEntity>

    @Query("SELECT * FROM folders")
    suspend fun allFolders(): List<FolderEntity>

    @Query("SELECT id, name, category FROM tags")
    suspend fun tagKeys(): List<TagKey>

    @Query("SELECT id FROM tags WHERE name = :name AND category = :category LIMIT 1")
    suspend fun findTag(name: String, category: String): Long?

    @Insert
    suspend fun insertTag(tag: TagEntity): Long

    @Insert
    suspend fun insertFolder(folder: FolderEntity): Long

    @Update
    suspend fun updateFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id NOT IN (:ids)")
    suspend fun deleteFoldersExcept(ids: List<Long>)

    @Query("DELETE FROM folders")
    suspend fun deleteAllFolders()

    @Upsert
    suspend fun upsertItems(items: List<ItemEntity>)

    @Query("DELETE FROM items WHERE id IN (:ids)")
    suspend fun deleteItems(ids: List<Long>)

    @Query("DELETE FROM item_tags WHERE item_id IN (:ids)")
    suspend fun deleteItemTags(ids: List<Long>)

    @Insert
    suspend fun insertItemTags(links: List<ItemTagEntity>)

    @Query(
        """
        UPDATE items SET
            name = :name,
            mime = :mime,
            type = :type,
            width = :width,
            height = :height,
            date_taken = :dateTaken,
            duration = :duration,
            is_favorite = :favorite,
            is_trashed = :trashed
        WHERE id = :id
        """,
    )
    suspend fun updateMeta(
        id: Long,
        name: String,
        mime: String,
        type: String,
        width: Int,
        height: Int,
        dateTaken: Long,
        duration: Long,
        favorite: Boolean,
        trashed: Boolean,
    )

    @Query(
        """
        UPDATE tags SET usage_count = (
            SELECT COUNT(*) FROM item_tags WHERE item_tags.tag_id = tags.id
        )
        """,
    )
    suspend fun recomputeUsage()

    @Query("DELETE FROM tags WHERE usage_count = 0")
    suspend fun deleteUnusedTags()

    @Query(
        """
        SELECT items.id FROM items
        JOIN item_tags ON item_tags.item_id = items.id
        JOIN tags ON tags.id = item_tags.tag_id
        WHERE tags.name = :name AND tags.category = :category
        """,
    )
    suspend fun itemIdsWithTag(name: String, category: String): List<Long>

    @Query(
        """
        SELECT tags.name AS name,
               tags.display_name AS display_name,
               tags.category AS category,
               tags.usage_count AS usage_count
        FROM tags_fts
        JOIN tags ON tags.id = tags_fts.rowid
        WHERE tags_fts MATCH :match
        ORDER BY tags.usage_count DESC, tags.name ASC
        LIMIT :limit
        """,
    )
    suspend fun suggest(match: String, limit: Int): List<TagHit>

    @Query("SELECT COUNT(*) FROM items")
    suspend fun itemCount(): Int

    @Query("SELECT COUNT(*) FROM tags")
    suspend fun tagCount(): Int
}
