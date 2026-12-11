/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akoshreyu.seiri.bridge.BridgeController
import com.akoshreyu.seiri.di.AppContainer
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.SeiriNavHost
import com.akoshreyu.seiri.ui.SeiriTheme

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer
    private var openTagOnPcSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container = (application as SeiriApplication).container
        consumeTagOnPcExtra(intent)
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
                    SeiriNavHost(openTagOnPcSignal = openTagOnPcSignal)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeTagOnPcExtra(intent)
    }

    override fun onStart() {
        super.onStart()
        container.repository.onAppVisible()
        container.bridge.reconcileOnVisible()
        container.updater.checkOnStartIfDue()
        container.updater.onResumeFromUnknownSourcesSettings()
    }

    private fun consumeTagOnPcExtra(intent: Intent?) {
        if (intent?.getBooleanExtra(BridgeController.EXTRA_OPEN_TAG_ON_PC, false) == true) {
            intent.removeExtra(BridgeController.EXTRA_OPEN_TAG_ON_PC)
            openTagOnPcSignal++
        }
    }

    override fun onStop() {
        container.repository.onAppHidden()
        super.onStop()
    }
}
