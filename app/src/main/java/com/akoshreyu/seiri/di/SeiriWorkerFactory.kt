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
import com.akoshreyu.seiri.data.FileJobWorker
import com.akoshreyu.seiri.data.MediaRepository

/** Builds [FileJobWorker] with the app container's repository. There is no Hilt graph. */
class SeiriWorkerFactory(
    private val repository: MediaRepository,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? {
        if (workerClassName != FileJobWorker::class.java.name) return null
        return FileJobWorker(appContext, workerParameters, repository)
    }
}
