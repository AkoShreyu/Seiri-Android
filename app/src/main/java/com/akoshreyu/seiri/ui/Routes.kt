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
data object AlbumsRoute

@Serializable
data object HiddenFoldersRoute

@Serializable
data object SettingsRoute

@Serializable
data class AlbumRoute(val albumKey: String)

@Serializable
data class ViewerRoute(val albumKey: String, val index: Int)
