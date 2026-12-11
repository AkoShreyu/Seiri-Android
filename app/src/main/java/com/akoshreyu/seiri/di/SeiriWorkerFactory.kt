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
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.akoshreyu.seiri.bridge.BridgeController
import com.akoshreyu.seiri.bridge.BridgeJobWorker
import com.akoshreyu.seiri.data.FileJobWorker
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.update.UpdateController
import com.akoshreyu.seiri.data.update.UpdateDownloadWorker

/** Builds [FileJobWorker], [BridgeJobWorker], and [UpdateDownloadWorker] with the app container's dependencies. */
class SeiriWorkerFactory(
    private val repository: MediaRepository,
    private val bridge: BridgeController,
    private val updater: UpdateController,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        FileJobWorker::class.java.name -> FileJobWorker(appContext, workerParameters, repository)
        BridgeJobWorker::class.java.name -> BridgeJobWorker(appContext, workerParameters, bridge)
        UpdateDownloadWorker::class.java.name -> UpdateDownloadWorker(
            context = appContext,
            params = workerParameters,
            httpClient = updater.httpClient,
            apkVerifier = updater.apkVerifier,
            installedVersionProvider = {
                runCatching {
                    appContext.packageManager.getPackageInfo(
                        appContext.packageName,
                        android.content.pm.PackageManager.PackageInfoFlags.of(0),
                    ).versionName
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "0.6.0"
            },
        )
        else -> null
    }
}
