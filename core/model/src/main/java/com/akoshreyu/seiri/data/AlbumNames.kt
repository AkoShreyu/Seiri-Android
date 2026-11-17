/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

/** A mounted storage volume, as reported by [android.os.storage.StorageManager]. */
data class VolumeRoot(
    val path: String,
    val isPrimary: Boolean,
    val description: String,
)

object AlbumNames {
    private val EMULATED_VOLUME_ROOT = Regex("^/storage/emulated/[0-9]+$")
    private val UUID_VOLUME_ROOT = Regex("^/storage/(?!emulated$|self$)[^/]+$")

    /** True for `/storage/emulated/<n>` and `/storage/<uuid>`, not for folders inside them. */
    fun isStorageVolumeRoot(path: String): Boolean {
        val normalized = FolderRules.normalizeFolderPath(path)
        return EMULATED_VOLUME_ROOT.matches(normalized) || UUID_VOLUME_ROOT.matches(normalized)
    }

    /**
     * Folder name, except a storage volume root: the primary volume uses [internalStorageLabel],
     * and any other volume uses its StorageManager description.
     */
    fun displayName(
        albumPath: String,
        volumes: List<VolumeRoot>,
        internalStorageLabel: String,
    ): String {
        val normalized = FolderRules.normalizeFolderPath(albumPath)
        val folderName = normalized.substringAfterLast('/').ifEmpty { normalized }
        if (!isStorageVolumeRoot(normalized)) return folderName
        val volume = volumes.firstOrNull { FolderRules.normalizeFolderPath(it.path) == normalized }
            ?: return folderName
        if (volume.isPrimary) return internalStorageLabel.ifBlank { folderName }
        return volume.description.trim().ifEmpty { folderName }
    }

    /**
     * One chip label for every folder that shares [rawName].
     * Mixed labels, such as the primary volume and another folder both named "0", keep [rawName].
     */
    fun sharedDisplayName(
        rawName: String,
        paths: Collection<String>,
        volumes: List<VolumeRoot>,
        internalStorageLabel: String,
    ): String {
        val labels = paths.map { displayName(it, volumes, internalStorageLabel) }.distinct()
        return labels.singleOrNull() ?: rawName
    }
}
