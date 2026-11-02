/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

/** True while this scan is filling an empty library, or the initial index was never stored. */
internal fun isFirstLibraryScan(databaseEmpty: Boolean, markedComplete: Boolean): Boolean =
    databaseEmpty || !markedComplete

/** The pre-permission scan must not record the initial index as finished. */
internal fun shouldStoreInitialIndex(storageGranted: Boolean): Boolean = storageGranted
