/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import kotlinx.coroutines.CancellationException

/**
 * Move or copy of more than one file. One file stays in-process and calls the same [FileActions.move]
 * and [FileActions.copy]. [isStopped] is checked before each file. The in-flight pair finishes,
 * including its rollback, before the loop stops.
 */
class FileJobWorker(
    context: Context,
    params: WorkerParameters,
    private val repository: MediaRepository,
) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val total = inputData.getLongArray(KEY_IDS)?.size ?: 1
        return info(0, total.coerceAtLeast(1), inputData.getBoolean(KEY_COPY, false))
    }

    override suspend fun doWork(): Result {
        val ids = inputData.getLongArray(KEY_IDS)?.toList().orEmpty()
        val dest = inputData.getString(KEY_DEST)
        if (dest.isNullOrBlank() || ids.isEmpty()) return Result.failure()
        val copy = inputData.getBoolean(KEY_COPY, false)
        val errors = ArrayList<FileActionError>()
        try {
            show(0, ids.size, copy)
            repository.cleanTemps(dest)
            for ((index, id) in ids.withIndex()) {
                if (isStopped) {
                    WorkManager.getInstance(applicationContext).cancelUniqueWork(NAME)
                    break
                }
                show(index, ids.size, copy)
                errors += repository.relocateOne(id, dest, copy).errors
            }
        } catch (error: Exception) {
            repository.cleanTemps(dest)
            if (error is CancellationException) throw error
            Log.w(TAG, "File job stopped", error)
            return Result.failure()
        }
        if (errors.isNotEmpty()) {
            notifyErrors(errors, copy)
            repository.publishJobMessage(ActionReport(errors).text())
        }
        return Result.success()
    }

    private suspend fun show(done: Int, total: Int, copy: Boolean) {
        if (!canNotify()) return
        try {
            setForeground(info(done, total, copy))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            // A denied notification or a background-start limit must not abort the files.
            Log.w(TAG, "Foreground notification was not posted", error)
        }
    }

    private fun info(done: Int, total: Int, copy: Boolean): ForegroundInfo {
        ensureChannel()
        val title = applicationContext.getString(if (copy) R.string.job_copying else R.string.job_moving)
        val cancel = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val notification = Notification.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentTitle(title)
            .setContentText(applicationContext.getString(R.string.job_progress, done, total))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    applicationContext.getString(R.string.job_cancel),
                    cancel,
                ).build(),
            )
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private fun notifyErrors(errors: List<FileActionError>, copy: Boolean) {
        if (!canNotify()) return
        ensureChannel()
        val text = ActionReport(errors).text()
        val notification = Notification.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(applicationContext.getString(if (copy) R.string.job_copying else R.string.job_moving))
            .setContentText(applicationContext.getString(R.string.job_errors))
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(ERROR_NOTIFICATION_ID, notification)
    }

    private fun ensureChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            applicationContext.getString(R.string.job_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
    }

    private fun canNotify(): Boolean =
        ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        const val NAME = "seiri-file-job"
        const val KEY_IDS = "ids"
        const val KEY_DEST = "dest"
        const val KEY_COPY = "copy"
        const val CHUNK = 400
        private const val CHANNEL_ID = "seiri_file_jobs"
        private const val NOTIFICATION_ID = 71
        private const val ERROR_NOTIFICATION_ID = 72
        private const val TAG = "SeiriFileJob"
    }
}
