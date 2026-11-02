/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.akoshreyu.seiri.data.AlbumTitle

@Composable
fun AlbumTitle.text(): String = when (this) {
    AlbumTitle.All -> stringResource(R.string.shortcut_all)
    AlbumTitle.Favorites -> stringResource(R.string.shortcut_favorites)
    AlbumTitle.Trash -> stringResource(R.string.shortcut_trash)
    is AlbumTitle.Folder -> name
}
