/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.di

import android.content.Context
import com.akoshreyu.seiri.bridge.BridgeController
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.ui.SeiriGraph

class AppContainer(context: Context) : SeiriGraph {
    val appContext: Context = context.applicationContext
    override val preferences = UserPreferences(appContext)
    override val repository = MediaRepository(appContext, preferences)
    override val bridge = BridgeController(appContext, preferences, repository)
}
