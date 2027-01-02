/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

internal enum class QrAvailability {
    Ready,
    NeedsDownload,
    Unavailable,
}

/**
 * Checks Google Play Services and the unbundled ML Kit barcode scanner module.
 * Always unwraps an Activity context, inspects actual GMS status codes, installs the module
 * with an [InstallStatusListener] when missing, and surfaces specific actionable errors.
 */
internal object QrScannerSupport {
    private const val TAG = "QrScannerSupport"

    private fun scannerOptions(): GmsBarcodeScannerOptions =
        GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext?.findActivity()
        else -> null
    }

    private fun createScanner(context: Context): GmsBarcodeScanner {
        val target = context.findActivity() ?: context
        return GmsBarcodeScanning.getClient(target, scannerOptions())
    }

    private fun playServicesError(status: Int): String = when (status) {
        ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED,
        ConnectionResult.SERVICE_UPDATING,
        -> "Google Play Services needs to update before QR scanning can be used."
        ConnectionResult.SERVICE_DISABLED ->
            "Google Play Services is disabled. Enable it to scan QR codes, or enter the code manually."
        else -> UNAVAILABLE_MESSAGE
    }

    private fun taskErrorMessage(error: Throwable): String {
        val statusCode = (error as? ApiException)?.statusCode
        Log.w(TAG, "QR scanner task failed (status=$statusCode): ${error.message}", error)
        return when (statusCode) {
            CommonStatusCodes.NETWORK_ERROR,
            CommonStatusCodes.TIMEOUT,
            -> "Network error while preparing the QR scanner. Check your connection or enter the code manually."
            CommonStatusCodes.API_NOT_CONNECTED,
            CommonStatusCodes.CONNECTION_SUSPENDED_DURING_CALL,
            -> "Google Play Services connection was interrupted. Please try again."
            CommonStatusCodes.DEVELOPER_ERROR ->
                "QR scanner is unavailable in this build. Enter the PC IP and 6-digit code manually."
            else -> FAILED_MESSAGE
        }
    }

    fun checkAvailability(context: Context, onResult: (QrAvailability) -> Unit) {
        val playStatus = runCatching {
            GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context)
        }.getOrElse {
            Log.w(TAG, "Play Services availability check threw", it)
            ConnectionResult.SERVICE_MISSING
        }
        if (playStatus != ConnectionResult.SUCCESS) {
            Log.w(TAG, "Play Services unavailable: status=$playStatus")
            onResult(QrAvailability.Unavailable)
            return
        }
        runCatching {
            val scanner = createScanner(context)
            val moduleClient = ModuleInstall.getClient(context.findActivity() ?: context)
            moduleClient.areModulesAvailable(scanner)
                .addOnSuccessListener { response ->
                    onResult(if (response.areModulesAvailable()) QrAvailability.Ready else QrAvailability.NeedsDownload)
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "areModulesAvailable failed", error)
                    onResult(QrAvailability.NeedsDownload)
                }
        }.onFailure { error ->
            Log.w(TAG, "createScanner/ModuleInstall threw", error)
            onResult(QrAvailability.Unavailable)
        }
    }

    fun installAndScan(
        context: Context,
        onInstalling: (Boolean) -> Unit,
        onScanned: (String) -> Unit,
        onFailed: (String) -> Unit,
    ) {
        val playStatus = runCatching {
            GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context)
        }.getOrElse {
            Log.w(TAG, "Play Services check threw in installAndScan", it)
            ConnectionResult.SERVICE_MISSING
        }
        if (playStatus != ConnectionResult.SUCCESS) {
            Log.w(TAG, "Play Services status in installAndScan: $playStatus")
            onFailed(playServicesError(playStatus))
            return
        }
        val scanner = runCatching { createScanner(context) }.getOrElse { error ->
            onFailed(taskErrorMessage(error))
            return
        }
        val client = ModuleInstall.getClient(context.findActivity() ?: context)
        client.areModulesAvailable(scanner)
            .addOnSuccessListener { response ->
                if (response.areModulesAvailable()) {
                    scanWithClient(scanner, onScanned) { err ->
                        onFailed(err?.let(::taskErrorMessage) ?: FAILED_MESSAGE)
                    }
                    return@addOnSuccessListener
                }
                onInstalling(true)
                var listenerRef: InstallStatusListener? = null
                val listener = InstallStatusListener { update ->
                    when (update.installState) {
                        ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED -> {
                            onInstalling(false)
                            listenerRef?.let { runCatching { client.unregisterListener(it) } }
                            scanWithClient(scanner, onScanned) { err ->
                                onFailed(err?.let(::taskErrorMessage) ?: FAILED_MESSAGE)
                            }
                        }
                        ModuleInstallStatusUpdate.InstallState.STATE_FAILED,
                        ModuleInstallStatusUpdate.InstallState.STATE_CANCELED,
                        -> {
                            onInstalling(false)
                            listenerRef?.let { runCatching { client.unregisterListener(it) } }
                            Log.w(TAG, "ModuleInstall failed: code=${update.errorCode}, state=${update.installState}")
                            onFailed(FAILED_MESSAGE)
                        }
                        else -> Unit
                    }
                }
                listenerRef = listener
                val request = ModuleInstallRequest.newBuilder()
                    .addApi(scanner)
                    .setListener(listener)
                    .build()
                client.installModules(request)
                    .addOnSuccessListener { installResponse ->
                        if (installResponse.areModulesAlreadyInstalled()) {
                            onInstalling(false)
                            runCatching { client.unregisterListener(listener) }
                            scanWithClient(scanner, onScanned) { err ->
                                onFailed(err?.let(::taskErrorMessage) ?: FAILED_MESSAGE)
                            }
                        }
                    }
                    .addOnFailureListener { error ->
                        onInstalling(false)
                        runCatching { client.unregisterListener(listener) }
                        onFailed(taskErrorMessage(error))
                    }
            }
            .addOnFailureListener { error ->
                // Try launching the scanner directly in case Play Services already bundles it
                // even when ModuleInstall is unsupported on this device.
                Log.w(TAG, "areModulesAvailable failed, attempting direct startScan", error)
                scanWithClient(scanner, onScanned) { scanErr ->
                    onFailed(taskErrorMessage(scanErr ?: error))
                }
            }
    }

    private fun scanWithClient(
        scanner: GmsBarcodeScanner,
        onScanned: (String) -> Unit,
        onFailed: (Throwable?) -> Unit,
    ) {
        runCatching {
            scanner.startScan()
                .addOnSuccessListener { barcode ->
                    val raw = barcode.rawValue
                    if (!raw.isNullOrBlank()) {
                        onScanned(raw)
                    }
                }
                .addOnFailureListener { error ->
                    onFailed(error)
                }
        }.onFailure { error ->
            onFailed(error)
        }
    }

    const val UNAVAILABLE_MESSAGE =
        "QR scanning requires Google Play Services on this device. Enter the PC IP and 6-digit code manually, or paste the pairing link."
    private const val FAILED_MESSAGE =
        "Could not start the QR scanner. Enter the PC IP and 6-digit code manually, or paste the pairing link."
}
