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
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight

/** System back leaves selection before it pops the screen. */
@Composable
fun ClearSelectionOnBack(active: Boolean, onClear: () -> Unit) {
    BackHandler(enabled = active, onBack = onClear)
}

/** Count, select-all-untagged, clear, and the file actions in a single compact bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionBar(
    count: Int,
    onClear: () -> Unit,
    onSelectUntagged: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectAll: (() -> Unit)? = null,
    onFavourite: () -> Unit = {},
    onRename: (() -> Unit)? = null,
    onMove: () -> Unit = {},
    onCopy: () -> Unit = {},
    onTrash: () -> Unit = {},
    onDelete: () -> Unit = {},
    onShare: () -> Unit = {},
    inTrash: Boolean = false,
    onSetBackdrop: (() -> Unit)? = null,
    onTagOnPc: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = pluralStringResource(R.plurals.selection_count, count, count),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        },
        navigationIcon = {
            IconButton(onClick = onClear) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.selection_clear))
            }
        },
        actions = {
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share))
            }
            IconButton(onClick = onFavourite) {
                Icon(Icons.Filled.Favorite, contentDescription = stringResource(R.string.action_favourite))
            }
            if (inTrash) {
                IconButton(onClick = onTrash) {
                    Icon(Icons.Filled.RestoreFromTrash, contentDescription = stringResource(R.string.action_restore))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = stringResource(R.string.action_delete))
                }
            } else {
                IconButton(onClick = onTrash) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_trash))
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (onSelectAll != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.selection_all)) },
                            onClick = {
                                menuOpen = false
                                onSelectAll()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.selection_untagged)) },
                        onClick = {
                            menuOpen = false
                            onSelectUntagged()
                        },
                    )
                    if (onTagOnPc != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_tag_on_pc)) },
                            leadingIcon = { Icon(Icons.Outlined.Computer, null) },
                            onClick = {
                                menuOpen = false
                                onTagOnPc()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_move)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null) },
                        onClick = {
                            menuOpen = false
                            onMove()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_copy)) },
                        leadingIcon = { Icon(Icons.Filled.FileCopy, null) },
                        onClick = {
                            menuOpen = false
                            onCopy()
                        },
                    )
                    if (onRename != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_rename)) },
                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) },
                            onClick = {
                                menuOpen = false
                                onRename()
                            },
                        )
                    }
                    if (onSetBackdrop != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_backdrop)) },
                            leadingIcon = { Icon(Icons.Filled.Wallpaper, null) },
                            onClick = {
                                menuOpen = false
                                onSetBackdrop()
                            },
                        )
                    }
                }
            }
        },
    )
}

/** Home album selection: move, copy, rename, trash, pin, and hide in a single compact bar. */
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
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = pluralStringResource(R.plurals.selection_count, count, count),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        },
        navigationIcon = {
            IconButton(onClick = onClear) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.selection_clear))
            }
        },
        actions = {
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
        },
    )
}
