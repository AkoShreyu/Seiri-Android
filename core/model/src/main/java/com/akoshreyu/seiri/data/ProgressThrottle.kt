/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

/**
 * Limits index-progress emissions to four per second.
 * The first call always passes. [force] publishes a trailing result that must not be dropped.
 */
class ProgressThrottle(
    private val minIntervalMillis: Long = 250L,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var lastEmitMillis: Long = Long.MIN_VALUE

    fun allow(force: Boolean = false): Boolean {
        val now = clock()
        if (!force && lastEmitMillis != Long.MIN_VALUE && now - lastEmitMillis < minIntervalMillis) {
            return false
        }
        lastEmitMillis = now
        return true
    }
}
