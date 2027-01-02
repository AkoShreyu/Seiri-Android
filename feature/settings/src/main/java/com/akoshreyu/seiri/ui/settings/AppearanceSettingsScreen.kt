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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.ThemePalettes

@Composable
fun AppearanceSettingsScreen(
    palette: String,
    amoledBlack: Boolean,
    themeMode: String,
    dynamicColor: Boolean,
    gridSpacingDp: Int,
    holdToSelect: Boolean = true,
    startTab: String,
    onThemePalette: (String) -> Unit,
    onAmoledBlack: (Boolean) -> Unit,
    onThemeMode: (String) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onGridSpacingDp: (Int) -> Unit,
    onHoldToSelect: (Boolean) -> Unit = {},
    onStartTab: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showStartTabDialog by remember { mutableStateOf(false) }

    if (showStartTabDialog) {
        AlertDialog(
            onDismissRequest = { showStartTabDialog = false },
            title = { Text(stringResource(R.string.settings_start_tab)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tabs = listOf(
                        UserPreferences.START_TAB_PHOTOS to stringResource(UiR.string.tab_photos),
                        UserPreferences.START_TAB_COLLECTIONS to stringResource(UiR.string.tab_collections),
                        UserPreferences.START_TAB_TAGS to stringResource(UiR.string.tab_tags),
                    )
                    tabs.forEach { (tabKey, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onStartTab(tabKey)
                                    showStartTabDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (startTab == tabKey) FontWeight.Bold else FontWeight.Normal,
                                color = if (startTab == tabKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            if (startTab == tabKey) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showStartTabDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text(stringResource(R.string.settings_theme_mode)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val modes = listOf(
                        "system" to stringResource(R.string.settings_theme_mode_system),
                        "light" to stringResource(R.string.settings_theme_mode_light),
                        "dark" to stringResource(R.string.settings_theme_mode_dark),
                    )
                    modes.forEach { (modeKey, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onThemeMode(modeKey)
                                    showThemeDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (themeMode == modeKey) FontWeight.Bold else FontWeight.Normal,
                                color = if (themeMode == modeKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            if (themeMode == modeKey) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_appearance)) },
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
            // Color scheme card container
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 1.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_color_scheme),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(start = 16.dp, bottom = 12.dp),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ThemePalettes.forEach { info ->
                                    PalettePreviewCard(
                                        palette = info,
                                        selected = palette == info.key,
                                        isDark = isDark,
                                        isAmoled = amoledBlack,
                                        onClick = {
                                            onThemePalette(info.key)
                                            if (info.key == "system") {
                                                onDynamicColor(true)
                                            } else {
                                                onDynamicColor(false)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // THEME category header
            item {
                Text(
                    text = "THEME",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 6.dp),
                )
            }

            // Theme options card group
            item {
                val themeModeSummary = when (themeMode) {
                    "light" -> stringResource(R.string.settings_theme_mode_light)
                    "dark" -> stringResource(R.string.settings_theme_mode_dark)
                    else -> stringResource(R.string.settings_theme_mode_system)
                }

                SettingsCardGroup {
                    SettingsActionItem(
                        title = stringResource(R.string.settings_theme_mode),
                        summary = themeModeSummary,
                        icon = Icons.Outlined.Palette,
                        onClick = { showThemeDialog = true },
                    )
                    SettingsDivider()
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_amoled_black),
                        summary = stringResource(R.string.settings_amoled_black_detail),
                        checked = amoledBlack,
                        onCheckedChange = onAmoledBlack,
                        icon = Icons.Outlined.DarkMode,
                    )
                    SettingsDivider()
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_dynamic_color),
                        summary = stringResource(R.string.settings_dynamic_color_detail),
                        checked = dynamicColor,
                        onCheckedChange = { enabled ->
                            onDynamicColor(enabled)
                            if (enabled) {
                                onThemePalette("system")
                            } else if (palette == "system") {
                                onThemePalette("expressive")
                            }
                        },
                        icon = Icons.Outlined.Contrast,
                    )
                }
            }

            // DISPLAY category header
            item {
                Text(
                    text = "DISPLAY",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 6.dp),
                )
            }

            // Grid spacing & startup tab card group
            item {
                val startTabSummary = when (startTab) {
                    UserPreferences.START_TAB_COLLECTIONS -> stringResource(UiR.string.tab_collections)
                    UserPreferences.START_TAB_TAGS -> stringResource(UiR.string.tab_tags)
                    else -> stringResource(UiR.string.tab_photos)
                }
                SettingsCardGroup {
                    SettingsActionItem(
                        title = stringResource(R.string.settings_start_tab),
                        summary = startTabSummary,
                        icon = Icons.Outlined.Home,
                        onClick = { showStartTabDialog = true },
                    )
                    SettingsDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_grid_spacing),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val spacings = listOf(
                                0 to "None (0dp)",
                                1 to "Tight (1dp)",
                                2 to "Compact (2dp)",
                                3 to "Default (3dp)",
                                4 to "Medium (4dp)",
                                6 to "Comfortable (6dp)",
                                8 to "Spacious (8dp)",
                            )
                            spacings.forEach { (dp, label) ->
                                FilterChip(
                                    selected = gridSpacingDp == dp,
                                    onClick = { onGridSpacingDp(dp) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                    SettingsDivider()
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_hold_to_select),
                        summary = stringResource(R.string.settings_hold_to_select_detail),
                        checked = holdToSelect,
                        onCheckedChange = onHoldToSelect,
                        icon = Icons.Outlined.TouchApp,
                    )
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
