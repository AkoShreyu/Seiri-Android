/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ItemEntity::class,
        FolderEntity::class,
        TagEntity::class,
        ReferenceTagEntity::class,
        ItemTagEntity::class,
        TagFtsEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class SeiriDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reference_tags` (
                        `name` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `post_count` INTEGER NOT NULL,
                        PRIMARY KEY(`name`, `category`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reference_tags_category_post_count` ON `reference_tags` (`category`, `post_count`)",
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tags_usage_count` ON `tags` (`usage_count`)")
            }
        }

        fun create(context: Context): SeiriDatabase =
            Room.databaseBuilder(context.applicationContext, SeiriDatabase::class.java, "seiri-index.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
