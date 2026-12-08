/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TagOnPcStartTest {
    @Test
    fun missingNotificationPermissionDoesNotStartInTheSameClick() {
        var requested = 0
        var started = 0
        tagOnPcStartClick(
            notificationPermissionGranted = false,
            requestPermission = { requested++ },
            startJob = { started++ },
        )
        assertEquals(1, requested)
        assertEquals(0, started)
    }

    @Test
    fun grantedNotificationPermissionStartsImmediately() {
        var requested = 0
        var started = 0
        tagOnPcStartClick(
            notificationPermissionGranted = true,
            requestPermission = { requested++ },
            startJob = { started++ },
        )
        assertEquals(0, requested)
        assertEquals(1, started)
    }
}
