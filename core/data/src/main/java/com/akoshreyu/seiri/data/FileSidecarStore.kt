/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import com.akoshreyu.seiri.tags.SidecarFiles

object FileSidecarStore : SidecarStore {
    override fun stat(mediaPath: String): SidecarStat {
        val file = SidecarFiles.fileFor(mediaPath)
        if (!file.isFile) return SidecarStat(path = null, mtimeMillis = 0L, sizeBytes = 0L)
        return SidecarStat(file.absolutePath, file.lastModified(), file.length())
    }

    override fun read(mediaPath: String): String =
        SidecarFiles.fileFor(mediaPath).readText(Charsets.UTF_8)
}
