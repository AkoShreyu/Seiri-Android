/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

/** Tag overlay for one MediaStore row. Absent from the map means the index has not seen it yet. */
data class TagBadge(
    val tagCount: Int,
    val hasSidecar: Boolean,
)
