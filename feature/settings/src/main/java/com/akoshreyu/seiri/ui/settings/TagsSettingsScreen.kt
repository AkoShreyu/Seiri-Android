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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.R as UiR

@Composable
fun TagsSettingsScreen(
    tagDefaultSort: String,
    tagShowCounts: Boolean,
    tagAutoCollapseCharacters: Boolean,
    tagGroupByCategory: Boolean,
    onTagDefaultSort: (String) -> Unit,
    onTagShowCounts: (Boolean) -> Unit,
    onTagAutoCollapseCharacters: (Boolean) -> Unit,
    onTagGroupByCategory: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_tags)) },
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
            // Tag Sorting
            item {
                Text(
                    text = "SORTING",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 6.dp),
                )
            }

            item {
                SettingsCardGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_tags_default_sort),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val tagSorts = listOf(
                                "count" to stringResource(R.string.settings_tags_sort_count),
                                "name" to stringResource(R.string.settings_tags_sort_name),
                            )
                            tagSorts.forEach { (key, label) ->
                                FilterChip(
                                    selected = tagDefaultSort == key,
                                    onClick = { onTagDefaultSort(key) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }

            // Tag Display Options
            item {
                Text(
                    text = "DISPLAY & BEHAVIOR",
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
                        title = stringResource(R.string.settings_tags_show_counts),
                        summary = stringResource(R.string.settings_tags_show_counts_detail),
                        checked = tagShowCounts,
                        onCheckedChange = onTagShowCounts,
                        icon = Icons.Outlined.Numbers,
                    )
                    SettingsDivider()
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_tags_group_by_category),
                        summary = stringResource(R.string.settings_tags_group_by_category_detail),
                        checked = tagGroupByCategory,
                        onCheckedChange = onTagGroupByCategory,
                        icon = Icons.Outlined.FolderSpecial,
                    )
                    SettingsDivider()
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_tags_auto_collapse_characters),
                        summary = stringResource(R.string.settings_tags_auto_collapse_characters_detail),
                        checked = tagAutoCollapseCharacters,
                        onCheckedChange = onTagAutoCollapseCharacters,
                        icon = Icons.Outlined.Person,
                    )
                }
            }

            // Danbooru Tag Categories Legend
            item {
                Text(
                    text = "DANBOORU TAG CATEGORIES",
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
                            text = stringResource(R.string.settings_tags_danbooru_legend_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val categories = listOf(
                        "General" to Color(0xFF0073FF),
                        "Artist" to Color(0xFFFF2A2A),
                        "Character" to Color(0xFF00AA00),
                        "Copyright" to Color(0xFFAA00AA),
                        "Meta" to Color(0xFFFF8800),
                    )
                    categories.forEachIndexed { index, (catName, catColor) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(catColor),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = catName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (index < categories.size - 1) {
                            SettingsDivider()
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
