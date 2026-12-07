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
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Checks whether Google Play Services AND the unbundled barcode scanner module are
 * already available on this device. When false (no Play Services or module not downloaded yet),
 * callers must hide the Scan QR button and fall back to manual entry without failing.
 */
internal object QrScannerSupport {
    fun checkReady(context: Context, onResult: (Boolean) -> Unit) {
        val playStatus = runCatching {
            GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context)
        }.getOrElse { ConnectionResult.SERVICE_MISSING }
        if (playStatus != ConnectionResult.SUCCESS) {
            onResult(false)
            return
        }
        runCatching {
            val scanner = GmsBarcodeScanning.getClient(context)
            ModuleInstall.getClient(context)
                .areModulesAvailable(scanner)
                .addOnSuccessListener { response ->
                    onResult(response.areModulesAvailable())
                }
                .addOnFailureListener {
                    onResult(false)
                }
        }.onFailure {
            onResult(false)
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
}
