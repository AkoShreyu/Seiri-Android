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
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.FtsOptions

@Entity(
    tableName = "folders",
    indices = [Index(value = ["path"], unique = true)],
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val path: String,
    val name: String,
    val hidden: Boolean,
    val pinned: Boolean,
    @ColumnInfo(name = "pin_order") val pinOrder: Int,
    @ColumnInfo(name = "backdrop_item_id") val backdropItemId: Long?,
    val columns: Int?,
    @ColumnInfo(name = "item_count") val itemCount: Int,
    @ColumnInfo(name = "total_size") val totalSize: Long,
    @ColumnInfo(name = "newest_item_id") val newestItemId: Long?,
)

@Entity(
    tableName = "items",
    indices = [
        Index(value = ["folder_id"]),
        Index(value = ["path"]),
    ],
)
data class ItemEntity(
    @PrimaryKey val id: Long,
    val path: String,
    @ColumnInfo(name = "folder_id") val folderId: Long,
    val name: String,
    val mime: String,
    val type: String,
    val size: Long,
    val width: Int,
    val height: Int,
    @ColumnInfo(name = "date_taken") val dateTaken: Long,
    @ColumnInfo(name = "date_modified") val dateModified: Long,
    val duration: Long,
    @ColumnInfo(name = "sidecar_path") val sidecarPath: String?,
    @ColumnInfo(name = "sidecar_mtime") val sidecarMtime: Long,
    @ColumnInfo(name = "sidecar_size") val sidecarSize: Long,
    val rating: String?,
    @ColumnInfo(name = "tag_count") val tagCount: Int,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
    @ColumnInfo(name = "is_trashed") val isTrashed: Boolean,
)

@Entity(
    tableName = "tags",
    indices = [
        Index(value = ["name", "category"], unique = true),
        Index(value = ["usage_count"]),
    ],
)
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    val category: String,
    @ColumnInfo(name = "usage_count") val usageCount: Int,
)

@Entity(
    tableName = "reference_tags",
    primaryKeys = ["name", "category"],
    indices = [Index(value = ["category", "post_count"])],
)
data class ReferenceTagEntity(
    val name: String,
    val category: String,
    @ColumnInfo(name = "post_count") val postCount: Int,
)

@Entity(
    tableName = "item_tags",
    primaryKeys = ["item_id", "tag_id"],
    indices = [Index(value = ["tag_id"])],
)
data class ItemTagEntity(
    @ColumnInfo(name = "item_id") val itemId: Long,
    @ColumnInfo(name = "tag_id") val tagId: Long,
)

@Fts4(
    contentEntity = TagEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
    prefix = [2, 3, 4],
)
@Entity(tableName = "tags_fts")
data class TagFtsEntity(
    val name: String,
    @ColumnInfo(name = "display_name") val displayName: String,
)
