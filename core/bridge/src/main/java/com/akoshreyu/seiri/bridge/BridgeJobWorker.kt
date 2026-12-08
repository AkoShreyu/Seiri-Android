/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException

/**
 * WorkManager foreground worker running PC tagging jobs (`FOREGROUND_SERVICE_TYPE_DATA_SYNC`),
 * modelled directly on [com.akoshreyu.seiri.data.FileJobWorker].
 */
class BridgeJobWorker(
    context: Context,
    params: WorkerParameters,
    private val controller: BridgeController,
) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val albumName = inputData.getString(KEY_ALBUM_NAME).orEmpty().ifBlank { "Photos" }
        val total = inputData.getInt(KEY_TOTAL, 1).coerceAtLeast(1)
        return foregroundNotification(
            EngineNotificationProgress(
                albumName = albumName,
                phaseText = "Starting",
                done = 0,
                total = total,
                waitingFor = null,
            ),
        )
    }

    override suspend fun doWork(): Result {
        val localJobId = inputData.getString(KEY_LOCAL_JOB_ID)
        if (localJobId.isNullOrBlank()) return Result.failure()
        val albumName = inputData.getString(KEY_ALBUM_NAME).orEmpty().ifBlank { "Photos" }
        val total = inputData.getInt(KEY_TOTAL, 1).coerceAtLeast(1)

        showForeground(
            EngineNotificationProgress(
                albumName = albumName,
                phaseText = "Starting",
                done = 0,
                total = total,
                waitingFor = null,
            ),
        )

        return try {
            when (
                val outcome = controller.runJobInWorker(
                    localJobId = localJobId,
                    isStopped = { isStopped },
                    stopReason = { stopReason },
                    onProgress = { progress -> showForeground(progress) },
                )
            ) {
                is EngineOutcome.Finished -> {
                    notifyFinished(outcome.job.localJobId, outcome.job.albumName, outcome.job.taggedCount, outcome.job.failedCount, outcome.job.skippedCount, outcome.hadRetryableErrors)
                    Result.success()
                }
                EngineOutcome.PausedByUser,
                EngineOutcome.CancelledByUser -> Result.success()
                is EngineOutcome.RetryLater -> Result.retry()
                is EngineOutcome.Failed -> {
                    notifyError(outcome.message)
                    Result.failure()
                }
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w(TAG, "Bridge job worker failed", error)
            notifyError(error.message ?: "PC tagging failed")
            Result.failure()
        }
    }

    private suspend fun showForeground(progress: EngineNotificationProgress) {
        // A dataSync foreground service does not need POST_NOTIFICATIONS. The system hides
        // the notification when that permission is denied; skipping setForeground drops the worker.
        try {
            setForeground(foregroundNotification(progress))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w(TAG, "Foreground notification was not posted", error)
        }
    }

    private fun foregroundNotification(progress: EngineNotificationProgress): ForegroundInfo {
        ensureChannel()
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val openIntent = openStatusPendingIntent(requestCode = NOTIFICATION_ID)
        val contentText = when (val wait = progress.waitingFor) {
            "app" -> applicationContext.getString(R.string.bridge_notif_waiting, progress.albumName, "Seiri on PC is busy")
            "fullscreen" -> applicationContext.getString(R.string.bridge_notif_waiting, progress.albumName, "PC fullscreen paused")
            "model" -> applicationContext.getString(R.string.bridge_notif_waiting, progress.albumName, "Loading model on PC…")
            "thermal" -> applicationContext.getString(R.string.bridge_notif_waiting, progress.albumName, "Cooling down…")
            else -> applicationContext.getString(
                R.string.bridge_notif_progress,
                progress.albumName,
                progress.done,
                progress.total.coerceAtLeast(1),
            )
        }
        val builder = Notification.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(applicationContext.getString(R.string.bridge_notif_title))
            .setContentText(contentText)
            .setProgress(progress.total.coerceAtLeast(1), progress.done.coerceIn(0, progress.total.coerceAtLeast(1)), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    applicationContext.getString(R.string.bridge_notif_cancel),
                    cancelIntent,
                ).build(),
            )
        if (openIntent != null) builder.setContentIntent(openIntent)
        return ForegroundInfo(
            NOTIFICATION_ID,
            builder.build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private fun notifyFinished(
        localJobId: String,
        albumName: String,
        tagged: Int,
        failed: Int,
        skipped: Int,
        hasRetryable: Boolean,
    ) {
        if (!LocalNetworkPermission.canNotify(applicationContext)) return
        ensureChannel()
        val text = applicationContext.getString(R.string.bridge_notif_done_summary, albumName, tagged, failed, skipped)
        val builder = Notification.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(if (failed > 0) android.R.drawable.ic_dialog_alert else android.R.drawable.stat_sys_upload_done)
            .setContentTitle(applicationContext.getString(R.string.bridge_notif_done_title))
            .setContentText(text)
            .setAutoCancel(true)
        openStatusPendingIntent(requestCode = DONE_NOTIFICATION_ID)?.let { builder.setContentIntent(it) }
        if (hasRetryable) {
            val retryIntent = Intent(applicationContext, BridgeNotificationReceiver::class.java).apply {
                action = BridgeNotificationReceiver.ACTION_RETRY_FAILED
                putExtra(BridgeNotificationReceiver.EXTRA_LOCAL_JOB_ID, localJobId)
            }
            val retryPending = PendingIntent.getBroadcast(
                applicationContext,
                localJobId.hashCode(),
                retryIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                Notification.Action.Builder(
                    null,
                    applicationContext.getString(R.string.bridge_notif_retry_failed),
                    retryPending,
                ).build(),
            )
        }
        applicationContext.getSystemService(NotificationManager::class.java)
            ?.notify(DONE_NOTIFICATION_ID, builder.build())
    }

    private fun notifyError(message: String) {
        if (!LocalNetworkPermission.canNotify(applicationContext)) return
        ensureChannel()
        val builder = Notification.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(applicationContext.getString(R.string.bridge_notif_title))
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setAutoCancel(true)
        openStatusPendingIntent(requestCode = DONE_NOTIFICATION_ID)?.let { builder.setContentIntent(it) }
        applicationContext.getSystemService(NotificationManager::class.java)
            ?.notify(DONE_NOTIFICATION_ID, builder.build())
    }

    private fun openStatusPendingIntent(requestCode: Int): PendingIntent? {
        val launch = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(BridgeController.EXTRA_OPEN_TAG_ON_PC, true)
            } ?: return null
        return PendingIntent.getActivity(
            applicationContext,
            requestCode,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            applicationContext.getString(R.string.bridge_job_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = applicationContext.getString(R.string.bridge_job_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val KEY_LOCAL_JOB_ID = "local_job_id"
        const val KEY_ALBUM_NAME = "album_name"
        const val KEY_TOTAL = "total"
        private const val CHANNEL_ID = "seiri_bridge_jobs"
        private const val NOTIFICATION_ID = 81
        private const val DONE_NOTIFICATION_ID = 82
        private const val TAG = "SeiriBridgeJob"

        fun uniqueWorkName(localJobId: String): String = "seiri-bridge-$localJobId"
    }
}
