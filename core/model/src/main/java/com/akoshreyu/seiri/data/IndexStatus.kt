/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

data class IndexStatus(
    val indexed: Int,
    val total: Int,
    val running: Boolean,
    val firstScan: Boolean,
) {
    val showLine: Boolean get() = firstScan && running && total > 0

    companion object {
        val Idle = IndexStatus(indexed = 0, total = 0, running = false, firstScan = false)
    }
}
