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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.VolumeMute
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    "copy_json" -> "Copy JSON"
    "clear_tags" -> "Clear tags"
    "tag_on_pc" -> "Tag with PC"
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
    "copy_json" -> Icons.Outlined.DataObject
    "clear_tags" -> Icons.Outlined.DeleteSweep
    "tag_on_pc" -> Icons.Outlined.Computer
    else -> Icons.Outlined.Info
}

private fun infoSectionLabel(key: String): String = when (key) {
    "info" -> "File Info & Metadata"
    "rating" -> "Rating"
    "artist" -> "Artist"
    "franchise" -> "Franchise"
    "characters" -> "Characters"
    "meta" -> "Meta"
    "general" -> "General Tags"
    "details" -> "Details, Captions & Transcripts"
    else -> key.replaceFirstChar { it.uppercase() }
}

private fun infoSectionIcon(key: String): ImageVector = when (key) {
    "info" -> Icons.Outlined.Info
    "rating" -> Icons.Outlined.Shield
    "artist" -> Icons.Outlined.Brush
    "franchise" -> Icons.Outlined.AutoStories
    "characters" -> Icons.Outlined.Person
    "meta" -> Icons.Outlined.Label
    "general" -> Icons.Outlined.Tag
    "details" -> Icons.Outlined.Description
    else -> Icons.Outlined.Info
}

@Composable
fun ViewerSettingsScreen(
    videoMuted: Boolean,
    confirmTrash: Boolean,
    animatedImageControlsEnabled: Boolean,
    viewerHideTitle: Boolean,
    viewerHideInfoFilename: Boolean,
    viewerConfidenceStyle: String = UserPreferences.CONFIDENCE_PERCENT,
    viewerInfoCardPosition: String = UserPreferences.INFO_CARD_BOTTOM,
    viewerQuickActions: List<String>,
    viewerOverflowActions: List<String>,
    viewerInfoOrder: List<String>,
    onVideoMuted: (Boolean) -> Unit,
    onConfirmTrash: (Boolean) -> Unit,
    onAnimatedImageControlsEnabled: (Boolean) -> Unit,
    onViewerHideTitle: (Boolean) -> Unit,
    onViewerHideInfoFilename: (Boolean) -> Unit,
    onViewerConfidenceStyle: (String) -> Unit = {},
    onViewerInfoCardPosition: (String) -> Unit = {},
    onUpdateViewerQuickActions: (List<String>) -> Unit,
    onUpdateViewerOverflowActions: (List<String>) -> Unit,
    onResetViewerActions: () -> Unit,
    onUpdateViewerInfoOrder: (List<String>) -> Unit,
    onResetViewerInfoOrder: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var localQuickActions by remember(viewerQuickActions) { mutableStateOf(viewerQuickActions) }
    var localOverflowActions by remember(viewerOverflowActions) { mutableStateOf(viewerOverflowActions) }
    var localInfoOrder by remember(viewerInfoOrder) { mutableStateOf(viewerInfoOrder) }

    LaunchedEffect(viewerQuickActions) { localQuickActions = viewerQuickActions }
    LaunchedEffect(viewerOverflowActions) { localOverflowActions = viewerOverflowActions }
    LaunchedEffect(viewerInfoOrder) { localInfoOrder = viewerInfoOrder }

    val hiddenActions = remember(localQuickActions, localOverflowActions) {
        UserPreferences.ALL_VIEWER_ACTIONS.filter { it !in localQuickActions && it !in localOverflowActions }
    }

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

            // Confidence Score Display Style
            item {
                Text(
                    text = "TAG CONFIDENCE SCORES",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 6.dp),
                )
            }

            item {
                SettingsCardGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_viewer_confidence_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val options = listOf(
                            UserPreferences.CONFIDENCE_PERCENT to stringResource(R.string.settings_viewer_confidence_percent),
                            UserPreferences.CONFIDENCE_DECIMAL to stringResource(R.string.settings_viewer_confidence_decimal),
                            UserPreferences.CONFIDENCE_BAR to stringResource(R.string.settings_viewer_confidence_bar),
                            UserPreferences.CONFIDENCE_HIDDEN to stringResource(R.string.settings_viewer_confidence_hidden),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for ((key, label) in options) {
                                FilterChip(
                                    selected = viewerConfidenceStyle == key,
                                    onClick = { onViewerConfidenceStyle(key) },
                                    label = { Text(label) },
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ConfidencePreviewChip(label = "2girls", score = 0.81, style = viewerConfidenceStyle)
                            ConfidencePreviewChip(label = "blush", score = 0.43, style = viewerConfidenceStyle)
                            ConfidencePreviewChip(label = "custom tag", score = null, style = viewerConfidenceStyle)
                        }
                    }
                }
            }

            // File Details Card Position
            item {
                Text(
                    text = "FILE DETAILS CARD POSITION",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 6.dp),
                )
            }

            item {
                SettingsCardGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_viewer_details_position_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = viewerInfoCardPosition == UserPreferences.INFO_CARD_BOTTOM,
                                onClick = { onViewerInfoCardPosition(UserPreferences.INFO_CARD_BOTTOM) },
                                label = { Text(stringResource(R.string.settings_viewer_details_bottom)) },
                            )
                            FilterChip(
                                selected = viewerInfoCardPosition == UserPreferences.INFO_CARD_TOP,
                                onClick = { onViewerInfoCardPosition(UserPreferences.INFO_CARD_TOP) },
                                label = { Text(stringResource(R.string.settings_viewer_details_top)) },
                            )
                        }
                    }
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
                        text = stringResource(R.string.settings_viewer_quick_actions_count, localQuickActions.size).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.5.sp,
                    )
                    TextButton(onClick = {
                        localQuickActions = UserPreferences.DEFAULT_VIEWER_QUICK_ACTIONS
                        localOverflowActions = UserPreferences.DEFAULT_VIEWER_OVERFLOW_ACTIONS
                        onResetViewerActions()
                    }) {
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
                    if (localQuickActions.isEmpty()) {
                        Text(
                            text = "No quick actions. Move actions here from the overflow menu below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        localQuickActions.forEachIndexed { index, actionKey ->
                            key(actionKey) {
                                ReorderableSettingItem(
                                    title = actionLabel(actionKey),
                                    icon = actionIcon(actionKey),
                                    canMoveUp = index > 0,
                                    canMoveDown = index < localQuickActions.lastIndex,
                                    onMoveUp = {
                                        localQuickActions = localQuickActions.swap(index, index - 1)
                                    },
                                    onMoveDown = {
                                        localQuickActions = localQuickActions.swap(index, index + 1)
                                    },
                                    onDragEnd = {
                                        onUpdateViewerQuickActions(localQuickActions)
                                    },
                                    transferActionLabel = stringResource(R.string.settings_action_to_overflow),
                                    transferActionIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                                    onTransfer = {
                                        val updatedQuick = localQuickActions - actionKey
                                        val updatedOverflow = localOverflowActions + actionKey
                                        localQuickActions = updatedQuick
                                        localOverflowActions = updatedOverflow
                                        onUpdateViewerQuickActions(updatedQuick)
                                        onUpdateViewerOverflowActions(updatedOverflow)
                                    },
                                    onHide = {
                                        val updatedQuick = localQuickActions - actionKey
                                        localQuickActions = updatedQuick
                                        onUpdateViewerQuickActions(updatedQuick)
                                    },
                                )
                                if (index < localQuickActions.lastIndex) {
                                    SettingsDivider()
                                }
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
                    if (localOverflowActions.isEmpty()) {
                        Text(
                            text = "No overflow actions. Move actions here from the toolbar above.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        val canTransferToToolbar = localQuickActions.size < UserPreferences.MAX_VIEWER_QUICK_ACTIONS
                        localOverflowActions.forEachIndexed { index, actionKey ->
                            key(actionKey) {
                                ReorderableSettingItem(
                                    title = actionLabel(actionKey),
                                    icon = actionIcon(actionKey),
                                    canMoveUp = index > 0,
                                    canMoveDown = index < localOverflowActions.lastIndex,
                                    onMoveUp = {
                                        localOverflowActions = localOverflowActions.swap(index, index - 1)
                                    },
                                    onMoveDown = {
                                        localOverflowActions = localOverflowActions.swap(index, index + 1)
                                    },
                                    onDragEnd = {
                                        onUpdateViewerOverflowActions(localOverflowActions)
                                    },
                                    transferActionLabel = if (canTransferToToolbar) stringResource(R.string.settings_action_to_toolbar) else null,
                                    transferActionIcon = if (canTransferToToolbar) Icons.AutoMirrored.Outlined.ArrowBack else null,
                                    onTransfer = if (canTransferToToolbar) {
                                        {
                                            val updatedOverflow = localOverflowActions - actionKey
                                            val updatedQuick = localQuickActions + actionKey
                                            localOverflowActions = updatedOverflow
                                            localQuickActions = updatedQuick
                                            onUpdateViewerOverflowActions(updatedOverflow)
                                            onUpdateViewerQuickActions(updatedQuick)
                                        }
                                    } else null,
                                    onHide = {
                                        val updatedOverflow = localOverflowActions - actionKey
                                        localOverflowActions = updatedOverflow
                                        onUpdateViewerOverflowActions(updatedOverflow)
                                    },
                                )
                                if (index < localOverflowActions.lastIndex) {
                                    SettingsDivider()
                                }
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
                        val canAddToToolbar = localQuickActions.size < UserPreferences.MAX_VIEWER_QUICK_ACTIONS
                        for ((index, actionKey) in hiddenActions.withIndex()) {
                            key(actionKey) {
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
                                                val updatedQuick = localQuickActions + actionKey
                                                localQuickActions = updatedQuick
                                                onUpdateViewerQuickActions(updatedQuick)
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
                                            val updatedOverflow = localOverflowActions + actionKey
                                            localOverflowActions = updatedOverflow
                                            onUpdateViewerOverflowActions(updatedOverflow)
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
                    TextButton(onClick = {
                        localInfoOrder = UserPreferences.DEFAULT_VIEWER_INFO_ORDER
                        onResetViewerInfoOrder()
                    }) {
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
                    localInfoOrder.forEachIndexed { index, sectionKey ->
                        key(sectionKey) {
                            ReorderableSettingItem(
                                title = infoSectionLabel(sectionKey),
                                icon = infoSectionIcon(sectionKey),
                                canMoveUp = index > 0,
                                canMoveDown = index < localInfoOrder.lastIndex,
                                onMoveUp = {
                                    localInfoOrder = localInfoOrder.swap(index, index - 1)
                                },
                                onMoveDown = {
                                    localInfoOrder = localInfoOrder.swap(index, index + 1)
                                },
                                onDragEnd = {
                                    onUpdateViewerInfoOrder(localInfoOrder)
                                },
                            )
                            if (index < localInfoOrder.lastIndex) {
                                SettingsDivider()
                            }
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
                        title = stringResource(R.string.settings_viewer_animated_controls),
                        summary = stringResource(R.string.settings_viewer_animated_controls_detail),
                        checked = animatedImageControlsEnabled,
                        onCheckedChange = onAnimatedImageControlsEnabled,
                        icon = Icons.Outlined.SmartDisplay,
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

@Composable
private fun ConfidencePreviewChip(
    label: String,
    score: Double?,
    style: String,
) {
    Surface(
        shape = CircleShape,
        color = androidx.compose.ui.graphics.Color(0xFF15344B),
        border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF3E89C2)),
        modifier = Modifier.defaultMinSize(minHeight = 32.dp),
    ) {
        Column(modifier = Modifier.width(IntrinsicSize.Max)) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = androidx.compose.ui.graphics.Color(0xFFD6EEFF),
                )
                if (score != null && style == UserPreferences.CONFIDENCE_PERCENT) {
                    Text(
                        text = "${(score * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = androidx.compose.ui.graphics.Color(0xFFD6EEFF).copy(alpha = 0.78f),
                    )
                } else if (score != null && style == UserPreferences.CONFIDENCE_DECIMAL) {
                    Text(
                        text = String.format(java.util.Locale.US, "%.2f", score),
                        style = MaterialTheme.typography.labelSmall,
                        color = androidx.compose.ui.graphics.Color(0xFFD6EEFF).copy(alpha = 0.78f),
                    )
                }
            }
            if (score != null && style == UserPreferences.CONFIDENCE_BAR) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(score.toFloat().coerceIn(0f, 1f))
                        .height(2.5.dp)
                        .background(androidx.compose.ui.graphics.Color(0xFF3E89C2)),
                )
            }
        }
    }
}
