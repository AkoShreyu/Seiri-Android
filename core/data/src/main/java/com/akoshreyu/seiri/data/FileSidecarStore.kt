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
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

object FileSidecarStore : SidecarStore {
    override fun stat(mediaPath: String): SidecarStat {
        val file = SidecarFiles.fileFor(mediaPath)
        if (!file.isFile) return SidecarStat(path = null, mtimeMillis = 0L, sizeBytes = 0L)
        return SidecarStat(file.absolutePath, file.lastModified(), file.length())
    }

    override fun read(mediaPath: String): String =
        SidecarFiles.fileFor(mediaPath).readText(Charsets.UTF_8)

    override fun write(mediaPath: String, text: String): SidecarStat {
        val target = SidecarFiles.fileFor(mediaPath)
        val parent = target.parentFile ?: throw IOException("Sidecar directory is missing")
        if (!parent.isDirectory && !parent.mkdirs()) {
            throw IOException("Could not create ${parent.path}")
        }
        val tmp = File(parent, target.name + ".tmp")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            moveIntoPlace(tmp, target)
        } catch (error: IOException) {
            tmp.delete()
            throw error
        }
        return SidecarStat(target.absolutePath, target.lastModified(), target.length())
    }

    override fun delete(mediaPath: String): SidecarStat {
        val target = SidecarFiles.fileFor(mediaPath)
        if (target.exists() && !target.delete()) {
            throw IOException("Could not delete ${target.path}")
        }
        return SidecarStat(path = null, mtimeMillis = 0L, sizeBytes = 0L)
    }

    private fun moveIntoPlace(tmp: File, target: File) {
        try {
            Files.move(
                tmp.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (error: AtomicMoveNotSupportedException) {
            if (!tmp.renameTo(target)) {
                throw IOException("Could not replace ${target.path}", error)
            }
        }
    }
}
