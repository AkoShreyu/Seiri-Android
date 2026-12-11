/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.update

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.text.format.Formatter
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.akoshreyu.seiri.data.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class UpdateDownloadWorker(
    context: Context,
    params: WorkerParameters,
    private val httpClient: UpdateHttpClient,
    private val apkVerifier: ApkVerifier,
    private val installedVersionProvider: () -> String,
) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val versionName = inputData.getString(KEY_VERSION_NAME).orEmpty()
        return buildForegroundInfo(versionName, downloaded = 0L, total = -1L, verifying = false)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val apkUrl = inputData.getString(KEY_APK_URL)
        val shaUrl = inputData.getString(KEY_SHA256_URL)
        val apkName = inputData.getString(KEY_APK_NAME)
        val versionName = inputData.getString(KEY_VERSION_NAME)
        val expectedBytes = inputData.getLong(KEY_APK_SIZE, -1L)

        if (apkUrl.isNullOrBlank() || shaUrl.isNullOrBlank() || apkName.isNullOrBlank() || versionName.isNullOrBlank()) {
            return@withContext Result.failure(workDataOf(KEY_ERROR_MESSAGE to "Missing update download metadata."))
        }

        val updatesDir = File(applicationContext.cacheDir, UPDATES_DIR).apply { mkdirs() }
        cleanStaleFiles(updatesDir)
        val partFile = File(updatesDir, "$apkName.part")
        val targetFile = File(updatesDir, apkName)

        try {
            promoteForeground(versionName, 0L, expectedBytes, verifying = false)
            val userAgent = "Seiri-Android/${installedVersionProvider()}"
            val shaResponse = httpClient.getText(url = shaUrl, userAgent = userAgent, maxBytes = 4096)
            if (shaResponse.statusCode !in 200..299) {
                return@withContext Result.failure(
                    workDataOf(KEY_ERROR_MESSAGE to "Couldn't download checksum (HTTP ${shaResponse.statusCode})."),
                )
            }

            var lastNotifAt = 0L
            httpClient.downloadToFile(
                url = apkUrl,
                destination = partFile,
                userAgent = userAgent,
                onProgress = { downloaded, total ->
                    val effectiveTotal = if (total > 0L) total else expectedBytes
                    setProgressAsync(
                        workDataOf(
                            KEY_PROGRESS_BYTES to downloaded,
                            KEY_PROGRESS_TOTAL to effectiveTotal,
                        ),
                    )
                    val now = System.currentTimeMillis()
                    if (now - lastNotifAt >= 300L) {
                        lastNotifAt = now
                        updateNotificationIfAllowed(versionName, downloaded, effectiveTotal, verifying = false)
                    }
                },
                isCancelled = { isStopped },
            )

            if (isStopped) {
                partFile.delete()
                return@withContext Result.failure()
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }

            promoteForeground(versionName, targetFile.length(), targetFile.length(), verifying = true)
            when (val verified = apkVerifier.verify(targetFile, shaResponse.body)) {
                is ApkVerifyResult.Ok -> Result.success(workDataOf(KEY_APK_PATH to targetFile.absolutePath))
                is ApkVerifyResult.Failed -> {
                    targetFile.delete()
                    Result.failure(workDataOf(KEY_ERROR_MESSAGE to verified.message))
                }
            }
        } catch (cancelled: CancellationException) {
            partFile.delete()
            targetFile.delete()
            throw cancelled
        } catch (error: Exception) {
            partFile.delete()
            targetFile.delete()
            Log.w(TAG, "Update download failed", error)
            val msg = error.message?.takeIf { it.isNotBlank() } ?: "Update download failed."
            Result.failure(workDataOf(KEY_ERROR_MESSAGE to msg))
        }
    }

    private fun cleanStaleFiles(dir: File) {
        dir.listFiles()?.forEach { file ->
            if (file.isFile) file.delete()
        }
    }

    private suspend fun promoteForeground(versionName: String, downloaded: Long, total: Long, verifying: Boolean) {
        if (!canNotify()) return
        try {
            setForeground(buildForegroundInfo(versionName, downloaded, total, verifying))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w(TAG, "Update foreground notification was not posted", error)
        }
    }

    private fun updateNotificationIfAllowed(versionName: String, downloaded: Long, total: Long, verifying: Boolean) {
        if (!canNotify()) return
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildForegroundInfo(versionName, downloaded, total, verifying).notification)
    }

    private fun buildForegroundInfo(versionName: String, downloaded: Long, total: Long, verifying: Boolean): ForegroundInfo {
        ensureChannel()
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val title = applicationContext.getString(R.string.update_notif_title, versionName)
        val text = when {
            verifying -> applicationContext.getString(R.string.update_notif_verifying)
            downloaded > 0L && total > 0L -> applicationContext.getString(
                R.string.update_notif_progress,
                Formatter.formatShortFileSize(applicationContext, downloaded),
                Formatter.formatShortFileSize(applicationContext, total),
            )
            else -> applicationContext.getString(R.string.update_notif_starting)
        }

        val builder = Notification.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_seiri)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    applicationContext.getString(R.string.job_cancel),
                    cancelIntent,
                ).build(),
            )
        if (verifying) {
            builder.setProgress(0, 0, true)
        } else if (total > 0L) {
            val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
            builder.setProgress(100, pct, false)
        } else {
            builder.setProgress(0, 0, true)
        }

        return ForegroundInfo(
            NOTIFICATION_ID,
            builder.build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private fun ensureChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            applicationContext.getString(R.string.update_notif_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
    }

    private fun canNotify(): Boolean =
        ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        const val UNIQUE_WORK_NAME = "seiri-app-update-download"
        const val UPDATES_DIR = "updates"
        const val KEY_APK_URL = "apk_url"
        const val KEY_SHA256_URL = "sha256_url"
        const val KEY_APK_NAME = "apk_name"
        const val KEY_VERSION_NAME = "version_name"
        const val KEY_APK_SIZE = "apk_size"
        const val KEY_PROGRESS_BYTES = "progress_bytes"
        const val KEY_PROGRESS_TOTAL = "progress_total"
        const val KEY_APK_PATH = "apk_path"
        const val KEY_ERROR_MESSAGE = "error_message"

        private const val CHANNEL_ID = "seiri_updates"
        private const val NOTIFICATION_ID = 73
        private const val TAG = "SeiriUpdater"
    }
}
