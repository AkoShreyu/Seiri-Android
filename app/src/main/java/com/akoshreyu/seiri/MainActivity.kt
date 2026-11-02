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
                SeiriTheme {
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
