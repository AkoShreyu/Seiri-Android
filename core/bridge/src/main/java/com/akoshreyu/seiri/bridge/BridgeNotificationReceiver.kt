/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

interface BridgeRetryHost {
    suspend fun retryBridgeJob(localJobId: String)
}

class BridgeNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RETRY_FAILED) return
        val localJobId = intent.getStringExtra(EXTRA_LOCAL_JOB_ID) ?: return
        context.getSystemService(NotificationManager::class.java)?.cancel(DONE_NOTIFICATION_ID)
        val host = context.applicationContext as? BridgeRetryHost ?: return
        val pending: PendingResult? = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                host.retryBridgeJob(localJobId)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        const val ACTION_RETRY_FAILED = "com.akoshreyu.seiri.bridge.ACTION_RETRY_FAILED"
        const val EXTRA_LOCAL_JOB_ID = "local_job_id"
        private const val DONE_NOTIFICATION_ID = 82
    }
}
