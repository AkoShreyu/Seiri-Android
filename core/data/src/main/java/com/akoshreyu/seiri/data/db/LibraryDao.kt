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
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery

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

    @Query("SELECT * FROM folders")
    suspend fun allFolders(): List<FolderEntity>

    @Query("SELECT id, name, category FROM tags")
    suspend fun tagKeys(): List<TagKey>

    @Query("SELECT id FROM tags WHERE name = :name AND category = :category LIMIT 1")
    suspend fun findTag(name: String, category: String): Long?

    @Insert
    suspend fun insertTag(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTagsIgnore(tags: List<TagEntity>): List<Long>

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

    @Query("SELECT tag_id FROM item_tags WHERE item_id = :itemId")
    suspend fun itemTagIds(itemId: Long): List<Long>

    @Query("DELETE FROM item_tags WHERE item_id = :itemId AND tag_id IN (:tagIds)")
    suspend fun deleteItemTagLinks(itemId: Long, tagIds: List<Long>)

    @Query("UPDATE tags SET usage_count = usage_count + :delta WHERE id IN (:ids)")
    suspend fun adjustUsage(ids: List<Long>, delta: Int)

    @Query("DELETE FROM tags WHERE id IN (:ids) AND usage_count <= 0")
    suspend fun deleteTagsIfUnused(ids: List<Long>)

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

    @Query("SELECT COUNT(*) FROM items")
    suspend fun itemCount(): Int

    @Query("SELECT COUNT(*) FROM tags")
    suspend fun tagCount(): Int

    /**
     * Every tag still in use, ordered by usage descending then name.
     * Reads strictly from `tags` so large libraries do not execute per-tag subqueries.
     */
    @Query(
        """
        SELECT tags.id AS id,
               tags.name AS name,
               tags.display_name AS display_name,
               tags.category AS category,
               tags.usage_count AS usage_count,
               NULL AS cover_item_id
        FROM tags
        WHERE tags.usage_count > 0
        ORDER BY tags.usage_count DESC, tags.name ASC
        """,
    )
    suspend fun tagCatalog(): List<TagCatalogRow>

    @Query("SELECT * FROM items WHERE id IN (:ids)")
    suspend fun itemsByIds(ids: List<Long>): List<ItemEntity>

    @Query(
        """
        UPDATE folders SET
            item_count = (
                SELECT COUNT(*) FROM items
                WHERE items.folder_id = folders.id AND items.is_trashed = 0
            ),
            total_size = (
                SELECT COALESCE(SUM(items.size), 0) FROM items
                WHERE items.folder_id = folders.id AND items.is_trashed = 0
            ),
            newest_item_id = (
                SELECT items.id FROM items
                WHERE items.folder_id = folders.id AND items.is_trashed = 0
                ORDER BY CASE WHEN items.date_taken > 0 THEN items.date_taken ELSE items.date_modified END DESC,
                         items.id DESC
                LIMIT 1
            )
        """,
    )
    suspend fun refreshFolderStats(): Int

    @Query(
        """
        SELECT id, tag_count, CASE WHEN sidecar_path IS NULL THEN 0 ELSE 1 END AS has_sidecar
        FROM items
        """,
    )
    suspend fun storedBadges(): List<StoredBadge>

    @Query(
        """
        SELECT folders.path AS path, COUNT(items.id) AS count
        FROM folders
        LEFT JOIN items ON items.folder_id = folders.id
            AND items.sidecar_path IS NULL
            AND items.is_trashed = 0
        GROUP BY folders.path
        """,
    )
    suspend fun untaggedByFolder(): List<FolderCount>

    @Query("DELETE FROM item_tags WHERE item_id IN (SELECT id FROM items WHERE path LIKE :like ESCAPE '\\')")
    suspend fun deleteTagsUnder(like: String)

    @Query("DELETE FROM items WHERE path LIKE :like ESCAPE '\\'")
    suspend fun deleteItemsUnder(like: String)

    @Query("DELETE FROM folders WHERE path = :path OR path LIKE :like ESCAPE '\\'")
    suspend fun deleteFoldersUnder(path: String, like: String)

    @Query("SELECT * FROM items WHERE path LIKE :like ESCAPE '\\'")
    suspend fun itemsUnder(like: String): List<ItemEntity>

    /** Another row whose stored stamp is this sidecar. Trashed files keep that stamp. */
    @Query(
        """
        SELECT * FROM items
        WHERE id != :exceptId
          AND sidecar_path IS NOT NULL
          AND (sidecar_path = :sidecarPath OR sidecar_path = :absolutePath)
        LIMIT 1
        """,
    )
    suspend fun otherSharingSidecar(exceptId: Long, sidecarPath: String, absolutePath: String): ItemEntity?

    @Query(
        """
        SELECT id FROM items
        WHERE is_trashed = 0
          AND path LIKE :like ESCAPE '\'
          AND path NOT LIKE :nested ESCAPE '\'
        """,
    )
    suspend fun directItemIds(like: String, nested: String): List<Long>

    @Query(
        """
        SELECT folders.path FROM items
        INNER JOIN folders ON folders.id = items.folder_id
        WHERE items.id IN (:ids)
        """,
    )
    suspend fun folderPathsForItems(ids: List<Long>): List<String>

    @Query("SELECT * FROM folders WHERE path = :path OR path LIKE :like ESCAPE '\\'")
    suspend fun foldersUnder(path: String, like: String): List<FolderEntity>

    @Query(
        """
        SELECT sidecar_path, sidecar_mtime, sidecar_size
        FROM items WHERE id = :id
        """,
    )
    suspend fun sidecarStamp(id: Long): IndexedSidecar?

    @Query(
        """
        UPDATE items SET
            sidecar_path = :sidecarPath,
            sidecar_mtime = :sidecarMtime,
            sidecar_size = :sidecarSize,
            rating = :rating,
            tag_count = :tagCount
        WHERE id = :id
        """,
    )
    suspend fun updateSidecar(
        id: Long,
        sidecarPath: String?,
        sidecarMtime: Long,
        sidecarSize: Long,
        rating: String?,
        tagCount: Int,
    )

    @Query(
        """
        SELECT name, category, usage_count
        FROM tags
        WHERE category = :category AND usage_count > 0
          AND (
            name LIKE :prefixLike ESCAPE '\'
            OR name LIKE :wordLike ESCAPE '\'
          )
        ORDER BY CASE WHEN name LIKE :prefixLike ESCAPE '\' THEN 0 ELSE 1 END ASC,
                 usage_count DESC,
                 name ASC
        LIMIT :limit
        """,
    )
    suspend fun tagsWithPrefix(
        category: String,
        prefixLike: String,
        wordLike: String,
        limit: Int,
    ): List<TagSuggestion>

    @Query("SELECT COUNT(*) FROM reference_tags")
    suspend fun referenceTagCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReferenceTags(rows: List<ReferenceTagEntity>)

    @Query(
        """
        SELECT name, category, post_count AS usage_count
        FROM reference_tags
        WHERE category = :category
          AND (
            name LIKE :prefixLike ESCAPE '\'
            OR name LIKE :wordLike ESCAPE '\'
          )
        ORDER BY CASE WHEN name LIKE :prefixLike ESCAPE '\' THEN 0 ELSE 1 END ASC,
                 post_count DESC,
                 name ASC
        LIMIT :limit
        """,
    )
    suspend fun referenceTagsMatching(
        category: String,
        prefixLike: String,
        wordLike: String,
        limit: Int,
    ): List<TagSuggestion>

    @Query(
        """
        SELECT name, category, usage_count
        FROM tags
        WHERE (:category = '' OR category = :category)
          AND (
            :prefix = ''
            OR name LIKE :prefixLike ESCAPE '\'
            OR name LIKE :wordLike ESCAPE '\'
          )
        ORDER BY usage_count DESC, name ASC
        LIMIT :limit
        """,
    )
    suspend fun searchTagSuggestions(
        category: String,
        prefix: String,
        prefixLike: String,
        wordLike: String,
        limit: Int,
    ): List<TagSuggestion>

    @Query(
        """
        SELECT tags.name AS name, tags.category AS category, CAST(COUNT(items.id) AS INTEGER) AS usage_count
        FROM tags
        INNER JOIN item_tags ON item_tags.tag_id = tags.id
        INNER JOIN items ON items.id = item_tags.item_id
        WHERE (:category = '' OR tags.category = :category)
          AND (
            :prefix = ''
            OR tags.name LIKE :prefixLike ESCAPE '\'
            OR tags.name LIKE :wordLike ESCAPE '\'
          )
          AND (
            (:mode = 'favorites' AND items.is_trashed = 0 AND items.is_favorite = 1)
            OR (:mode = 'trash' AND items.is_trashed = 1)
            OR (:mode = 'folder' AND items.is_trashed = 0 AND items.folder_id = :folderId)
          )
        GROUP BY tags.id
        ORDER BY usage_count DESC, tags.name ASC
        LIMIT :limit
        """,
    )
    suspend fun searchTagSuggestionsInScope(
        category: String,
        prefix: String,
        prefixLike: String,
        wordLike: String,
        mode: String,
        folderId: Long,
        limit: Int,
    ): List<TagSuggestion>

    @Query("SELECT id FROM folders WHERE path = :path LIMIT 1")
    suspend fun folderId(path: String): Long?

    @Query("SELECT * FROM folders WHERE path = :path LIMIT 1")
    suspend fun folderByPath(path: String): FolderEntity?

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun item(id: Long): ItemEntity?

    @Query(
        """
        UPDATE items SET
            path = :path,
            name = :name,
            sidecar_path = :sidecarPath,
            sidecar_mtime = :sidecarMtime,
            sidecar_size = :sidecarSize
        WHERE id = :id
        """,
    )
    suspend fun updatePlaced(
        id: Long,
        path: String,
        name: String,
        sidecarPath: String?,
        sidecarMtime: Long,
        sidecarSize: Long,
    )

    @Query(
        """
        UPDATE items SET
            path = :path,
            name = :name,
            folder_id = :folderId,
            sidecar_path = :sidecarPath,
            sidecar_mtime = :sidecarMtime,
            sidecar_size = :sidecarSize
        WHERE id = :id
        """,
    )
    suspend fun updateMoved(
        id: Long,
        path: String,
        name: String,
        folderId: Long,
        sidecarPath: String?,
        sidecarMtime: Long,
        sidecarSize: Long,
    )

    @Query("UPDATE items SET is_favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE items SET path = :path, name = :name, is_trashed = :trashed WHERE id = :id")
    suspend fun setTrashed(id: Long, path: String, name: String, trashed: Boolean)

    @Query("UPDATE items SET sidecar_path = :sidecarPath WHERE id = :id")
    suspend fun setSidecarPath(id: Long, sidecarPath: String?)

    /** Trash move. Keeps the original folder, sidecar stamp, and tags. */
    @Query(
        """
        UPDATE items SET
            path = :path,
            name = :name,
            is_trashed = 1,
            is_favorite = :favorite,
            size = :size,
            width = :width,
            height = :height,
            mime = :mime,
            type = :type,
            date_taken = :dateTaken,
            date_modified = :dateModified,
            duration = :duration
        WHERE id = :id
        """,
    )
    suspend fun updateTrashPlacement(
        id: Long,
        path: String,
        name: String,
        favorite: Boolean,
        size: Long,
        width: Int,
        height: Int,
        mime: String,
        type: String,
        dateTaken: Long,
        dateModified: Long,
        duration: Long,
    )

    /** Restore. Folder and path come back; the sidecar stamp is filled in by the caller. */
    @Query(
        """
        UPDATE items SET path = :path, name = :name, is_trashed = 0, folder_id = :folderId
        WHERE id = :id
        """,
    )
    suspend fun restorePlacement(id: Long, path: String, name: String, folderId: Long)

    @Query("UPDATE item_tags SET item_id = :newId WHERE item_id = :oldId")
    suspend fun moveItemTags(oldId: Long, newId: Long)

    @Query(
        """
        SELECT id, tag_count, CASE WHEN sidecar_path IS NULL THEN 0 ELSE 1 END AS has_sidecar
        FROM items WHERE id IN (:ids)
        """,
    )
    suspend fun badgesFor(ids: List<Long>): List<StoredBadge>

    @Query("SELECT mime FROM items WHERE id = :id")
    suspend fun mimeOf(id: Long): String?

    @Query("SELECT name FROM items WHERE is_trashed = 0")
    suspend fun visibleItemNames(): List<String>

    @RawQuery
    suspend fun searchHits(query: SupportSQLiteQuery): List<SearchHit>

    @RawQuery
    suspend fun searchCount(query: SupportSQLiteQuery): CountRow
}

data class SearchHit(
    val id: Long,
    val path: String,
    val name: String,
    val mime: String,
    val type: String,
    val size: Long,
    val width: Int,
    val height: Int,
    @ColumnInfo(name = "date_taken") val dateTaken: Long,
    @ColumnInfo(name = "date_modified") val dateModified: Long,
    val duration: Long,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
    @ColumnInfo(name = "is_trashed") val isTrashed: Boolean,
    @ColumnInfo(name = "sidecar_path") val sidecarPath: String?,
    val rating: String?,
    @ColumnInfo(name = "tag_count") val tagCount: Int,
)

data class CountRow(val count: Long)

data class IndexedSidecar(
    @ColumnInfo(name = "sidecar_path") val sidecarPath: String?,
    @ColumnInfo(name = "sidecar_mtime") val sidecarMtime: Long,
    @ColumnInfo(name = "sidecar_size") val sidecarSize: Long,
)

data class TagSuggestion(
    val name: String,
    val category: String,
    @ColumnInfo(name = "usage_count") val usageCount: Int,
)

data class TagCatalogRow(
    val id: Long,
    val name: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    val category: String,
    @ColumnInfo(name = "usage_count") val usageCount: Int,
    @ColumnInfo(name = "cover_item_id") val coverItemId: Long?,
)

data class StoredBadge(
    val id: Long,
    @ColumnInfo(name = "tag_count") val tagCount: Int,
    @ColumnInfo(name = "has_sidecar") val hasSidecar: Int,
)

data class FolderCount(
    val path: String,
    val count: Int,
)
