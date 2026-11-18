/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

/**
 * One tile on the Collections pinned row. Order is the user's order.
 * Favourites, Screenshots, and Bin are fixed kinds; folders and tags are chosen.
 */
sealed interface HomePin {
    data object Favorites : HomePin
    data object Trash : HomePin
    data object Screenshots : HomePin
    data object All : HomePin
    data object Videos : HomePin
    data object Untagged : HomePin
    data object HiddenFolders : HomePin
    data class Folder(val path: String) : HomePin
    data class Tag(val category: String, val name: String) : HomePin
}

object HomePins {
    const val FAVORITES = "favorites"
    const val TRASH = "trash"
    const val SCREENSHOTS = "screenshots"
    const val ALL = "all"
    const val VIDEOS = "videos"
    const val UNTAGGED = "untagged"
    const val HIDDEN_FOLDERS = "hidden_folders"
    private const val FOLDER = "folder:"
    private const val TAG = "tag:"
    private const val SEPARATOR = "\u001f"

    val Default: List<HomePin> = listOf(HomePin.Favorites, HomePin.Screenshots, HomePin.Trash)

    fun encode(pin: HomePin): String = when (pin) {
        HomePin.Favorites -> FAVORITES
        HomePin.Trash -> TRASH
        HomePin.Screenshots -> SCREENSHOTS
        HomePin.All -> ALL
        HomePin.Videos -> VIDEOS
        HomePin.Untagged -> UNTAGGED
        HomePin.HiddenFolders -> HIDDEN_FOLDERS
        is HomePin.Folder -> FOLDER + FolderRules.normalizeFolderPath(pin.path)
        is HomePin.Tag -> TAG + pin.category + SEPARATOR + pin.name
    }

    fun decode(raw: String): HomePin? = when {
        raw == FAVORITES -> HomePin.Favorites
        raw == TRASH -> HomePin.Trash
        raw == SCREENSHOTS -> HomePin.Screenshots
        raw == ALL -> HomePin.All
        raw == VIDEOS -> HomePin.Videos
        raw == UNTAGGED -> HomePin.Untagged
        raw == HIDDEN_FOLDERS || raw == "hidden" -> HomePin.HiddenFolders
        raw.startsWith(FOLDER) -> {
            val path = FolderRules.normalizeFolderPath(raw.removePrefix(FOLDER))
            if (path.isEmpty()) null else HomePin.Folder(path)
        }
        raw.startsWith(TAG) -> {
            val body = raw.removePrefix(TAG)
            val split = body.indexOf(SEPARATOR)
            if (split <= 0 || split == body.lastIndex) null
            else HomePin.Tag(body.substring(0, split), body.substring(split + SEPARATOR.length))
        }
        else -> null
    }

    fun decodeAll(raw: List<String>): List<HomePin> = raw.mapNotNull(::decode).distinct()

    fun encodeAll(pins: List<HomePin>): List<String> = pins.map(::encode).distinct()

    /**
     * A missing preference uses [Default] plus any legacy folder pins.
     * An explicit list, including an empty one, is kept as the user left it.
     */
    fun resolve(stored: List<String>?, legacyFolderPaths: List<String> = emptyList()): List<HomePin> =
        if (stored == null) withLegacyFolders(Default, legacyFolderPaths) else decodeAll(stored)

    fun withLegacyFolders(pins: List<HomePin>, folderPaths: List<String>): List<HomePin> {
        val extra = folderPaths.map { HomePin.Folder(FolderRules.normalizeFolderPath(it)) }
            .filter { it.path.isNotEmpty() && it !in pins }
        return pins + extra
    }

    fun toggle(pins: List<HomePin>, pin: HomePin): List<HomePin> =
        if (pin in pins) pins.filterNot { it == pin } else pins + pin

    fun move(pins: List<HomePin>, from: Int, to: Int): List<HomePin> {
        if (from !in pins.indices || to !in pins.indices || from == to) return pins
        val next = pins.toMutableList()
        val item = next.removeAt(from)
        next.add(to, item)
        return next
    }

    fun rewriteFolder(pins: List<HomePin>, from: String, to: String): List<HomePin> {
        val source = FolderRules.normalizeFolderPath(from)
        val dest = FolderRules.normalizeFolderPath(to)
        if (source.isEmpty() || dest.isEmpty() || source == dest) return pins
        return pins.map { pin ->
            if (pin is HomePin.Folder) HomePin.Folder(FolderRules.rewriteRoot(pin.path, source, dest)) else pin
        }.distinct()
    }

    fun withoutFolder(pins: List<HomePin>, path: String): List<HomePin> {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return pins
        return pins.filterNot { it is HomePin.Folder && it.path == folder }
    }
}
