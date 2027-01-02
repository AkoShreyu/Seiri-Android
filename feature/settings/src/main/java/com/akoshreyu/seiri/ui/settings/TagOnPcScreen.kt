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

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaUris
import com.akoshreyu.seiri.ui.MediaThumbnail
import com.akoshreyu.seiri.ui.SeiriAnimatedCountText
import com.akoshreyu.seiri.ui.SeiriLinearProgressIndicator
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akoshreyu.seiri.bridge.BridgeItemState
import com.akoshreyu.seiri.bridge.BridgeJobState
import com.akoshreyu.seiri.bridge.LocalNetworkPermission
import com.akoshreyu.seiri.bridge.PlanJobResult
import com.akoshreyu.seiri.bridge.db.BridgeJobEntity
import com.akoshreyu.seiri.bridge.db.BridgeJobItemEntity
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.R as UiR
import kotlinx.coroutines.launch

@Composable
fun TagOnPcScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val graph = LocalSeiriGraph.current
    val bridge = graph.bridge
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val activeJob by bridge.activeJob.collectAsStateWithLifecycle()
    val allJobs by bridge.allJobs.collectAsStateWithLifecycle()
    val pcs by bridge.pairedPcs.collectAsStateWithLifecycle()
    val pcStatuses by bridge.pcStatuses.collectAsStateWithLifecycle()
    val interruptedJob by bridge.interruptedJob.collectAsStateWithLifecycle()

    val recentJobs = remember(allJobs) {
        allJobs.filter { it.state in BridgeJobState.TERMINAL_STATES }
    }
    val orderedPcs = remember(pcs, pcStatuses) {
        pcs.sortedWith(
            compareByDescending<com.akoshreyu.seiri.bridge.PairedPc> { it.isDefault }
                .thenByDescending { pcStatuses[it.bridgeId]?.online == true }
                .thenBy { it.name.lowercase() },
        )
    }
    val activeItems by remember(activeJob?.localJobId) {
        val jobId = activeJob?.localJobId
        if (jobId != null) bridge.observeJobItems(jobId) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())

    var confirmCancelJobId by remember { mutableStateOf<String?>(null) }
    var expandedRecentJobId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        bridge.startDiscovery()
        onDispose { bridge.stopDiscovery() }
    }

    LaunchedEffect(pcs.size) {
        if (pcs.isNotEmpty() && LocalNetworkPermission.isGranted(context)) {
            bridge.refreshAllPcStatuses()
        }
    }

    val cancelTarget = confirmCancelJobId
    if (cancelTarget != null) {
        AlertDialog(
            onDismissRequest = { confirmCancelJobId = null },
            title = { Text("Cancel tagging job?") },
            text = { Text("Tag files already written will be kept. Remaining items in this job will stop.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmCancelJobId = null
                        scope.launch { bridge.cancelJob(cancelTarget) }
                    },
                ) {
                    Text("Cancel job", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancelJobId = null }) {
                    Text("Keep running")
                }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Tag on PC") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(UiR.string.back),
                        )
                    }
                },
                actions = {
                    if (pcs.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                bridge.startDiscovery()
                                scope.launch { bridge.refreshAllPcStatuses() }
                            },
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh PC status")
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = stringResource(UiR.string.settings),
                        )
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
            val interrupted = interruptedJob
            if (interrupted != null && activeJob?.localJobId == interrupted.localJobId) {
                item(key = "interrupted_banner") {
                    SettingsCardGroup(title = "INTERRUPTED JOB") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Resume tagging job for ${interrupted.albumName}?",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (interrupted.workerRestarts > 0) {
                                Text(
                                    text = "The system stopped the background worker (${interrupted.workerRestarts}x). Opening battery settings helps long batches finish.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { scope.launch { bridge.resumeJob(interrupted.localJobId) } }) {
                                    Text("Resume")
                                }
                                OutlinedButton(onClick = { confirmCancelJobId = interrupted.localJobId }) {
                                    Text("Cancel")
                                }
                                if (interrupted.workerRestarts > 0) {
                                    TextButton(onClick = { openBatterySettings(context) }) {
                                        Text("Battery settings")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "current_job") {
                SettingsCardGroup(title = "CURRENT JOB") {
                    val current = activeJob
                    if (current == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "No job running",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "In an album, select photos and choose Tag on PC.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        ActiveJobCardContent(
                            job = current,
                            items = activeItems,
                            onPause = { scope.launch { bridge.pauseJob(current.localJobId) } },
                            onResume = { scope.launch { bridge.resumeJob(current.localJobId) } },
                            onCancel = { confirmCancelJobId = current.localJobId },
                            onRetryFailed = {
                                scope.launch {
                                    when (val res = bridge.retryFailed(current.localJobId)) {
                                        is PlanJobResult.Planned -> snackbarHostState.showSnackbar("Retry job started")
                                        is PlanJobResult.Rejected -> snackbarHostState.showSnackbar(res.message)
                                    }
                                }
                            },
                        )
                    }
                }
            }

            item(key = "pc_connection") {
                SettingsCardGroup(title = "PC CONNECTION") {
                    if (orderedPcs.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = "No PC paired",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Pair your Windows PC in Settings to start tagging.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        orderedPcs.forEachIndexed { idx, pc ->
                            if (idx > 0) SettingsDivider()
                            val live = pcStatuses[pc.bridgeId]
                            val isRevoked = pc.revoked || live?.revoked == true
                            val statusText = when {
                                isRevoked -> "This PC removed this phone — re-pair needed"
                                live == null -> "Checking connection…"
                                live.online -> if (live.taggerReady) "Online · Ready" else "Online · No model enabled on PC"
                                else -> live.error ?: "PC not reachable"
                            }
                            val seen = if (pc.lastSeenAt > 0L) {
                                "Last seen " + DateUtils.getRelativeTimeSpanString(pc.lastSeenAt)
                            } else {
                                ""
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = if (pc.isDefault && orderedPcs.size > 1) "${pc.name} (Default)" else pc.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${pc.lastHost}:${pc.lastPort} · $statusText",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isRevoked) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                if (seen.isNotEmpty()) {
                                    Text(
                                        text = seen,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                val modelSig = live?.modelSig ?: pc.modelSig
                                if (!modelSig.isNullOrBlank()) {
                                    Text(
                                        text = "Model: $modelSig",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if ((orderedPcs.size > 1 && !pc.isDefault) || isRevoked) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (orderedPcs.size > 1 && !pc.isDefault) {
                                            TextButton(onClick = { scope.launch { bridge.setDefaultPc(pc.bridgeId) } }) {
                                                Text("Set default")
                                            }
                                        }
                                        if (isRevoked) {
                                            TextButton(onClick = onOpenSettings) {
                                                Text("Re-pair")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SettingsDivider()
                    SettingsNavItem(
                        title = "Tag on PC settings",
                        summary = if (orderedPcs.size > 1) "View all ${orderedPcs.size} paired PCs, Wi-Fi & policy" else "Pair PCs, Wi-Fi only, re-tag policy",
                        icon = Icons.Outlined.Settings,
                        onClick = onOpenSettings,
                    )
                }
            }

            if (recentJobs.isNotEmpty()) {
                item(key = "recent_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "RECENT JOBS",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        TextButton(
                            onClick = { scope.launch { bridge.clearFinishedJobs() } },
                        ) {
                            Text("Clear finished")
                        }
                    }
                }
                items(items = recentJobs, key = { it.localJobId }) { job ->
                    val expanded = expandedRecentJobId == job.localJobId
                    val previewItems by remember(job.localJobId) {
                        bridge.observeJobPreviewItems(job.localJobId, limit = 4)
                    }.collectAsStateWithLifecycle(emptyList())
                    val recentItems by remember(expanded, job.localJobId) {
                        if (expanded) bridge.observeJobItems(job.localJobId) else kotlinx.coroutines.flow.flowOf(emptyList())
                    }.collectAsStateWithLifecycle(emptyList())
                    SettingsCardGroup {
                        RecentJobRow(
                            job = job,
                            expanded = expanded,
                            previewItems = previewItems,
                            items = recentItems,
                            onToggleExpand = {
                                expandedRecentJobId = if (expanded) null else job.localJobId
                            },
                            onRetryFailed = {
                                scope.launch {
                                    when (val res = bridge.retryFailed(job.localJobId)) {
                                        is PlanJobResult.Planned -> snackbarHostState.showSnackbar("Retry job started")
                                        is PlanJobResult.Rejected -> snackbarHostState.showSnackbar(res.message)
                                    }
                                }
                            },
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun ActiveJobCardContent(
    job: BridgeJobEntity,
    items: List<BridgeJobItemEntity>,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetryFailed: () -> Unit,
) {
    val total = if (job.state == BridgeJobState.BACKING_UP && job.taggedCount > 0) {
        job.taggedCount
    } else {
        job.totalItems.coerceAtLeast(1)
    }
    val settled = job.taggedCount + job.failedCount + job.skippedCount
    val done = when (job.state) {
        BridgeJobState.PREPARING -> job.preparedCount
        BridgeJobState.UPLOADING -> job.uploadedCount
        BridgeJobState.BACKING_UP -> job.backedUpCount
        else -> settled
    }.coerceIn(0, total)
    val fraction = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val stateLabel = formatJobStatusLabel(job)
    val errorItems = remember(items) {
        items.filter { it.state == BridgeItemState.FAILED || (it.state == BridgeItemState.SKIPPED && it.error != "stem_collision") }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = job.albumName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${job.pcName} · $stateLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SeiriAnimatedCountText(
                text = "$done/$total",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }

        SeiriLinearProgressIndicator(
            progress = { fraction },
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.secondaryContainer,
        )

        Text(
            text = buildString {
                append("${job.taggedCount} tagged · ${job.failedCount} failed · ${job.skippedCount} skipped")
                if (job.backupEnabled) append(" · ${job.backedUpCount} backed up")
                if (job.skippedVideos > 0) append(" (${job.skippedVideos} videos dropped)")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!job.modelSig.isNullOrBlank()) {
            Text(
                text = "Model: ${job.modelSig}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (job.state == BridgeJobState.PAUSED) {
                FilledTonalButton(onClick = onResume) {
                    Text("Resume")
                }
            } else {
                FilledTonalButton(onClick = onPause) {
                    Text("Pause")
                }
            }
            OutlinedButton(onClick = onCancel) {
                Text("Cancel")
            }
            if (errorItems.isNotEmpty()) {
                TextButton(onClick = onRetryFailed) {
                    Text("Retry failed")
                }
            }
        }

        if (errorItems.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Issues (${errorItems.size}):",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            errorItems.take(8).forEach { item ->
                Text(
                    text = "• ${item.displayName}: ${item.errorMessage ?: item.error ?: "failed"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun RecentJobRow(
    job: BridgeJobEntity,
    expanded: Boolean,
    previewItems: List<BridgeJobItemEntity>,
    items: List<BridgeJobItemEntity>,
    onToggleExpand: () -> Unit,
    onRetryFailed: () -> Unit,
) {
    val whenText = DateUtils.getRelativeTimeSpanString(job.updatedAt).toString()
    val hasRetryable = job.failedCount > 0 || job.skippedCount > 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            JobThumbnailCollage(previewItems)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${job.albumName} · ${job.state}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "${job.pcName} · $whenText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onToggleExpand) {
                Text(if (expanded) "Hide" else "Details")
            }
        }
        Text(
            text = buildString {
                append("${job.taggedCount} tagged · ${job.failedCount} failed · ${job.skippedCount} skipped")
                if (job.backupEnabled) append(" · ${job.backedUpCount} backed up")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!job.errorMessage.isNullOrBlank()) {
            Text(
                text = job.errorMessage!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (hasRetryable) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRetryFailed) {
                    Text("Retry failed")
                }
            }
        }
        if (expanded) {
            val bad = items.filter { it.state == BridgeItemState.FAILED || it.state == BridgeItemState.SKIPPED }
            if (bad.isEmpty()) {
                Text(
                    text = "All ${job.taggedCount} items succeeded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                bad.take(15).forEach { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 2.dp),
                    ) {
                        JobItemThumbnail(
                            item = item,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )
                        Text(
                            text = "${item.displayName}: ${item.errorMessage ?: item.error ?: item.state}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JobThumbnailCollage(
    items: List<BridgeJobItemEntity>,
    modifier: Modifier = Modifier,
) {
    val shown = items.take(4)
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        when (shown.size) {
            0 -> Icon(
                imageVector = Icons.Outlined.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            1 -> JobItemThumbnail(shown[0], Modifier.fillMaxSize())
            else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    JobItemThumbnail(shown[0], Modifier.weight(1f).fillMaxSize())
                    JobItemThumbnail(shown[1], Modifier.weight(1f).fillMaxSize())
                }
                if (shown.size > 2) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        JobItemThumbnail(shown[2], Modifier.weight(1f).fillMaxSize())
                        if (shown.size > 3) {
                            JobItemThumbnail(shown[3], Modifier.weight(1f).fillMaxSize())
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JobItemThumbnail(
    item: BridgeJobItemEntity,
    modifier: Modifier = Modifier,
) {
    val mediaItem = remember(item.mediaId, item.mediaPath, item.origModifiedMillis) {
        MediaItem(
            id = item.mediaId,
            path = item.mediaPath,
            displayName = item.displayName,
            mimeType = item.mimeType,
            dateTakenMillis = item.origModifiedMillis,
            dateModifiedMillis = item.origModifiedMillis,
            durationMillis = 0L,
            isFavorite = false,
            isTrashed = false,
            contentUri = MediaUris.file(item.mediaId),
            width = item.width,
            height = item.height,
        )
    }
    MediaThumbnail(
        item = mediaItem,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

private fun formatJobStatusLabel(job: BridgeJobEntity): String = when (job.waitingFor) {
    "app" -> "Seiri on the PC is tagging"
    "fullscreen" -> "PC is busy with a fullscreen app"
    "model" -> "PC is loading models…"
    "approval" -> "Waiting for approval on PC"
    "offline" -> "PC not reachable"
    "thermal" -> "Cooling down device…"
    "disk_full" -> "PC spool disk full"
    "pin_mismatch" -> "PC certificate changed — re-pair needed"
    else -> when (job.state) {
        BridgeJobState.PREPARING -> "Preparing 448 px proxies…"
        BridgeJobState.UPLOADING -> "Uploading proxies…"
        BridgeJobState.RUNNING -> "Tagging on PC…"
        BridgeJobState.BACKING_UP -> "Backing up originals…"
        BridgeJobState.PAUSED -> "Paused"
        else -> job.state
    }
}
