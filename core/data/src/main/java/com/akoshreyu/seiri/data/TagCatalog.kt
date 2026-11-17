/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

/** One tag on the Tags tab, with the newest item that still carries it. */
data class TagCatalogEntry(
    val name: String,
    val displayName: String,
    val category: String,
    val count: Int,
    val cover: MediaItem?,
)
