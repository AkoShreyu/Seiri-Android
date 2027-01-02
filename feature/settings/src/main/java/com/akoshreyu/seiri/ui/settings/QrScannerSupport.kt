/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.settings

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

internal enum class QrAvailability {
    Ready,
    NeedsDownload,
    Unavailable,
}

/**
 * Checks Google Play Services and the unbundled ML Kit barcode scanner module.
 * When Play Services is present but the module is missing, [installAndScan] downloads it
 * before launching the scanner. On devices without Play Services, callers keep the button
 * visible and show an explanatory message only when tapped.
 */
internal object QrScannerSupport {
    fun checkAvailability(context: Context, onResult: (QrAvailability) -> Unit) {
        val playStatus = runCatching {
            GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context)
        }.getOrElse { ConnectionResult.SERVICE_MISSING }
        if (playStatus != ConnectionResult.SUCCESS) {
            onResult(QrAvailability.Unavailable)
            return
        }
        runCatching {
            val scanner = GmsBarcodeScanning.getClient(context)
            ModuleInstall.getClient(context)
                .areModulesAvailable(scanner)
                .addOnSuccessListener { response ->
                    onResult(if (response.areModulesAvailable()) QrAvailability.Ready else QrAvailability.NeedsDownload)
                }
                .addOnFailureListener {
                    onResult(QrAvailability.Unavailable)
                }
        }.onFailure {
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
        }.getOrElse { ConnectionResult.SERVICE_MISSING }
        if (playStatus != ConnectionResult.SUCCESS) {
            onFailed(UNAVAILABLE_MESSAGE)
            return
        }
        val scanner = runCatching { GmsBarcodeScanning.getClient(context) }.getOrNull()
        if (scanner == null) {
            onFailed(UNAVAILABLE_MESSAGE)
            return
        }
        val client = ModuleInstall.getClient(context)
        client.areModulesAvailable(scanner)
            .addOnSuccessListener { response ->
                if (response.areModulesAvailable()) {
                    scanQr(context, onScanned) { onFailed(FAILED_MESSAGE) }
                    return@addOnSuccessListener
                }
                onInstalling(true)
                val request = ModuleInstallRequest.newBuilder()
                    .addApi(scanner)
                    .build()
                client.installModules(request)
                    .addOnSuccessListener { installResponse ->
                        onInstalling(false)
                        if (installResponse.areModulesAlreadyInstalled()) {
                            scanQr(context, onScanned) { onFailed(FAILED_MESSAGE) }
                        } else {
                            // Play Services installs in background if not immediate; retry check cleanly.
                            checkAvailability(context) { next ->
                                if (next == QrAvailability.Ready) {
                                    scanQr(context, onScanned) { onFailed(FAILED_MESSAGE) }
                                } else {
                                    onFailed("Downloading Google Play Services QR scanner module. Try again in a moment, or enter the code manually.")
                                }
                            }
                        }
                    }
                    .addOnFailureListener {
                        onInstalling(false)
                        onFailed(UNAVAILABLE_MESSAGE)
                    }
            }
            .addOnFailureListener {
                onFailed(UNAVAILABLE_MESSAGE)
            }
    }

    fun scanQr(
        context: Context,
        onScanned: (String) -> Unit,
        onUnavailableOrFailed: () -> Unit,
    ) {
        runCatching {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .enableAutoZoom()
                .build()
            GmsBarcodeScanning.getClient(context, options)
                .startScan()
                .addOnSuccessListener { barcode ->
                    val raw = barcode.rawValue
                    if (!raw.isNullOrBlank()) {
                        onScanned(raw)
                    }
                }
                .addOnFailureListener {
                    onUnavailableOrFailed()
                }
        }.onFailure {
            onUnavailableOrFailed()
        }
    }

    const val UNAVAILABLE_MESSAGE =
        "QR scanning requires Google Play Services on this device. Enter the PC IP and 6-digit code manually, or paste the pairing link."
    private const val FAILED_MESSAGE =
        "Could not start the QR scanner. Enter the PC IP and 6-digit code manually, or paste the pairing link."
}
