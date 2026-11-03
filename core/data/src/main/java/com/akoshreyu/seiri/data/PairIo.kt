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
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** File pair operations. Tests use a temp directory or a scripted stand-in. */
interface PairIo {
    fun exists(path: String): Boolean

    fun sidecarStat(mediaPath: String): SidecarStat

    /** Moves one file onto [to]. Fails when [to] already exists. */
    fun rename(from: String, to: String)

    fun delete(path: String)
}

class JavaPairIo : PairIo {
    override fun exists(path: String): Boolean = File(path).exists()

    override fun sidecarStat(mediaPath: String): SidecarStat {
        val file = SidecarFiles.fileFor(mediaPath)
        if (!file.isFile) return SidecarStat(path = null, mtimeMillis = 0L, sizeBytes = 0L)
        return SidecarStat(file.absolutePath, file.lastModified(), file.length())
    }

    override fun rename(from: String, to: String) {
        val source = File(from)
        val target = File(to)
        if (!source.isFile) throw IOException("Missing $from")
        if (target.exists()) throw IOException("Already exists: $to")
        val parent = target.parentFile
        if (parent != null && !parent.isDirectory && !parent.mkdirs()) {
            throw IOException("Could not create ${parent.path}")
        }
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (error: AtomicMoveNotSupportedException) {
            if (!source.renameTo(target)) throw IOException("Could not rename $from", error)
        }
    }

    override fun delete(path: String) {
        val file = File(path)
        if (!file.exists()) return
        if (!file.delete()) throw IOException("Could not delete $path")
    }
}
