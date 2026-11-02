/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FileSizeTest {
    @Test
    fun formatsBinaryUnits() {
        assertEquals("0 B", FileSize.format(0))
        assertEquals("512 B", FileSize.format(512))
        assertEquals("1.0 KB", FileSize.format(1024))
        assertEquals("1.5 KB", FileSize.format(1536))
        assertEquals("8.0 MB", FileSize.format(8L * 1024 * 1024))
    }

    @Test
    fun groupsThousands() {
        assertEquals("4,120", FileSize.grouped(4120))
        assertEquals("9,372", FileSize.grouped(9372))
    }
}
