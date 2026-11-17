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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** File pair operations. Tests use a temp directory or a scripted stand-in. */
interface PairIo {
    fun exists(path: String): Boolean

    /** True when both paths name the same existing file or directory. */
    fun sameFile(left: String, right: String): Boolean

    fun sidecarStat(mediaPath: String): SidecarStat

    /** Moves one file onto [to]. Fails when [to] already exists. */
    fun rename(from: String, to: String)

    /** Moves a directory onto [to]. Fails when [to] already exists. */
    fun moveDirectory(from: String, to: String)

    /**
     * Streams [from] to a temp file in the destination folder, fsyncs, then atomically renames.
     * Fails when [to] already exists. Does not load the file into a byte array.
     */
    fun copy(from: String, to: String)

    /** Deletes this app's unfinished copy temps in [directory]. Other files stay. */
    fun deleteTemps(directory: String)

    fun delete(path: String)
}

class JavaPairIo : PairIo {
    override fun exists(path: String): Boolean = File(path).exists()

    override fun sameFile(left: String, right: String): Boolean {
        val a = File(left)
        val b = File(right)
        if (!a.exists() || !b.exists()) return false
        return try {
            Files.isSameFile(a.toPath(), b.toPath())
        } catch (_: IOException) {
            false
        }
    }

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

    override fun moveDirectory(from: String, to: String) {
        val source = File(from)
        val target = File(to)
        if (!source.isDirectory) throw IOException("Missing $from")
        if (target.exists()) throw IOException("Already exists: $to")
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (error: AtomicMoveNotSupportedException) {
            if (!source.renameTo(target)) throw IOException("Could not rename $from", error)
        }
    }

    override fun copy(from: String, to: String) {
        val source = File(from)
        val target = File(to)
        if (!source.isFile) throw IOException("Missing $from")
        if (target.exists()) throw IOException("Already exists: $to")
        val parent = target.parentFile ?: throw IOException("No folder for $to")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Could not create ${parent.path}")
        val temp = File(parent, target.name + TEMP_SUFFIX)
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(COPY_BUFFER)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                    output.fd.sync()
                }
            }
            try {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (error: AtomicMoveNotSupportedException) {
                if (!temp.renameTo(target)) throw IOException("Could not rename temp onto $to", error)
            }
        } catch (error: IOException) {
            temp.delete()
            throw error
        }
    }

    override fun deleteTemps(directory: String) {
        val folder = File(directory)
        val children = folder.listFiles() ?: return
        for (child in children) {
            if (child.isFile && child.name.endsWith(TEMP_SUFFIX)) child.delete()
        }
    }

    override fun delete(path: String) {
        val file = File(path)
        if (!file.exists()) return
        if (!file.delete()) throw IOException("Could not delete $path")
    }

    companion object {
        const val TEMP_SUFFIX = ".seiri.tmp"
        private const val COPY_BUFFER = 8 * 1024
    }
}
