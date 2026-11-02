package com.akoshreyu.seiri

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.akoshreyu.seiri.di.AppContainer
import com.akoshreyu.seiri.ui.LocalAppContainer
import com.akoshreyu.seiri.ui.SeiriNavHost
import com.akoshreyu.seiri.ui.SeiriTheme

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container = (application as SeiriApplication).container
        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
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
