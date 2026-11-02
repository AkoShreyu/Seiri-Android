package com.akoshreyu.seiri.ui

import kotlinx.serialization.Serializable

@Serializable
data object PermissionsRoute

@Serializable
data object AlbumsRoute

@Serializable
data object HiddenFoldersRoute

@Serializable
data class AlbumRoute(val albumKey: String)

@Serializable
data class ViewerRoute(val albumKey: String, val index: Int)
