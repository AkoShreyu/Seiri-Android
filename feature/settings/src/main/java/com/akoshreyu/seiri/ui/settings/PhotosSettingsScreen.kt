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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.LabelOff
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.GridZoomLevel
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.cellDpForGridLevel
import com.akoshreyu.seiri.ui.gridLevelFromCellDp

@Composable
fun PhotosSettingsScreen(
    zoomedInLayout: String,
    gridCellDp: Int = UserPreferences.GRID_CELL_DEFAULT_DP,
    albumGrouping: String,
    showUntaggedCounts: Boolean,
    showTagCountBadges: Boolean,
    onZoomedInLayout: (String) -> Unit,
    onGridCellDp: (Int) -> Unit = {},
    onAlbumGrouping: (String) -> Unit,
    onShowUntaggedCounts: (Boolean) -> Unit,
    onShowTagCountBadges: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_photos)) },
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
            // Zoomed-in layout preview cards
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_zoomed_in_layout),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ZoomedInLayoutPreviewCard(
                            title = stringResource(R.string.settings_zoomed_in_river),
                            subtitle = "Horizontal justified rows",
                            isRiver = true,
                            selected = zoomedInLayout == UserPreferences.ZOOMED_IN_RIVER,
                            onClick = { onZoomedInLayout(UserPreferences.ZOOMED_IN_RIVER) },
                            modifier = Modifier.weight(1f),
                        )
                        ZoomedInLayoutPreviewCard(
                            title = stringResource(R.string.settings_zoomed_in_masonry),
                            subtitle = "Staggered vertical columns",
                            isRiver = false,
                            selected = zoomedInLayout == UserPreferences.ZOOMED_IN_MASONRY,
                            onClick = { onZoomedInLayout(UserPreferences.ZOOMED_IN_MASONRY) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Default zoom level (for devices without pinch-to-zoom)
            item {
                val activeLevel = gridLevelFromCellDp(gridCellDp)
                val options = listOf(
                    GridZoomLevel.Month to "Compact (5 col)",
                    GridZoomLevel.Day to "Normal (3 col)",
                    GridZoomLevel.Comfortable to "Zoomed in",
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                ) {
                    Text(
                        text = "Zoom level",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        options.forEachIndexed { index, (level, label) ->
                            SegmentedButton(
                                selected = activeLevel == level,
                                onClick = { onGridCellDp(cellDpForGridLevel(level)) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                                label = { Text(label, maxLines = 1) },
                            )
                        }
                    }
                }
            }

            // Default grouping preview cards
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_default_grouping),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        GroupingPreviewCard(
                            title = stringResource(R.string.settings_group_days),
                            groupingKey = "day",
                            selected = albumGrouping == "day",
                            onClick = { onAlbumGrouping("day") },
                        )
                        GroupingPreviewCard(
                            title = stringResource(R.string.settings_group_months),
                            groupingKey = "month",
                            selected = albumGrouping == "month",
                            onClick = { onAlbumGrouping("month") },
                        )
                        GroupingPreviewCard(
                            title = stringResource(R.string.settings_group_none),
                            groupingKey = "none",
                            selected = albumGrouping == "none",
                            onClick = { onAlbumGrouping("none") },
                        )
                    }
                }
            }

            // Metadata badges card group
            item {
                SettingsCardGroup(title = "METADATA & OVERLAYS") {
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_untagged),
                        summary = stringResource(R.string.settings_untagged_detail),
                        checked = showUntaggedCounts,
                        onCheckedChange = onShowUntaggedCounts,
                        icon = Icons.AutoMirrored.Outlined.LabelOff,
                    )
                    SettingsDivider()
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_tag_count_badges),
                        summary = stringResource(R.string.settings_tag_count_badges_detail),
                        checked = showTagCountBadges,
                        onCheckedChange = onShowTagCountBadges,
                        icon = Icons.Outlined.Badge,
                    )
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
