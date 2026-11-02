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
import java.io.FileOutputStream

object SidecarWriter {
    fun render(sidecar: ParsedSidecar): String = buildString {
        append("rating: ")
        append(sidecar.ratingLabel ?: sidecar.rating ?: "general")
        append('\n')
        if (sidecar.hasCharacterLine) {
            append("character: ")
            append(sidecar.characters.joinToString(", ") { it.label })
            append('\n')
        }
        append(sidecar.general.joinToString(", ") { it.label })
        append('\n')
    }

    fun writeAtomically(target: File, sidecar: ParsedSidecar) {
        writeAtomically(target, render(sidecar))
    }

    internal fun writeAtomically(target: File, content: String, beforeRename: () -> Unit = {}) {
        val directory = target.parentFile ?: error("Sidecar path has no parent: ${target.path}")
        if (!directory.isDirectory && !directory.mkdirs()) {
            error("Could not create ${directory.path}")
        }
        val temporary = File(directory, target.name + ".tmp")
        try {
            FileOutputStream(temporary).use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            beforeRename()
            if (!temporary.renameTo(target)) {
                error("Could not replace ${target.path}")
            }
        } catch (error: Exception) {
            temporary.delete()
            throw error
        }
    }
}
