/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import kotlinx.serialization.Serializable

@Serializable
data object PermissionsRoute

@Serializable
data object PhotosTabRoute

@Serializable
data object CollectionsTabRoute

@Serializable
data object TagsTabRoute

@Serializable
data object HiddenFoldersRoute

@Serializable
data object PinEditorRoute

@Serializable
data object AlbumOrderRoute

@Serializable
data object SettingsRoute

@Serializable
data object SettingsAppearanceRoute

@Serializable
data object SettingsPhotosRoute

@Serializable
data object SettingsCollectionsRoute

@Serializable
data object SettingsTagsRoute

@Serializable
data object SettingsSearchRoute

@Serializable
data object SettingsViewerRoute

@Serializable
data object SettingsMiscRoute

@Serializable
data object SettingsAboutRoute

@Serializable
data object SettingsBridgeRoute

@Serializable
data object TagOnPcRoute

@Serializable
data class AlbumRoute(val albumKey: String)

@Serializable
data class SearchRoute(
    val scope: String = "global",
    val albumKey: String = "",
    val query: String = "",
    val sort: String = "newest",
    val openFilters: Boolean = false,
)

@Serializable
data class ViewerRoute(
    val albumKey: String,
    val index: Int,
    val fromSearch: Boolean = false,
    val query: String = "",
    val sort: String = "newest",
    val initialItemId: Long = -1L,
    val randomSeed: Long = 0L,
)


