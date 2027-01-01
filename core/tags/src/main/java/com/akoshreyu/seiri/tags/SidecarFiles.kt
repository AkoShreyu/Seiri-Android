/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags

import java.io.File

object SidecarFiles {
    const val EXTENSION = ".seiri.json"
    private val TRASHED_NAME = Regex("""^\.trashed-\d+-(.+)$""")

    /**
     * MediaStore renames a trashed file to `.trashed-<digits>-name` and leaves the sidecar as
     * `name.seiri.json`. A file under `.trash-storage` no longer sits in its album, so
     * [keptSidecarPath] (the stamp Seiri kept) is that sidecar.
     */
    fun originalMediaPath(mediaPath: String, keptSidecarPath: String? = null): String {
        if (!keptSidecarPath.isNullOrEmpty() && inTrashStorage(mediaPath)) return keptSidecarPath
        val media = File(mediaPath)
        val original = TRASHED_NAME.matchEntire(media.name)?.groupValues?.get(1)
        if (original.isNullOrEmpty() || original == "." || original == "..") return mediaPath
        val parent = media.parentFile ?: return original
        return File(parent, original).path
    }

    /** `foo.bar.jpg` pairs with `foo.bar.seiri.json`. A `.trashed-<digits>-` name uses the original file name. */
    fun fileFor(mediaPath: String): File {
        val media = File(originalMediaPath(mediaPath))
        val name = media.name
        if (name.endsWith(EXTENSION, ignoreCase = true)) {
            return File(media.parentFile, name)
        }
        val dot = name.lastIndexOf('.')
        val base = if (dot <= 0) name else name.substring(0, dot)
        return File(media.parentFile, "$base$EXTENSION")
    }

    private fun inTrashStorage(mediaPath: String): Boolean =
        File(mediaPath).parentFile?.name == ".trash-storage"
}
