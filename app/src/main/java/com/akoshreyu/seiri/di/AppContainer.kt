package com.akoshreyu.seiri.di

import android.content.Context
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val preferences = UserPreferences(appContext)
    val repository = MediaRepository(appContext, preferences)
}
