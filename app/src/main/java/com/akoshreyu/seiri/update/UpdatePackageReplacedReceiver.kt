/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.akoshreyu.seiri.data.R as DataR
import com.akoshreyu.seiri.data.update.UpdateInstaller

/**
 * Relaunches Seiri after an in-app update completes. On Android 15+ where background
 * Activity launches can be restricted by the OS, also posts a high-priority notification
 * so the user gets an instant one-tap relaunch fallback.
 */
class UpdatePackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val prefs = context.getSharedPreferences(UpdateInstaller.PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(UpdateInstaller.KEY_PENDING_AUTO_RELAUNCH, false)) return
        prefs.edit().putBoolean(UpdateInstaller.KEY_PENDING_AUTO_RELAUNCH, false).apply()

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        } ?: return

        runCatching { context.startActivity(launchIntent) }

        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "App updates",
                NotificationManager.IMPORTANCE_HIGH,
            )
            nm.createNotificationChannel(channel)
            val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
            val pending = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(DataR.drawable.ic_stat_seiri)
                .setContentTitle(if (version.isNotEmpty()) "Updated to Seiri v$version" else "Seiri updated")
                .setContentText("Tap to reopen the app.")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
        }
    }

    private companion object {
        const val CHANNEL_ID = "seiri_app_updates"
        const val NOTIFICATION_ID = 7402
    }
}
