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

@Database(
    entities = [
        ItemEntity::class,
        FolderEntity::class,
        TagEntity::class,
        ItemTagEntity::class,
        TagFtsEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class SeiriDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao

    companion object {
        fun create(context: Context): SeiriDatabase =
            Room.databaseBuilder(context.applicationContext, SeiriDatabase::class.java, "seiri-index.db")
                .build()
    }
}
