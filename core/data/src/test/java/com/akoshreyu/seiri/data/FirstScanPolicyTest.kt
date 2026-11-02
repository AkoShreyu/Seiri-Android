/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstScanPolicyTest {
    @Test
    fun emptyLibraryIsStillTheFirstScanAfterAnEarlyCompleteFlag() {
        assertTrue(isFirstLibraryScan(databaseEmpty = true, markedComplete = true))
    }

    @Test
    fun populatedLibraryDoesNotRepeatTheStatusLine() {
        assertFalse(isFirstLibraryScan(databaseEmpty = false, markedComplete = true))
    }

    @Test
    fun storagePermissionIsRequiredBeforeTheInitialIndexIsStored() {
        assertFalse(shouldStoreInitialIndex(storageGranted = false))
        assertTrue(shouldStoreInitialIndex(storageGranted = true))
    }
}
