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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressThrottleTest {
    @Test
    fun emitsAtMostFourTimesPerSecond() {
        var now = 0L
        val throttle = ProgressThrottle(minIntervalMillis = 250L) { now }
        val emitted = ArrayList<Long>()
        val times = listOf(0L, 100L, 200L, 249L, 250L, 400L, 499L, 500L, 749L, 750L, 999L, 1_000L)
        for (time in times) {
            now = time
            if (throttle.allow()) emitted += time
        }
        assertEquals(listOf(0L, 250L, 500L, 750L, 1_000L), emitted)
        assertEquals(4, emitted.count { it < 1_000L })
    }

    @Test
    fun forcePublishesAndRestartsTheInterval() {
        var now = 0L
        val throttle = ProgressThrottle(minIntervalMillis = 250L) { now }
        assertTrue(throttle.allow())
        now = 100L
        assertFalse(throttle.allow())
        assertTrue(throttle.allow(force = true))
        now = 349L
        assertFalse(throttle.allow())
        now = 350L
        assertTrue(throttle.allow())
    }
}
