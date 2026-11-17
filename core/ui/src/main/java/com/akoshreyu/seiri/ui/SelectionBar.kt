/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

/** System back leaves selection before it pops the screen. */
@Composable
fun ClearSelectionOnBack(active: Boolean, onClear: () -> Unit) {
    BackHandler(enabled = active, onBack = onClear)
}

/** Count, select-all-untagged, clear, and the file actions that exist in this phase. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionBar(
    count: Int,
    onClear: () -> Unit,
    onSelectUntagged: () -> Unit,
    modifier: Modifier = Modifier,
    onFavourite: () -> Unit = {},
    onRename: (() -> Unit)? = null,
    onMove: () -> Unit = {},
    onCopy: () -> Unit = {},
    onTrash: () -> Unit = {},
    onDelete: () -> Unit = {},
    onShare: () -> Unit = {},
    inTrash: Boolean = false,
    onSetBackdrop: (() -> Unit)? = null,
) {
    Column(modifier) {
        TopAppBar(
            title = { Text(pluralStringResource(R.plurals.selection_count, count, count)) },
            navigationIcon = {
                IconButton(onClick = onClear) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.selection_clear))
                }
            },
            actions = {
                TextButton(onClick = onSelectUntagged) {
                    Text(stringResource(R.string.selection_untagged))
                }
            },
        )
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            IconButton(onClick = onFavourite) {
                Icon(Icons.Filled.Favorite, contentDescription = stringResource(R.string.action_favourite))
            }
            if (onRename != null) {
                IconButton(onClick = onRename) {
                    Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = stringResource(R.string.action_rename))
                }
            }
            IconButton(onClick = onMove) {
                Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = stringResource(R.string.action_move))
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Filled.FileCopy, contentDescription = stringResource(R.string.action_copy))
            }
            IconButton(onClick = onTrash) {
                if (inTrash) {
                    Icon(Icons.Filled.RestoreFromTrash, contentDescription = stringResource(R.string.action_restore))
                } else {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_trash))
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.DeleteForever, contentDescription = stringResource(R.string.action_delete))
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share))
            }
            if (onSetBackdrop != null) {
                IconButton(onClick = onSetBackdrop) {
                    Icon(Icons.Filled.Wallpaper, contentDescription = stringResource(R.string.action_backdrop))
                }
            }
        }
    }
}

/** Home album selection: move, copy, rename, trash, pin, and hide. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumSelectionBar(
    count: Int,
    allPinned: Boolean,
    onClear: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onTrash: () -> Unit,
    onPin: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
    onRename: (() -> Unit)? = null,
) {
    Column(modifier) {
        TopAppBar(
            title = { Text(pluralStringResource(R.plurals.selection_count, count, count)) },
            navigationIcon = {
                IconButton(onClick = onClear) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.selection_clear))
                }
            },
        )
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            if (onRename != null) {
                IconButton(onClick = onRename) {
                    Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = stringResource(R.string.action_rename))
                }
            }
            IconButton(onClick = onMove) {
                Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = stringResource(R.string.action_move))
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Filled.FileCopy, contentDescription = stringResource(R.string.action_copy))
            }
            IconButton(onClick = onTrash) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_trash))
            }
            IconButton(onClick = onPin) {
                Icon(
                    Icons.Filled.PushPin,
                    contentDescription = stringResource(if (allPinned) R.string.action_unpin else R.string.action_pin),
                )
            }
            IconButton(onClick = onHide) {
                Icon(Icons.Filled.VisibilityOff, contentDescription = stringResource(R.string.action_hide))
            }
        }
    }
}
