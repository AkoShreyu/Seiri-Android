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

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akoshreyu.seiri.data.update.AvailableUpdate
import com.akoshreyu.seiri.data.update.UpdateUiState
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.Lora
import com.akoshreyu.seiri.ui.R as UiR
import com.akoshreyu.seiri.ui.SeiriLinearProgressIndicator
import com.akoshreyu.seiri.ui.SeiriLoadingIndicator
import com.akoshreyu.seiri.ui.rememberSeiriAnimationsEnabled
import kotlinx.coroutines.delay

internal const val DEFAULT_APP_VERSION = "0.6.0"

internal fun resolveAppVersionName(context: Context): String =
    runCatching {
        context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(0),
        ).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: DEFAULT_APP_VERSION

@Composable
fun AboutSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val updater = LocalSeiriGraph.current.updater
    val updateState by updater.state.collectAsStateWithLifecycle()
    val autoCheck by updater.autoCheckEnabled.collectAsStateWithLifecycle(true)
    val includePrereleases by updater.includePrereleases.collectAsStateWithLifecycle(false)
    val justUpdatedTo by updater.justUpdatedTo.collectAsStateWithLifecycle()

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        updater.onResumeFromUnknownSourcesSettings()
    }

    LifecycleResumeEffect(updater) {
        updater.onResumeFromUnknownSourcesSettings()
        onPauseOrDispose { }
    }

    AboutSettingsContent(
        onBack = onBack,
        updateState = updateState,
        autoCheckEnabled = autoCheck,
        includePrereleases = includePrereleases,
        justUpdatedTo = justUpdatedTo,
        onCheckNow = updater::checkNow,
        onDownload = updater::startDownload,
        onCancelDownload = updater::cancelDownload,
        onInstall = {
            if (!updater.canRequestPackageInstalls()) {
                unknownSourcesLauncher.launch(updater.buildUnknownSourcesIntent())
            } else {
                updater.installReadyUpdate()
            }
        },
        onAllowUnknownSources = {
            unknownSourcesLauncher.launch(updater.buildUnknownSourcesIntent())
        },
        onAutoCheckChange = updater::setAutoCheckEnabled,
        onIncludePrereleasesChange = updater::setIncludePrereleases,
        onDismissJustUpdated = updater::dismissJustUpdatedNotice,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutSettingsContent(
    onBack: () -> Unit,
    updateState: UpdateUiState = UpdateUiState.Idle,
    autoCheckEnabled: Boolean = true,
    includePrereleases: Boolean = false,
    justUpdatedTo: String? = null,
    onCheckNow: () -> Unit = {},
    onDownload: (AvailableUpdate) -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onInstall: () -> Unit = {},
    onAllowUnknownSources: () -> Unit = {},
    onAutoCheckChange: (Boolean) -> Unit = {},
    onIncludePrereleasesChange: (Boolean) -> Unit = {},
    onDismissJustUpdated: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val githubUrl = stringResource(R.string.about_github_url)
    val versionName = remember(context) { resolveAppVersionName(context) }
    val animationsEnabled = rememberSeiriAnimationsEnabled()
    val versionAlpha = remember(animationsEnabled) { Animatable(if (animationsEnabled) 0f else 1f) }
    if (animationsEnabled) {
        val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        LaunchedEffect(Unit) {
            delay(140L)
            versionAlpha.animateTo(1f, effectsSpec)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_about)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Hero section with Lora font
            item {
                Spacer(Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFFFFE6E6)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(UiR.drawable.ic_seiri_hearts),
                        contentDescription = null,
                        modifier = Modifier.size(54.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.about_app_name),
                    fontFamily = Lora,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 32.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
                Spacer(Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.graphicsLayer { alpha = versionAlpha.value },
                    shape = RoundedCornerShape(percent = 50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = stringResource(R.string.about_version, versionName),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
            }

            // Crafted by AkoShreyu with heart icon
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${stringResource(R.string.about_author_prefix)} ",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${stringResource(R.string.about_author_name)} ",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = "Heart",
                            tint = Color(0xFFE91E63),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // App updates
            item {
                UpdatesCardGroup(
                    updateState = updateState,
                    autoCheckEnabled = autoCheckEnabled,
                    includePrereleases = includePrereleases,
                    justUpdatedTo = justUpdatedTo,
                    onCheckNow = onCheckNow,
                    onDownload = onDownload,
                    onCancelDownload = onCancelDownload,
                    onInstall = onInstall,
                    onAllowUnknownSources = onAllowUnknownSources,
                    onAutoCheckChange = onAutoCheckChange,
                    onIncludePrereleasesChange = onIncludePrereleasesChange,
                    onDismissJustUpdated = onDismissJustUpdated,
                )
            }

            // Project details & links
            item {
                SettingsCardGroup(title = "DETAILS & REPOSITORY") {
                    SettingsActionItem(
                        title = stringResource(R.string.about_github),
                        summary = githubUrl,
                        icon = Icons.Outlined.Code,
                        trailingText = "Open",
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(githubUrl))
                            runCatching { context.startActivity(intent) }
                        },
                    )
                    SettingsDivider()
                    SettingsActionItem(
                        title = "License",
                        summary = stringResource(R.string.about_license),
                        icon = Icons.Outlined.Description,
                        onClick = {},
                    )
                    SettingsDivider()
                    SettingsActionItem(
                        title = "Architecture",
                        summary = stringResource(R.string.about_architecture),
                        icon = Icons.Outlined.Info,
                        onClick = {},
                    )
                    SettingsDivider()
                    SettingsActionItem(
                        title = "Platform",
                        summary = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • ${Build.MANUFACTURER} ${Build.MODEL}",
                        icon = Icons.Outlined.PhoneAndroid,
                        onClick = {},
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
private fun UpdatesCardGroup(
    updateState: UpdateUiState,
    autoCheckEnabled: Boolean,
    includePrereleases: Boolean,
    justUpdatedTo: String?,
    onCheckNow: () -> Unit,
    onDownload: (AvailableUpdate) -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onAllowUnknownSources: () -> Unit,
    onAutoCheckChange: (Boolean) -> Unit,
    onIncludePrereleasesChange: (Boolean) -> Unit,
    onDismissJustUpdated: () -> Unit,
) {
    val context = LocalContext.current
    SettingsCardGroup(title = "UPDATES") {
        if (!justUpdatedTo.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Updated to $justUpdatedTo",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismissJustUpdated) {
                    Text("Dismiss")
                }
            }
            SettingsDivider()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (updateState) {
                UpdateUiState.Idle, UpdateUiState.UpToDate -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Check for updates",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (updateState == UpdateUiState.UpToDate) {
                                    "You're up to date"
                                } else {
                                    "From GitHub Releases"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        FilledTonalButton(onClick = onCheckNow) {
                            Text("Check now")
                        }
                    }
                }
                UpdateUiState.Checking -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SeiriLoadingIndicator(modifier = Modifier.size(28.dp))
                        Text(
                            text = "Checking for updates…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is UpdateUiState.Available -> {
                    val update = updateState.update
                    val sizeText = Formatter.formatShortFileSize(context, update.apkSizeBytes)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "v${update.versionName} available" + if (update.isPrerelease) " (pre-release)" else "",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = sizeText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Button(onClick = { onDownload(update) }) {
                            Text("Download")
                        }
                    }
                    if (update.releaseNotes.isNotBlank()) {
                        var notesExpanded by remember(update.tagName) { mutableStateOf(false) }
                        val longNotes = update.releaseNotes.lines().size > 8 || update.releaseNotes.length > 360
                        val shownMarkdown = if (longNotes && !notesExpanded) {
                            update.releaseNotes.lines().take(8).joinToString("\n")
                        } else {
                            update.releaseNotes
                        }
                        com.akoshreyu.seiri.ui.MarkdownText(
                            markdown = shownMarkdown,
                        )
                        if (longNotes) {
                            TextButton(
                                onClick = { notesExpanded = !notesExpanded },
                                contentPadding = PaddingValues(0.dp),
                            ) {
                                Text(if (notesExpanded) "Show less" else "Show more")
                            }
                        }
                    }
                }
                is UpdateUiState.Downloading -> {
                    val total = updateState.totalBytes.coerceAtLeast(1L)
                    val fraction = (updateState.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    val progressLabel = "${Formatter.formatShortFileSize(context, updateState.downloadedBytes)} / ${Formatter.formatShortFileSize(context, total)}"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Downloading v${updateState.update.versionName}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = progressLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(onClick = onCancelDownload) {
                            Text("Cancel")
                        }
                    }
                    SeiriLinearProgressIndicator(progress = { fraction })
                }
                is UpdateUiState.ReadyToInstall -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "v${updateState.update.versionName} ready",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = if (updateState.needsUnknownSourcesPermission) {
                                    "Allow installing unknown apps for Seiri to continue."
                                } else {
                                    "Verified SHA-256 and signing key."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        if (updateState.needsUnknownSourcesPermission) {
                            Button(onClick = onAllowUnknownSources) {
                                Text("Allow")
                            }
                        } else {
                            Button(onClick = onInstall) {
                                Text("Install")
                            }
                        }
                    }
                }
                is UpdateUiState.Installing, is UpdateUiState.PendingUserAction -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SeiriLoadingIndicator(modifier = Modifier.size(28.dp))
                        Text(
                            text = "Installing update…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is UpdateUiState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Update check",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = updateState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        FilledTonalButton(onClick = onCheckNow) {
                            Text("Check now")
                        }
                    }
                }
            }
        }

        SettingsDivider()
        SettingsSwitchItem(
            title = "Check for updates automatically",
            summary = "Checks GitHub Releases at most once every 24 hours",
            checked = autoCheckEnabled,
            onCheckedChange = onAutoCheckChange,
        )
        SettingsDivider()
        SettingsSwitchItem(
            title = "Include pre-releases",
            summary = "Show beta and release candidate builds",
            checked = includePrereleases,
            onCheckedChange = onIncludePrereleasesChange,
        )
    }
}
