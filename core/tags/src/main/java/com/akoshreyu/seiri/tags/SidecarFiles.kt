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
    /** `foo.bar.jpg` pairs with `foo.bar.txt` in the same directory. */
    fun fileFor(mediaPath: String): File {
        val media = File(mediaPath)
        val name = media.name
        val dot = name.lastIndexOf('.')
        val base = if (dot <= 0) name else name.substring(0, dot)
        return File(media.parentFile, "$base.txt")
    }
}
