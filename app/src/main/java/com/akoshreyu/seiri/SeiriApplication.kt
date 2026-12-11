/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.gif.AnimatedImageDecoder
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import androidx.work.Configuration
import androidx.work.WorkManager
import com.akoshreyu.seiri.bridge.BridgeRetryHost
import com.akoshreyu.seiri.di.AppContainer
import com.akoshreyu.seiri.di.SeiriWorkerFactory
import com.akoshreyu.seiri.ui.MediaStoreThumbFetcher

class SeiriApplication : Application(), SingletonImageLoader.Factory, BridgeRetryHost {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build(),
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder().detectAll().penaltyLog().build(),
            )
        }
        container = AppContainer(this)
        // The manifest removes WorkManagerInitializer so this is the first init on device.
        // Robolectric still runs that initializer from the library manifest; do not init twice.
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(
                this,
                Configuration.Builder()
                    .setWorkerFactory(SeiriWorkerFactory(container.repository, container.bridge, container.updater))
                    .build(),
            )
        }
    }

    override suspend fun retryBridgeJob(localJobId: String) {
        container.bridge.retryFailed(localJobId)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .crossfade(false)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("seiri_image_cache"))
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }
            .components {
                add(MediaStoreThumbFetcher.Factory(context))
                add(VideoFrameDecoder.Factory())
                add(AnimatedImageDecoder.Factory())
            }
            .build()
    }
}
