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

/** Builds [FileJobWorker] and [BridgeJobWorker] with the app container's dependencies. */
class SeiriWorkerFactory(
    private val repository: MediaRepository,
    private val bridge: BridgeController,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        FileJobWorker::class.java.name -> FileJobWorker(appContext, workerParameters, repository)
        BridgeJobWorker::class.java.name -> BridgeJobWorker(appContext, workerParameters, bridge)
        else -> null
    }
}
