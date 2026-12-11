/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.di

import android.content.Intent
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.SeiriApplication
import com.akoshreyu.seiri.bridge.BridgeJobWorker
import com.akoshreyu.seiri.bridge.BridgeNotificationReceiver
import com.akoshreyu.seiri.bridge.BridgeRetryHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SeiriWorkerWiringTest {

    @Test
    fun applicationWiresBridgeContainerAndNotificationRetryHost() {
        val app = ApplicationProvider.getApplicationContext<SeiriApplication>()
        assertNotNull(app.container.bridge)
        assertTrue(app is BridgeRetryHost)

        val factory = SeiriWorkerFactory(app.container.repository, app.container.bridge, app.container.updater)
        assertNotNull(factory)
        assertEquals("seiri-bridge-job-42", BridgeJobWorker.uniqueWorkName("job-42"))
    }

    @Test
    fun notificationReceiverInvokesRetryHostWithJobId() {
        val app = ApplicationProvider.getApplicationContext<SeiriApplication>()
        val latch = CountDownLatch(1)
        var retriedId: String? = null
        val hostApp = object : ContextWrapper(app), BridgeRetryHost {
            override fun getApplicationContext() = this
            override suspend fun retryBridgeJob(localJobId: String) {
                retriedId = localJobId
                latch.countDown()
            }
        }
        val intent = Intent(hostApp, BridgeNotificationReceiver::class.java).apply {
            action = BridgeNotificationReceiver.ACTION_RETRY_FAILED
            putExtra(BridgeNotificationReceiver.EXTRA_LOCAL_JOB_ID, "local-99")
        }
        BridgeNotificationReceiver().onReceive(hostApp, intent)
        assertTrue(latch.await(5, TimeUnit.SECONDS))
        assertEquals("local-99", retriedId)
    }
}
