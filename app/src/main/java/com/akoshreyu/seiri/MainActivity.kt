/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akoshreyu.seiri.di.AppContainer
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.SeiriNavHost
import com.akoshreyu.seiri.ui.SeiriTheme

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container = (application as SeiriApplication).container
        setContent {
            CompositionLocalProvider(LocalSeiriGraph provides container) {
                val palette by container.preferences.themePalette.collectAsStateWithLifecycle("system")
                val amoledBlack by container.preferences.amoledBlack.collectAsStateWithLifecycle(false)
                val themeMode by container.preferences.themeMode.collectAsStateWithLifecycle("system")
                val dynamicColor by container.preferences.dynamicColor.collectAsStateWithLifecycle(true)
                val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
                val isDark = when (themeMode) {
                    "light" -> false
                    "dark" -> true
                    else -> systemDark
                }
                SeiriTheme(darkTheme = isDark, palette = palette, amoledBlack = amoledBlack, dynamicColor = dynamicColor) {
                    SeiriNavHost()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.repository.onAppVisible()
    }

    override fun onStop() {
        container.repository.onAppHidden()
        super.onStop()
    }
}
