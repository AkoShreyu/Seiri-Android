package com.akoshreyu.seiri.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.akoshreyu.seiri.di.AppContainer

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer is not provided")
}
