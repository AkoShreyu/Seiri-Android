/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface UpdateInstallEvent {
    data class PendingUserAction(val confirmIntent: Intent) : UpdateInstallEvent
    data object Succeeded : UpdateInstallEvent
    data class Failed(val message: String) : UpdateInstallEvent
}

object UpdateInstallEvents {
    private val _events = MutableSharedFlow<UpdateInstallEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UpdateInstallEvent> = _events.asSharedFlow()

    fun emit(event: UpdateInstallEvent) {
        _events.tryEmit(event)
    }
}

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                if (confirmIntent != null) {
                    UpdateInstallEvents.emit(UpdateInstallEvent.PendingUserAction(confirmIntent))
                } else {
                    UpdateInstallEvents.emit(UpdateInstallEvent.Failed("Missing install confirmation intent."))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                UpdateInstallEvents.emit(UpdateInstallEvent.Succeeded)
            }
            else -> {
                UpdateInstallEvents.emit(UpdateInstallEvent.Failed(formatInstallFailure(status, statusMessage)))
            }
        }
    }

    companion object {
        internal fun formatInstallFailure(status: Int, extraMessage: String?): String = when (status) {
            PackageInstaller.STATUS_FAILURE_ABORTED -> "Install was cancelled."
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "Install was blocked by the system."
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "Update conflicts with an existing install (check signing key)."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "Update package is incompatible with this device."
            PackageInstaller.STATUS_FAILURE_INVALID -> "Update package is invalid or corrupted."
            PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage space to install update."
            else -> extraMessage?.takeIf { it.isNotBlank() } ?: "Install failed (status $status)."
        }
    }
}
