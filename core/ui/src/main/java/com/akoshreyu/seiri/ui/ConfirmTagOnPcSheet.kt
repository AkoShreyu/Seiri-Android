/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akoshreyu.seiri.bridge.BridgePolicy
import com.akoshreyu.seiri.bridge.BridgeSelectionSummary
import com.akoshreyu.seiri.bridge.PairedPc
import com.akoshreyu.seiri.bridge.PcLiveStatus
import com.akoshreyu.seiri.bridge.PlanJobResult
import com.akoshreyu.seiri.data.ActionPrompt
import com.akoshreyu.seiri.data.FileSize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun ConfirmTagOnPcSheet(
    prompt: ActionPrompt.ConfirmTagOnPc,
    onDismiss: () -> Unit,
    onStarted: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val graph = LocalSeiriGraph.current
    val bridge = graph.bridge
    val preferences = graph.preferences
    val scope = rememberCoroutineScope()

    val pcs by bridge.pairedPcs.collectAsStateWithLifecycle()
    val pcStatuses by bridge.pcStatuses.collectAsStateWithLifecycle()

    var summary by remember(prompt) { mutableStateOf<BridgeSelectionSummary?>(null) }
    var previousAlbumModelSig by remember(prompt) { mutableStateOf<String?>(null) }
    var estimatedProxyBytes by remember(prompt) { mutableLongStateOf(0L) }
    var selectedPcId by remember(prompt) { mutableStateOf<String?>(null) }
    var policy by remember(prompt) { mutableStateOf(BridgePolicy.MERGE) }
    var wifiOnly by remember(prompt) { mutableStateOf(true) }
    var chargingOnly by remember(prompt) { mutableStateOf(false) }
    var backupEnabled by remember(prompt) { mutableStateOf(false) }
    var starting by remember(prompt) { mutableStateOf(false) }

    val startAction: () -> Unit = {
        val currentSummary = summary
        val pcId = selectedPcId
        if (currentSummary == null || pcId == null) {
            starting = false
        } else {
            starting = true
            scope.launch {
                val res = bridge.startJob(
                    imageIds = currentSummary.imageIds,
                    pcId = pcId,
                    albumPath = currentSummary.albumPath,
                    albumName = currentSummary.albumName,
                    policy = policy,
                    wifiOnly = wifiOnly,
                    chargingOnly = chargingOnly,
                    backupEnabled = backupEnabled && (pcStatuses[pcId]?.backupAllowed != false),
                )
                starting = false
                when (res) {
                    is PlanJobResult.Planned -> {
                        onStarted()
                        onDismiss()
                    }
                    is PlanJobResult.Rejected -> {
                        onMessage(res.message)
                        onDismiss()
                    }
                }
            }
        }
    }
    val launchTagJob = rememberUpdatedState(startAction)

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // Start from the permission result, granted or denied: the worker runs either way.
        launchTagJob.value.invoke()
    }

    DisposableEffect(Unit) {
        bridge.startDiscovery()
        onDispose { bridge.stopDiscovery() }
    }

    LaunchedEffect(prompt) {
        policy = preferences.bridgeRetagPolicy.first()
        wifiOnly = preferences.bridgeWifiOnly.first()
        chargingOnly = preferences.bridgeChargingOnly.first()
        backupEnabled = bridge.isAlbumBackupEnabled(prompt.albumPath)
        previousAlbumModelSig = bridge.lastModelSigForAlbum(prompt.albumPath)
        val computed = bridge.summarizeSelection(prompt.ids, prompt.albumPath, prompt.albumName)
        summary = computed
        estimatedProxyBytes = computed.estimatedProxyBytes
        launch { bridge.refreshAllPcStatuses() }
        if (computed.imageIds.isNotEmpty()) {
            val refined = bridge.estimateProxyBytes(computed.imageIds)
            if (refined > 0L) estimatedProxyBytes = refined
        }
    }

    LaunchedEffect(pcs) {
        if (selectedPcId == null || pcs.none { it.bridgeId == selectedPcId }) {
            selectedPcId = (pcs.firstOrNull { it.isDefault } ?: pcs.firstOrNull())?.bridgeId
        }
    }

    ConfirmTagOnPcSheetContent(
        albumName = prompt.albumName,
        summary = summary,
        estimatedProxyBytes = estimatedProxyBytes,
        pcs = pcs,
        selectedPcId = selectedPcId,
        pcStatuses = pcStatuses,
        previousAlbumModelSig = previousAlbumModelSig,
        policy = policy,
        wifiOnly = wifiOnly,
        chargingOnly = chargingOnly,
        backupEnabled = backupEnabled,
        starting = starting,
        notificationPermissionGranted = {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        },
        onRequestNotificationPermission = {
            starting = true
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        onSelectPc = { selectedPcId = it },
        onPolicyChange = { policy = it },
        onWifiOnlyChange = { wifiOnly = it },
        onChargingOnlyChange = { chargingOnly = it },
        onBackupEnabledChange = { backupEnabled = it },
        onDismiss = onDismiss,
        onStart = { launchTagJob.value.invoke() },
    )
}

/**
 * POST_NOTIFICATIONS is optional for the data-sync worker. When it is missing, ask first and
 * start the job from the permission result, granted or denied. Do not start in the same click.
 */
internal fun tagOnPcStartClick(
    notificationPermissionGranted: Boolean,
    requestPermission: () -> Unit,
    startJob: () -> Unit,
) {
    if (notificationPermissionGranted) startJob() else requestPermission()
}

@Composable
fun ConfirmTagOnPcSheetContent(
    albumName: String,
    summary: BridgeSelectionSummary?,
    estimatedProxyBytes: Long,
    pcs: List<PairedPc>,
    selectedPcId: String?,
    pcStatuses: Map<String, PcLiveStatus>,
    previousAlbumModelSig: String? = null,
    policy: String,
    wifiOnly: Boolean,
    chargingOnly: Boolean,
    backupEnabled: Boolean = false,
    starting: Boolean,
    notificationPermissionGranted: () -> Boolean = { true },
    onRequestNotificationPermission: () -> Unit = {},
    onSelectPc: (String) -> Unit,
    onPolicyChange: (String) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onChargingOnlyChange: (Boolean) -> Unit,
    onBackupEnabledChange: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    onStart: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedPc = pcs.firstOrNull { it.bridgeId == selectedPcId } ?: pcs.firstOrNull()
    val liveStatus = selectedPc?.let { pcStatuses[it.bridgeId] }
    var pcMenuOpen by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { if (!starting) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Tag on PC",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // Target PC selector / status
            if (selectedPc == null) {
                Text(
                    text = "No PC paired. Pair your PC in Settings -> Tag on PC.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                val onlineLabel = when {
                    selectedPc.revoked || liveStatus?.revoked == true -> "Revoked on PC — re-pair needed"
                    liveStatus == null -> "Checking connection…"
                    liveStatus.online -> if (liveStatus.taggerReady) "Online" else "Online (no model enabled on PC)"
                    else -> "Offline (job will wait until reachable)"
                }
                Box {
                    OutlinedButton(
                        onClick = { if (pcs.size > 1) pcMenuOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedPc.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${selectedPc.lastHost}:${selectedPc.lastPort} · $onlineLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selectedPc.revoked || liveStatus?.revoked == true) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        if (pcs.size > 1) {
                            Icon(Icons.Outlined.ArrowDropDown, contentDescription = "Select PC")
                        }
                    }
                    DropdownMenu(expanded = pcMenuOpen, onDismissRequest = { pcMenuOpen = false }) {
                        val sortedPcs = remember(pcs, pcStatuses) {
                            pcs.sortedWith(
                                compareByDescending<PairedPc> { pcStatuses[it.bridgeId]?.online == true }
                                    .thenByDescending { it.isDefault }
                                    .thenBy { it.name.lowercase() },
                            )
                        }
                        sortedPcs.forEach { pc ->
                            val st = pcStatuses[pc.bridgeId]
                            val tag = when {
                                pc.revoked || st?.revoked == true -> "Revoked"
                                st?.online == true -> "Online"
                                else -> "Offline"
                            }
                            DropdownMenuItem(
                                text = { Text("${pc.name} (${pc.lastHost}) · $tag") },
                                onClick = {
                                    pcMenuOpen = false
                                    onSelectPc(pc.bridgeId)
                                },
                            )
                        }
                    }
                }
                val liveModel = liveStatus?.modelSig
                if (!liveModel.isNullOrBlank() && !previousAlbumModelSig.isNullOrBlank() && liveModel != previousAlbumModelSig) {
                    Text(
                        text = "Model changed: $liveModel (previous job used $previousAlbumModelSig)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }

            if (summary == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val imageCount = summary.imageIds.size
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "$albumName · " + pluralStringResource(R.plurals.item_count, imageCount, imageCount).replace("item", "image"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (summary.skippedVideos > 0) {
                        Text(
                            text = "${summary.skippedVideos} videos skipped",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (summary.alreadyTaggedCount > 0) {
                        Text(
                            text = "${summary.alreadyTaggedCount} already have tags",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (policy == BridgePolicy.REPLACE) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Text(
                        text = "Originals: ${FileSize.format(summary.totalOrigBytes)} · Estimated upload: ~${FileSize.format(estimatedProxyBytes)} (448 px cache PNGs; originals stay untouched)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Re-tag policy override for this job
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (policy == BridgePolicy.REPLACE) {
                            "Existing tag files will be replaced."
                        } else {
                            "New tags will be merged with existing hand-edited tags."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (policy == BridgePolicy.REPLACE && summary.alreadyTaggedCount > 0) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = policy != BridgePolicy.REPLACE,
                            onClick = { onPolicyChange(BridgePolicy.MERGE) },
                            label = { Text("Merge") },
                        )
                        FilterChip(
                            selected = policy == BridgePolicy.REPLACE,
                            onClick = { onPolicyChange(BridgePolicy.REPLACE) },
                            label = { Text("Replace") },
                        )
                    }
                }

                Text(
                    text = "Note: Danbooru taggers are trained on illustrations/art and may mis-tag camera photos. Animated GIF/WebP/AVIF tag the first frame.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Wi-Fi only", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = wifiOnly, onCheckedChange = onWifiOnlyChange)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Only while charging", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = chargingOnly, onCheckedChange = onChargingOnlyChange)
                }
                val backupBlockedOnPc = liveStatus != null && !liveStatus.backupAllowed
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Back up originals to PC", style = MaterialTheme.typography.bodyMedium)
                        if (backupBlockedOnPc) {
                            Text(
                                text = "Backups are off in Seiri Bridge settings on ${selectedPc.name}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (backupEnabled) {
                            Text(
                                text = "Uploads untouched originals after tagging finishes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = backupEnabled && !backupBlockedOnPc,
                        enabled = !backupBlockedOnPc,
                        onCheckedChange = onBackupEnabledChange,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            val canStart = !starting &&
                summary != null &&
                summary.imageIds.isNotEmpty() &&
                selectedPc != null &&
                !selectedPc.revoked &&
                liveStatus?.revoked != true
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                TextButton(enabled = !starting, onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    enabled = canStart,
                    onClick = {
                        tagOnPcStartClick(
                            notificationPermissionGranted = notificationPermissionGranted(),
                            requestPermission = onRequestNotificationPermission,
                            startJob = onStart,
                        )
                    },
                ) {
                    Text(if (starting) "Starting…" else "Start")
                }
            }
        }
    }
}
