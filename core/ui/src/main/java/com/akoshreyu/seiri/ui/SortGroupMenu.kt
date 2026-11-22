/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.tags.search.SearchSort

enum class SortProperty {
    Date,
    Name,
    Size,
}

enum class SortDirection {
    Descending,
    Ascending,
}

fun SearchSort.toPropertyAndDirection(): Pair<SortProperty, SortDirection> = when (this) {
    SearchSort.Newest -> SortProperty.Date to SortDirection.Descending
    SearchSort.Oldest -> SortProperty.Date to SortDirection.Ascending
    SearchSort.Name -> SortProperty.Name to SortDirection.Ascending
    SearchSort.NameDesc -> SortProperty.Name to SortDirection.Descending
    SearchSort.Size -> SortProperty.Size to SortDirection.Descending
    SearchSort.SizeAsc -> SortProperty.Size to SortDirection.Ascending
    SearchSort.TagCount, SearchSort.Rating -> SortProperty.Date to SortDirection.Descending
}

fun searchSortOf(property: SortProperty, direction: SortDirection): SearchSort = when (property) {
    SortProperty.Date -> when (direction) {
        SortDirection.Descending -> SearchSort.Newest
        SortDirection.Ascending -> SearchSort.Oldest
    }
    SortProperty.Name -> when (direction) {
        SortDirection.Ascending -> SearchSort.Name
        SortDirection.Descending -> SearchSort.NameDesc
    }
    SortProperty.Size -> when (direction) {
        SortDirection.Descending -> SearchSort.Size
        SortDirection.Ascending -> SearchSort.SizeAsc
    }
}

@Composable
fun SortGroupMenu(
    currentSort: SearchSort,
    currentGrouping: AlbumGrouping,
    onSort: (SearchSort) -> Unit,
    onGrouping: (AlbumGrouping) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val (property, direction) = currentSort.toPropertyAndDirection()

    Box(modifier = modifier) {
        IconButton(onClick = { menuOpen = true }) {
            Icon(
                Icons.AutoMirrored.Filled.Sort,
                contentDescription = stringResource(R.string.menu_sort),
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
        ) {
            Text(
                text = stringResource(R.string.sort_section),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sort_date)) },
                leadingIcon = if (property == SortProperty.Date) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onSort(searchSortOf(SortProperty.Date, direction))
                    menuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sort_name)) },
                leadingIcon = if (property == SortProperty.Name) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    val nextDir = if (property == SortProperty.Name) direction else SortDirection.Ascending
                    onSort(searchSortOf(SortProperty.Name, nextDir))
                    menuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sort_size)) },
                leadingIcon = if (property == SortProperty.Size) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    val nextDir = if (property == SortProperty.Size) direction else SortDirection.Descending
                    onSort(searchSortOf(SortProperty.Size, nextDir))
                    menuOpen = false
                },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text(
                text = stringResource(R.string.order_section),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            val descLabel = when (property) {
                SortProperty.Date -> stringResource(R.string.sort_newest)
                SortProperty.Name -> stringResource(R.string.sort_name_desc)
                SortProperty.Size -> stringResource(R.string.sort_size_desc)
            }
            val ascLabel = when (property) {
                SortProperty.Date -> stringResource(R.string.sort_oldest)
                SortProperty.Name -> stringResource(R.string.sort_name_asc)
                SortProperty.Size -> stringResource(R.string.sort_size_asc)
            }
            DropdownMenuItem(
                text = { Text(descLabel) },
                leadingIcon = if (direction == SortDirection.Descending) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onSort(searchSortOf(property, SortDirection.Descending))
                    menuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(ascLabel) },
                leadingIcon = if (direction == SortDirection.Ascending) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onSort(searchSortOf(property, SortDirection.Ascending))
                    menuOpen = false
                },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text(
                text = stringResource(R.string.group_section),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.group_day)) },
                leadingIcon = if (currentGrouping == AlbumGrouping.Day) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onGrouping(AlbumGrouping.Day)
                    menuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.group_month)) },
                leadingIcon = if (currentGrouping == AlbumGrouping.Month) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onGrouping(AlbumGrouping.Month)
                    menuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.group_none)) },
                leadingIcon = if (currentGrouping == AlbumGrouping.None) { { Icon(Icons.Filled.Check, null) } } else null,
                onClick = {
                    onGrouping(AlbumGrouping.None)
                    menuOpen = false
                },
            )
        }
    }
}
