/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrashConfirmTest {
    @Test
    fun asksOnlyWhenConfirmIsOnAndTheActionIsNotRestore() {
        assertFalse(trashNeedsConfirm(confirmTrash = false, restoring = false))
        assertTrue(trashNeedsConfirm(confirmTrash = true, restoring = false))
        assertFalse(trashNeedsConfirm(confirmTrash = true, restoring = true))
    }
}
