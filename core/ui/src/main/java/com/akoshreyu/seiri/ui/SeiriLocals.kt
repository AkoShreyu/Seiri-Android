/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.akoshreyu.seiri.bridge.BridgeController
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.update.UpdateController

interface SeiriGraph {
    val repository: MediaRepository
    val preferences: UserPreferences
    val bridge: BridgeController
    val updater: UpdateController
}

val LocalSeiriGraph = staticCompositionLocalOf<SeiriGraph> {
    error("SeiriGraph is not provided")
}
