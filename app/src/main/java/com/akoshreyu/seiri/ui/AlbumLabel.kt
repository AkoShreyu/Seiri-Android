package com.akoshreyu.seiri.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.akoshreyu.seiri.R
import com.akoshreyu.seiri.data.AlbumTitle

@Composable
fun AlbumTitle.text(): String = when (this) {
    AlbumTitle.All -> stringResource(R.string.shortcut_all)
    AlbumTitle.Favorites -> stringResource(R.string.shortcut_favorites)
    AlbumTitle.Trash -> stringResource(R.string.shortcut_trash)
    is AlbumTitle.Folder -> name
}
