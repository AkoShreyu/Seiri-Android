/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.VolumeMute
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.R as UiR

private fun <T> List<T>.swap(i: Int, j: Int): List<T> {
    if (i !in indices || j !in indices || i == j) return this
    val mutable = toMutableList()
    val temp = mutable[i]
    mutable[i] = mutable[j]
    mutable[j] = temp
    return mutable
}

private fun actionLabel(key: String): String = when (key) {
    "share" -> "Share"
    "favorite" -> "Favorite"
    "delete" -> "Delete"
    "copy" -> "Copy"
    "move" -> "Move"
    "edit" -> "Edit"
    "set_as" -> "Set as"
    "info" -> "Info & Tags"
    "rename" -> "Rename"
    else -> key.replaceFirstChar { it.uppercase() }
}

private fun actionIcon(key: String): ImageVector = when (key) {
    "share" -> Icons.Outlined.Share
    "favorite" -> Icons.Outlined.FavoriteBorder
    "delete" -> Icons.Outlined.Delete
    "copy" -> Icons.Outlined.ContentCopy
    "move" -> Icons.AutoMirrored.Outlined.DriveFileMove
    "edit" -> Icons.Outlined.Edit
    "set_as" -> Icons.Outlined.Wallpaper
    "info" -> Icons.Outlined.Info
    "rename" -> Icons.Outlined.DriveFileRenameOutline
    else -> Icons.Outlined.Info
}

private fun infoSectionLabel(key: String): String = when (key) {
    "info" -> "File Info & Metadata"
    "rating" -> "Rating"
    "characters" -> "Characters"
    "general" -> "General Tags"
    else -> key.replaceFirstChar { it.uppercase() }
}

private fun infoSectionIcon(key: String): ImageVector = when (key) {
    "info" -> Icons.Outlined.Info
    "rating" -> Icons.Outlined.Shield
    "characters" -> Icons.Outlined.Person
    "general" -> Icons.Outlined.Tag
    else -> Icons.Outlined.Info
}

@Composable
fun ViewerSettingsScreen(
    videoMuted: Boolean,
    confirmTrash: Boolean,
    viewerHideTitle: Boolean,
    viewerHideInfoFilename: Boolean,
    viewerQuickActions: List<String>,
    viewerOverflowActions: List<String>,
    viewerInfoOrder: List<String>,
    onVideoMuted: (Boolean) -> Unit,
    onConfirmTrash: (Boolean) -> Unit,
    onViewerHideTitle: (Boolean) -> Unit,
    onViewerHideInfoFilename: (Boolean) -> Unit,
    onUpdateViewerQuickActions: (List<String>) -> Unit,
    onUpdateViewerOverflowActions: (List<String>) -> Unit,
    onResetViewerActions: () -> Unit,
    onUpdateViewerInfoOrder: (List<String>) -> Unit,
    onResetViewerInfoOrder: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hiddenActions = UserPreferences.ALL_VIEWER_ACTIONS.filter { it !in viewerQuickActions && it !in viewerOverflowActions }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_viewer)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // General & Title options
            item {
                Text(
                    text = "HEADER & TITLE",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 6.dp),
                )
            }

            item {
                SettingsCardGroup {
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_viewer_hide_title),
                        summary = stringResource(R.string.settings_viewer_hide_title_detail),
                        checked = viewerHideTitle,
                        onCheckedChange = onViewerHideTitle,
                        icon = Icons.Outlined.VisibilityOff,
                    )
                    SettingsDivider()
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_viewer_hide_info_filename),
                        summary = stringResource(R.string.settings_viewer_hide_info_filename_detail),
                        checked = viewerHideInfoFilename,
                        onCheckedChange = onViewerHideInfoFilename,
                        icon = Icons.Outlined.VisibilityOff,
                    )
                }
            }

            // Toolbar Quick Actions section
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_viewer_quick_actions_count, viewerQuickActions.size).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.5.sp,
                    )
                    TextButton(onClick = onResetViewerActions) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.settings_reset_to_default), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            item {
                SettingsCardGroup {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Text(
                            text = stringResource(R.string.settings_viewer_quick_actions_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (viewerQuickActions.isEmpty()) {
                        Text(
                            text = "No quick actions. Move actions here from the overflow menu below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        viewerQuickActions.forEachIndexed { index, actionKey ->
                            ReorderableSettingItem(
                                title = actionLabel(actionKey),
                                icon = actionIcon(actionKey),
                                canMoveUp = index > 0,
                                canMoveDown = index < viewerQuickActions.lastIndex,
                                onMoveUp = {
                                    onUpdateViewerQuickActions(viewerQuickActions.swap(index, index - 1))
                                },
                                onMoveDown = {
                                    onUpdateViewerQuickActions(viewerQuickActions.swap(index, index + 1))
                                },
                                transferActionLabel = stringResource(R.string.settings_action_to_overflow),
                                transferActionIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                                onTransfer = {
                                    onUpdateViewerQuickActions(viewerQuickActions - actionKey)
                                    onUpdateViewerOverflowActions(viewerOverflowActions + actionKey)
                                },
                                onHide = {
                                    onUpdateViewerQuickActions(viewerQuickActions - actionKey)
                                },
                            )
                            if (index < viewerQuickActions.lastIndex) {
                                SettingsDivider()
                            }
                        }
                    }
                }
            }

            // Overflow Menu Actions section
            item {
                Text(
                    text = "OVERFLOW MENU ACTIONS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 6.dp),
                )
            }

            item {
                SettingsCardGroup {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Text(
                            text = stringResource(R.string.settings_viewer_overflow_actions_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (viewerOverflowActions.isEmpty()) {
                        Text(
                            text = "No overflow actions. Move actions here from the toolbar above.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        val canTransferToToolbar = viewerQuickActions.size < UserPreferences.MAX_VIEWER_QUICK_ACTIONS
                        viewerOverflowActions.forEachIndexed { index, actionKey ->
                            ReorderableSettingItem(
                                title = actionLabel(actionKey),
                                icon = actionIcon(actionKey),
                                canMoveUp = index > 0,
                                canMoveDown = index < viewerOverflowActions.lastIndex,
                                onMoveUp = {
                                    onUpdateViewerOverflowActions(viewerOverflowActions.swap(index, index - 1))
                                },
                                onMoveDown = {
                                    onUpdateViewerOverflowActions(viewerOverflowActions.swap(index, index + 1))
                                },
                                transferActionLabel = if (canTransferToToolbar) stringResource(R.string.settings_action_to_toolbar) else null,
                                transferActionIcon = if (canTransferToToolbar) Icons.AutoMirrored.Outlined.ArrowBack else null,
                                onTransfer = if (canTransferToToolbar) {
                                    {
                                        onUpdateViewerOverflowActions(viewerOverflowActions - actionKey)
                                        onUpdateViewerQuickActions(viewerQuickActions + actionKey)
                                    }
                                } else null,
                                onHide = {
                                    onUpdateViewerOverflowActions(viewerOverflowActions - actionKey)
                                },
                            )
                            if (index < viewerOverflowActions.lastIndex) {
                                SettingsDivider()
                            }
                        }
                    }
                }
            }

            // Hidden Actions section
            if (hiddenActions.isNotEmpty()) {
                item {
                    Text(
                        text = "HIDDEN ACTIONS",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.5.sp,
                        modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 6.dp),
                    )
                }

                item {
                    SettingsCardGroup {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                            Text(
                                text = stringResource(R.string.settings_viewer_hidden_actions_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val canAddToToolbar = viewerQuickActions.size < UserPreferences.MAX_VIEWER_QUICK_ACTIONS
                        for ((index, actionKey) in hiddenActions.withIndex()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = actionIcon(actionKey),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = actionLabel(actionKey),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (canAddToToolbar) {
                                    IconButton(
                                        onClick = {
                                            onUpdateViewerQuickActions(viewerQuickActions + actionKey)
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                            contentDescription = stringResource(R.string.settings_action_to_toolbar),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                }
                                IconButton(
                                    onClick = {
                                        onUpdateViewerOverflowActions(viewerOverflowActions + actionKey)
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = stringResource(R.string.settings_action_to_overflow),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            if (index < hiddenActions.lastIndex) {
                                SettingsDivider()
                            }
                        }
                    }
                }
            }

            // Info Sheet Sections Order
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "INFO SHEET SECTIONS ORDER",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.5.sp,
                    )
                    TextButton(onClick = onResetViewerInfoOrder) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.settings_reset_to_default), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            item {
                SettingsCardGroup {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Text(
                            text = stringResource(R.string.settings_viewer_info_order_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    viewerInfoOrder.forEachIndexed { index, sectionKey ->
                        ReorderableSettingItem(
                            title = infoSectionLabel(sectionKey),
                            icon = infoSectionIcon(sectionKey),
                            canMoveUp = index > 0,
                            canMoveDown = index < viewerInfoOrder.lastIndex,
                            onMoveUp = {
                                onUpdateViewerInfoOrder(viewerInfoOrder.swap(index, index - 1))
                            },
                            onMoveDown = {
                                onUpdateViewerInfoOrder(viewerInfoOrder.swap(index, index + 1))
                            },
                        )
                        if (index < viewerInfoOrder.lastIndex) {
                            SettingsDivider()
                        }
                    }
                }
            }

            // Media Playback & Safety
            item {
                Text(
                    text = "MEDIA PLAYBACK & SAFETY",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 6.dp),
                )
            }

            item {
                SettingsCardGroup {
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_video_muted),
                        summary = stringResource(R.string.settings_video_muted_detail),
                        checked = videoMuted,
                        onCheckedChange = onVideoMuted,
                        icon = Icons.AutoMirrored.Outlined.VolumeMute,
                    )
                    SettingsDivider()
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_confirm_trash),
                        summary = stringResource(R.string.settings_confirm_trash_detail),
                        checked = confirmTrash,
                        onCheckedChange = onConfirmTrash,
                        icon = Icons.Outlined.DeleteOutline,
                    )
                }
            }

            item {
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}
