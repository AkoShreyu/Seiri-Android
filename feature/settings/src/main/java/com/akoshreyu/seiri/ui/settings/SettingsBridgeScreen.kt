/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akoshreyu.seiri.bridge.BridgeContract
import com.akoshreyu.seiri.bridge.BridgeJobPlanner
import com.akoshreyu.seiri.bridge.BridgePolicy
import com.akoshreyu.seiri.bridge.BridgeQrParser
import com.akoshreyu.seiri.bridge.DiscoveredPc
import com.akoshreyu.seiri.bridge.LocalNetworkPermission
import com.akoshreyu.seiri.bridge.PairAttemptResult
import com.akoshreyu.seiri.bridge.PairedPc
import com.akoshreyu.seiri.bridge.PcLiveStatus
import com.akoshreyu.seiri.data.FolderRules
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.SeiriCircularProgressIndicator
import kotlinx.coroutines.launch

@Composable
fun SettingsBridgeScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val graph = LocalSeiriGraph.current
    val bridge = graph.bridge
    val preferences = graph.preferences
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val enabled by bridge.bridgeEnabled.collectAsStateWithLifecycle()
    val pcs by bridge.pairedPcs.collectAsStateWithLifecycle()
    val discoveredPcs by bridge.discoveredPcs.collectAsStateWithLifecycle()
    val pcStatuses by bridge.pcStatuses.collectAsStateWithLifecycle()
    val wifiOnly by preferences.bridgeWifiOnly.collectAsStateWithLifecycle(true)
    val chargingOnly by preferences.bridgeChargingOnly.collectAsStateWithLifecycle(false)
    val policy by preferences.bridgeRetagPolicy.collectAsStateWithLifecycle(BridgePolicy.MERGE)
    val backupDefault by preferences.bridgeBackupDefault.collectAsStateWithLifecycle(false)
    val backupAlbums by preferences.bridgeBackupAlbums.collectAsStateWithLifecycle(emptySet())
    val browseState by graph.repository.browse.collectAsStateWithLifecycle()

    var pairDialogHost by remember { mutableStateOf<String?>(null) }
    var pairDialogExpectedPin by remember { mutableStateOf<String?>(null) }
    var forgetTarget by remember { mutableStateOf<PairedPc?>(null) }
    var backupAlbumsSheetOpen by remember { mutableStateOf(false) }
    var pendingPairAfterPermission by remember { mutableStateOf(false) }
    var qrAvailability by remember { mutableStateOf(QrAvailability.Ready) }
    var qrInstalling by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        QrScannerSupport.checkAvailability(context) { qrAvailability = it }
    }

    DisposableEffect(enabled) {
        if (enabled && LocalNetworkPermission.isGranted(context)) {
            bridge.startDiscovery()
        }
        onDispose { bridge.stopDiscovery() }
    }

    val permDeniedText = stringResource(R.string.bridge_perm_denied)
    val clearedText = stringResource(R.string.bridge_cleared_snackbar)

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    val localNetLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            scope.launch {
                bridge.setEnabled(true)
                if (!LocalNetworkPermission.canNotify(context)) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (pendingPairAfterPermission) {
                    pendingPairAfterPermission = false
                    bridge.startDiscovery()
                    pairDialogExpectedPin = null
                    pairDialogHost = pcs.firstOrNull()?.lastHost ?: ""
                }
            }
        } else {
            pendingPairAfterPermission = false
            scope.launch {
                bridge.setEnabled(false)
                val action = snackbarHostState.showSnackbar(
                    message = permDeniedText,
                    actionLabel = "Settings",
                    duration = SnackbarDuration.Long,
                )
                if (action == SnackbarResult.ActionPerformed) {
                    openAppDetails(context)
                }
            }
        }
    }

    fun requestEnableAndMaybePair(openPairOnSuccess: Boolean) {
        val perm = LocalNetworkPermission.runtimePermissionOrNull()
        if (perm != null && !LocalNetworkPermission.isGranted(context)) {
            pendingPairAfterPermission = openPairOnSuccess
            localNetLauncher.launch(perm)
        } else {
            scope.launch {
                bridge.setEnabled(true)
                if (!LocalNetworkPermission.canNotify(context)) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (openPairOnSuccess) {
                    bridge.startDiscovery()
                    pairDialogExpectedPin = null
                    pairDialogHost = pcs.firstOrNull()?.lastHost ?: ""
                }
            }
        }
    }

    LaunchedEffect(enabled, pcs.size) {
        if (enabled && pcs.isNotEmpty() && LocalNetworkPermission.isGranted(context)) {
            bridge.refreshAllPcStatuses()
        }
    }

    if (pairDialogHost != null) {
        PairPcDialog(
            initialHost = pairDialogHost.orEmpty(),
            initialSpkiPrefixHex = pairDialogExpectedPin,
            discoveredPcs = discoveredPcs,
            qrScannerReady = true,
            qrInstalling = qrInstalling,
            onLaunchQrScan = { onScanned, onFailed ->
                if (qrAvailability == QrAvailability.Unavailable) {
                    onFailed(QrScannerSupport.UNAVAILABLE_MESSAGE)
                } else {
                    QrScannerSupport.installAndScan(
                        context = context,
                        onInstalling = { qrInstalling = it },
                        onScanned = onScanned,
                        onFailed = { message ->
                            QrScannerSupport.checkAvailability(context) { qrAvailability = it }
                            onFailed(message)
                        },
                    )
                }
            },
            onDismiss = {
                pairDialogHost = null
                pairDialogExpectedPin = null
            },
            onPair = { hostPort, code, expectedPin ->
                val appVersion = resolveAppVersionName(context)
                bridge.pairManual(hostPort, code, appVersion, expectedPin)
            },
        )
    }

    val toForget = forgetTarget
    if (toForget != null) {
        AlertDialog(
            onDismissRequest = { forgetTarget = null },
            title = { Text("Forget ${toForget.name}?") },
            text = { Text("This phone will unpair from ${toForget.name} and delete its stored access token.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pc = toForget
                        forgetTarget = null
                        scope.launch { bridge.forgetPc(pc.bridgeId) }
                    },
                ) {
                    Text("Forget", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { forgetTarget = null }) {
                    Text(stringResource(UiR.string.action_cancel))
                }
            },
        )
    }

    if (backupAlbumsSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { backupAlbumsSheetOpen = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Text(
                text = stringResource(R.string.bridge_backup_albums_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                items(browseState.albums, key = { it.path }) { album ->
                    val normPath = FolderRules.normalizeFolderPath(album.path)
                    val checked = normPath in backupAlbums
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(album.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = BridgeJobPlanner.relativeAlbumPath(album.path),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                scope.launch { preferences.setBridgeAlbumBackup(album.path, isChecked) }
                            },
                        )
                    }
                }
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_bridge)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(UiR.string.back),
                        )
                    }
                },
                actions = {
                    if (enabled) {
                        IconButton(
                            onClick = {
                                bridge.startDiscovery()
                                scope.launch { bridge.refreshAllPcStatuses() }
                            },
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh PC status")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            item {
                SettingsCardGroup(title = "ENABLE") {
                    SettingsSwitchItem(
                        title = stringResource(R.string.bridge_enable_title),
                        summary = stringResource(R.string.bridge_enable_summary),
                        checked = enabled,
                        onCheckedChange = { next ->
                            if (next) {
                                requestEnableAndMaybePair(openPairOnSuccess = false)
                            } else {
                                scope.launch { bridge.setEnabled(false) }
                            }
                        },
                        icon = Icons.Outlined.Computer,
                    )
                }
            }

            item {
                SettingsCardGroup(title = "PAIRED PCS") {
                    if (pcs.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = "No PC paired yet",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Open Seiri Bridge on your Windows PC, click Pair a phone, then add it below.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        SettingsDivider()
                    } else {
                        pcs.forEachIndexed { index, pc ->
                            if (index > 0) SettingsDivider()
                            PairedPcRow(
                                pc = pc,
                                status = pcStatuses[pc.bridgeId],
                                showDefaultAction = pcs.size > 1 && !pc.isDefault,
                                onSetDefault = { scope.launch { bridge.setDefaultPc(pc.bridgeId) } },
                                onRepair = {
                                    if (LocalNetworkPermission.isGranted(context)) {
                                        pairDialogExpectedPin = pc.spkiSha256
                                        pairDialogHost = if (pc.lastPort == BridgeContract.DEFAULT_PORT) {
                                            pc.lastHost
                                        } else {
                                            "${pc.lastHost}:${pc.lastPort}"
                                        }
                                    } else {
                                        requestEnableAndMaybePair(openPairOnSuccess = true)
                                    }
                                },
                                onForget = { forgetTarget = pc },
                            )
                        }
                        SettingsDivider()
                    }
                    val unpairedDiscovered = remember(discoveredPcs, pcs) {
                        val pairedIds = pcs.mapTo(HashSet()) { it.bridgeId }
                        discoveredPcs.filter { it.bridgeId !in pairedIds }
                    }
                    if (unpairedDiscovered.isNotEmpty()) {
                        unpairedDiscovered.forEach { d ->
                            val endpointText = if (d.port == BridgeContract.DEFAULT_PORT) d.host else "${d.host}:${d.port}"
                            val fpHint = d.spkiFingerprintPrefix?.let { " · $it" }.orEmpty()
                            SettingsActionItem(
                                title = d.name,
                                summary = "Nearby on Wi-Fi · $endpointText$fpHint",
                                icon = Icons.Outlined.Computer,
                                onClick = {
                                    pairDialogExpectedPin = d.spkiFingerprintPrefix
                                    pairDialogHost = endpointText
                                },
                            )
                            SettingsDivider()
                        }
                    }
                    SettingsActionItem(
                        title = stringResource(R.string.bridge_pair_new),
                        summary = stringResource(R.string.bridge_pair_new_summary),
                        icon = Icons.Outlined.Add,
                        onClick = {
                            if (enabled && LocalNetworkPermission.isGranted(context)) {
                                pairDialogExpectedPin = null
                                pairDialogHost = pcs.firstOrNull()?.lastHost ?: ""
                            } else {
                                requestEnableAndMaybePair(openPairOnSuccess = true)
                            }
                        },
                    )
                }
            }

            item {
                SettingsCardGroup(title = "WHEN TO RUN") {
                    SettingsSwitchItem(
                        title = stringResource(R.string.bridge_wifi_only),
                        summary = stringResource(R.string.bridge_wifi_only_summary),
                        checked = wifiOnly,
                        onCheckedChange = { checked ->
                            scope.launch { preferences.setBridgeWifiOnly(checked) }
                        },
                        icon = Icons.Outlined.Wifi,
                    )
                    SettingsDivider()
                    SettingsSwitchItem(
                        title = stringResource(R.string.bridge_charging_only),
                        summary = stringResource(R.string.bridge_charging_only_summary),
                        checked = chargingOnly,
                        onCheckedChange = { checked ->
                            scope.launch { preferences.setBridgeChargingOnly(checked) }
                        },
                        icon = Icons.Outlined.BatteryChargingFull,
                    )
                    SettingsDivider()
                    SettingsActionItem(
                        title = stringResource(R.string.bridge_battery_settings),
                        summary = stringResource(R.string.bridge_battery_settings_summary),
                        icon = Icons.Outlined.BatterySaver,
                        onClick = { openBatterySettings(context) },
                    )
                }
            }

            item {
                SettingsCardGroup(title = "IF PHOTOS ALREADY HAVE TAGS") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.bridge_policy_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = policy != BridgePolicy.REPLACE,
                                onClick = { scope.launch { preferences.setBridgeRetagPolicy(BridgePolicy.MERGE) } },
                                label = { Text(stringResource(R.string.bridge_policy_merge)) },
                            )
                            FilterChip(
                                selected = policy == BridgePolicy.REPLACE,
                                onClick = { scope.launch { preferences.setBridgeRetagPolicy(BridgePolicy.REPLACE) } },
                                label = { Text(stringResource(R.string.bridge_policy_replace)) },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.bridge_policy_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                SettingsCardGroup(title = "BACKUP ORIGINALS") {
                    SettingsSwitchItem(
                        title = stringResource(R.string.bridge_backup_default),
                        summary = stringResource(R.string.bridge_backup_default_summary),
                        checked = backupDefault,
                        onCheckedChange = { checked ->
                            scope.launch { preferences.setBridgeBackupDefault(checked) }
                        },
                        icon = Icons.Outlined.Backup,
                    )
                    if (browseState.albums.isNotEmpty()) {
                        SettingsDivider()
                        val summary = if (backupAlbums.isEmpty()) {
                            "No albums explicitly opted in"
                        } else {
                            "${backupAlbums.size} album(s) opted in"
                        }
                        SettingsActionItem(
                            title = stringResource(R.string.bridge_backup_albums_title),
                            summary = summary,
                            icon = Icons.Outlined.Folder,
                            onClick = { backupAlbumsSheetOpen = true },
                        )
                    }
                }
            }

            item {
                SettingsCardGroup(title = "JOBS") {
                    SettingsActionItem(
                        title = stringResource(R.string.bridge_clear_finished),
                        summary = stringResource(R.string.bridge_clear_finished_summary),
                        icon = Icons.Outlined.DeleteSweep,
                        destructive = true,
                        onClick = {
                            scope.launch {
                                bridge.clearFinishedJobs()
                                snackbarHostState.showSnackbar(clearedText)
                            }
                        },
                    )
                }
            }

            item {
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun PairedPcRow(
    pc: PairedPc,
    status: PcLiveStatus?,
    showDefaultAction: Boolean,
    onSetDefault: () -> Unit,
    onRepair: () -> Unit,
    onForget: () -> Unit,
) {
    val isRevoked = pc.revoked || status?.revoked == true
    val statusLine = when {
        isRevoked -> "This PC removed this phone — re-pair required"
        status == null -> "${pc.lastHost}:${pc.lastPort} · Checking…"
        status.online -> {
            val ready = if (status.taggerReady) "Online" else "Online (no model enabled on PC)"
            "${pc.lastHost}:${pc.lastPort} · $ready"
        }
        else -> "${pc.lastHost}:${pc.lastPort} · ${status.error ?: "Offline"}"
    }
    val seenText = if (pc.lastSeenAt > 0L) {
        "Last seen " + DateUtils.getRelativeTimeSpanString(pc.lastSeenAt)
    } else {
        ""
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (pc.isDefault) "${pc.name} (Default)" else pc.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = statusLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isRevoked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (seenText.isNotEmpty()) {
                    Text(
                        text = seenText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onForget) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "Forget PC",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (showDefaultAction || isRevoked) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showDefaultAction) {
                    TextButton(onClick = onSetDefault) {
                        Text("Set default")
                    }
                }
                if (isRevoked) {
                    TextButton(onClick = onRepair) {
                        Text("Re-pair")
                    }
                }
            }
        }
    }
}

@Composable
fun PairPcDialog(
    initialHost: String,
    initialSpkiPrefixHex: String? = null,
    discoveredPcs: List<DiscoveredPc> = emptyList(),
    qrScannerReady: Boolean = true,
    qrInstalling: Boolean = false,
    onLaunchQrScan: (onScanned: (String) -> Unit, onFailed: (String) -> Unit) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
    onPair: suspend (hostPort: String, code: String, expectedSpkiPrefixHex: String?) -> PairAttemptResult,
) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf(initialHost) }
    var code by remember { mutableStateOf("") }
    var expectedPin by remember { mutableStateOf(initialSpkiPrefixHex) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submitPair(targetHost: String, targetCode: String, pin: String?) {
        busy = true
        error = null
        scope.launch {
            when (val result = onPair(targetHost, targetCode, pin)) {
                is PairAttemptResult.Paired -> {
                    busy = false
                    onDismiss()
                }
                is PairAttemptResult.Failed -> {
                    busy = false
                    error = result.message
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Pair a PC") },
        text = {
            PairPcDialogBody(
                host = host,
                code = code,
                busy = busy,
                error = error,
                discoveredPcs = discoveredPcs,
                qrScannerReady = qrScannerReady,
                qrInstalling = qrInstalling,
                onHostChange = { next ->
                    val parsedQr = BridgeQrParser.parse(next)
                    if (parsedQr != null) {
                        host = if (parsedQr.port == BridgeContract.DEFAULT_PORT) parsedQr.host else "${parsedQr.host}:${parsedQr.port}"
                        code = parsedQr.code
                        expectedPin = parsedQr.spkiPrefixHex
                    } else {
                        host = next
                        if (next.trim() != initialHost.trim()) expectedPin = null
                    }
                    error = null
                },
                onCodeChange = {
                    code = it
                    error = null
                },
                onSelectDiscovered = { d ->
                    host = if (d.port == BridgeContract.DEFAULT_PORT) d.host else "${d.host}:${d.port}"
                    expectedPin = d.spkiFingerprintPrefix
                    error = null
                },
                onScanClick = {
                    onLaunchQrScan(
                        { rawQr ->
                            val payload = BridgeQrParser.parse(rawQr)
                            if (payload == null) {
                                error = "Not a Seiri Bridge pairing QR code."
                            } else {
                                val endpoint = if (payload.port == BridgeContract.DEFAULT_PORT) {
                                    payload.host
                                } else {
                                    "${payload.host}:${payload.port}"
                                }
                                host = endpoint
                                code = payload.code
                                expectedPin = payload.spkiPrefixHex
                                submitPair(endpoint, payload.code, payload.spkiPrefixHex)
                            }
                        },
                        { message ->
                            error = message
                        },
                    )
                },
            )
        },
        confirmButton = {
            Button(
                enabled = !busy && host.isNotBlank() && code.replace("-", "").trim().length == 6,
                onClick = { submitPair(host, code, expectedPin) },
            ) {
                if (busy) {
                    SeiriCircularProgressIndicator(
                        size = 16.dp,
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text("Pair")
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text(stringResource(UiR.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PairPcDialogBody(
    host: String,
    code: String,
    busy: Boolean,
    error: String?,
    discoveredPcs: List<DiscoveredPc>,
    qrScannerReady: Boolean,
    qrInstalling: Boolean = false,
    onHostChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onSelectDiscovered: (DiscoveredPc) -> Unit,
    onScanClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "In Seiri Bridge on your PC, choose Pair a phone and pick a discovered PC or enter its LAN IP and 6-digit code.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (discoveredPcs.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                discoveredPcs.forEach { d ->
                    val endpointText = if (d.port == BridgeContract.DEFAULT_PORT) d.host else "${d.host}:${d.port}"
                    FilterChip(
                        selected = host.trim() == endpointText || host.trim() == "${d.host}:${d.port}",
                        onClick = { onSelectDiscovered(d) },
                        label = { Text("${d.name} (${d.host})") },
                    )
                }
            }
        }
        if (qrScannerReady) {
            OutlinedButton(
                enabled = !busy && !qrInstalling,
                modifier = Modifier.fillMaxWidth(),
                onClick = onScanClick,
            ) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (qrInstalling) "Downloading QR scanner…" else "Scan QR code")
            }
        }
        OutlinedTextField(
            value = host,
            onValueChange = onHostChange,
            label = { Text("PC IP address") },
            placeholder = { Text("192.168.1.42 or 192.168.1.42:47821") },
            singleLine = true,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = code,
            onValueChange = onCodeChange,
            label = { Text("6-digit code") },
            placeholder = { Text("123-456") },
            singleLine = true,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

internal fun openAppDetails(context: android.content.Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    runCatching { context.startActivity(intent) }
}

internal fun openBatterySettings(context: android.content.Context) {
    val specific = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    if (runCatching { context.startActivity(specific) }.isFailure) {
        runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }
}
