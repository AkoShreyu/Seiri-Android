/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.update

import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.akoshreyu.seiri.data.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class UpdateController(
    private val context: Context,
    private val preferences: UserPreferences,
    val httpClient: UpdateHttpClient = UrlConnectionUpdateHttpClient(),
    val apkVerifier: ApkVerifier = ApkVerifier(AndroidApkInspector(context)),
    private val installer: UpdateInstaller = UpdateInstaller(context),
    private val installedVersionProvider: () -> String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val repository = UpdateRepository(
        preferences = preferences,
        httpClient = httpClient,
        installedVersionProvider = installedVersionProvider,
        clock = clock,
    )

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private val _justUpdatedTo = MutableStateFlow<String?>(null)
    val justUpdatedTo: StateFlow<String?> = _justUpdatedTo.asStateFlow()

    val autoCheckEnabled: Flow<Boolean> = preferences.updateAutoCheck
    val includePrereleases: Flow<Boolean> = preferences.updateIncludePrereleases

    /**
     * Emits the available update to display on the Collections banner unless dismissed within the last 24h.
     */
    val bannerUpdate: Flow<AvailableUpdate?> = combine(
        _state,
        preferences.updateDismissedTag,
        preferences.updateDismissedAt,
    ) { uiState, dismissedTag, dismissedAt ->
        val available = when (uiState) {
            is UpdateUiState.Available -> uiState.update
            is UpdateUiState.ReadyToInstall -> uiState.update
            else -> null
        } ?: return@combine null
        val withinDay = dismissedTag == available.tagName &&
            dismissedAt > 0L &&
            (clock() - dismissedAt) < UpdateRepository.AUTO_CHECK_INTERVAL_MS
        if (withinDay) null else available
    }

    private var checkJob: Job? = null
    private var workObserverJob: Job? = null
    private var autoCheckTriggered = false

    init {
        scope.launch {
            detectCompletedUpdate()
        }
        scope.launch {
            UpdateInstallEvents.events.collect { event ->
                val current = _state.value
                val update = updateFromState(current)
                when (event) {
                    is UpdateInstallEvent.PendingUserAction -> {
                        if (update != null) {
                            val apkPath = (current as? UpdateUiState.ReadyToInstall)?.apkPath
                                ?: cachedApkPathFor(update)
                            _state.value = UpdateUiState.PendingUserAction(update, apkPath, event.confirmIntent)
                        }
                    }
                    is UpdateInstallEvent.Succeeded -> {
                        if (update != null) {
                            _justUpdatedTo.value = update.versionName
                        }
                        preferences.setUpdateInstalledFromVersion(null)
                        _state.value = UpdateUiState.UpToDate
                    }
                    is UpdateInstallEvent.Failed -> {
                        preferences.setUpdateInstalledFromVersion(null)
                        _state.value = UpdateUiState.Error(event.message, update)
                    }
                }
            }
        }
    }

    private suspend fun detectCompletedUpdate() {
        val previous = preferences.updateInstalledFromVersion.first() ?: return
        val current = installedVersionProvider()
        val prevVer = SemVer.parse(previous)
        val currVer = SemVer.parse(current)
        if (currVer != null && (prevVer == null || currVer > prevVer)) {
            _justUpdatedTo.value = currVer.normalized
        }
        preferences.setUpdateInstalledFromVersion(null)
    }

    fun dismissJustUpdatedNotice() {
        _justUpdatedTo.value = null
    }

    fun checkOnStartIfDue() {
        if (autoCheckTriggered) return
        autoCheckTriggered = true
        scope.launch {
            val result = repository.checkIfDue() ?: return@launch
            if (result is UpdateCheckResult.Available) {
                val current = _state.value
                if (current is UpdateUiState.Idle || current is UpdateUiState.UpToDate || current is UpdateUiState.Error) {
                    _state.value = UpdateUiState.Available(result.update)
                }
            }
        }
    }

    fun checkNow() {
        if (checkJob?.isActive == true) return
        val current = _state.value
        if (current is UpdateUiState.Downloading || current is UpdateUiState.Installing) return

        checkJob = scope.launch {
            _state.value = UpdateUiState.Checking
            _state.value = when (val result = repository.checkForUpdates()) {
                is UpdateCheckResult.Available -> UpdateUiState.Available(result.update)
                is UpdateCheckResult.UpToDate -> UpdateUiState.UpToDate
                is UpdateCheckResult.Error -> UpdateUiState.Error(result.message)
            }
        }
    }

    fun dismissBanner(tagName: String) {
        scope.launch {
            preferences.dismissUpdateBanner(tagName, clock())
        }
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        scope.launch { preferences.setUpdateAutoCheck(enabled) }
    }

    fun setIncludePrereleases(include: Boolean) {
        scope.launch { preferences.setUpdateIncludePrereleases(include) }
    }

    fun startDownload(update: AvailableUpdate) {
        val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
            .setInputData(
                workDataOf(
                    UpdateDownloadWorker.KEY_APK_URL to update.apkUrl,
                    UpdateDownloadWorker.KEY_SHA256_URL to update.sha256Url,
                    UpdateDownloadWorker.KEY_APK_NAME to update.apkName,
                    UpdateDownloadWorker.KEY_VERSION_NAME to update.versionName,
                    UpdateDownloadWorker.KEY_APK_SIZE to update.apkSizeBytes,
                ),
            )
            .build()

        _state.value = UpdateUiState.Downloading(update, downloadedBytes = 0L, totalBytes = update.apkSizeBytes)
        WorkManager.getInstance(context).enqueueUniqueWork(
            UpdateDownloadWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
        observeWork(request.id, update)
    }

    fun cancelDownload() {
        WorkManager.getInstance(context).cancelUniqueWork(UpdateDownloadWorker.UNIQUE_WORK_NAME)
        workObserverJob?.cancel()
        val update = updateFromState(_state.value)
        _state.value = if (update != null) UpdateUiState.Available(update) else UpdateUiState.Idle
    }

    fun installReadyUpdate() {
        val current = _state.value
        val (update, apkPath) = when (current) {
            is UpdateUiState.ReadyToInstall -> current.update to current.apkPath
            is UpdateUiState.PendingUserAction -> current.update to current.apkPath
            else -> return
        }
        if (!installer.canRequestPackageInstalls()) {
            _state.value = UpdateUiState.ReadyToInstall(
                update = update,
                apkPath = apkPath,
                needsUnknownSourcesPermission = true,
            )
            return
        }

        scope.launch {
            _state.value = UpdateUiState.Installing(update)
            preferences.setUpdateInstalledFromVersion(installedVersionProvider())
            val err = withContext(Dispatchers.IO) {
                runCatching { installer.installApk(File(apkPath)) }.exceptionOrNull()
            }
            if (err != null) {
                preferences.setUpdateInstalledFromVersion(null)
                _state.value = UpdateUiState.Error(
                    message = err.message?.takeIf { it.isNotBlank() } ?: "Couldn't start update install.",
                    update = update,
                )
            }
        }
    }

    fun buildUnknownSourcesIntent(): Intent = installer.buildUnknownSourcesSettingsIntent()

    fun canRequestPackageInstalls(): Boolean = installer.canRequestPackageInstalls()

    fun onResumeFromUnknownSourcesSettings() {
        val current = _state.value
        if (current is UpdateUiState.ReadyToInstall && current.needsUnknownSourcesPermission && installer.canRequestPackageInstalls()) {
            installReadyUpdate()
        }
    }

    fun onUserActionLaunched() {
        val current = _state.value
        if (current is UpdateUiState.PendingUserAction) {
            _state.value = UpdateUiState.Installing(current.update)
        }
    }

    private fun observeWork(workId: UUID, update: AvailableUpdate) {
        workObserverJob?.cancel()
        workObserverJob = scope.launch {
            WorkManager.getInstance(context).getWorkInfoByIdFlow(workId).collect { info ->
                if (info == null) return@collect
                when (info.state) {
                    WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING -> {
                        val downloaded = info.progress.getLong(UpdateDownloadWorker.KEY_PROGRESS_BYTES, 0L)
                        val total = info.progress.getLong(UpdateDownloadWorker.KEY_PROGRESS_TOTAL, update.apkSizeBytes)
                        _state.value = UpdateUiState.Downloading(update, downloaded, total)
                    }
                    WorkInfo.State.SUCCEEDED -> {
                        val apkPath = info.outputData.getString(UpdateDownloadWorker.KEY_APK_PATH)
                        if (apkPath.isNullOrBlank()) {
                            _state.value = UpdateUiState.Error("Downloaded APK path missing.", update)
                        } else {
                            _state.value = UpdateUiState.ReadyToInstall(
                                update = update,
                                apkPath = apkPath,
                                needsUnknownSourcesPermission = !installer.canRequestPackageInstalls(),
                            )
                        }
                        workObserverJob?.cancel()
                    }
                    WorkInfo.State.FAILED -> {
                        val msg = info.outputData.getString(UpdateDownloadWorker.KEY_ERROR_MESSAGE)
                            ?: "Update download failed."
                        _state.value = UpdateUiState.Error(msg, update)
                        workObserverJob?.cancel()
                    }
                    WorkInfo.State.CANCELLED -> {
                        _state.value = UpdateUiState.Available(update)
                        workObserverJob?.cancel()
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun cachedApkPathFor(update: AvailableUpdate): String =
        File(File(context.cacheDir, UpdateDownloadWorker.UPDATES_DIR), update.apkName).absolutePath

    private fun updateFromState(state: UpdateUiState): AvailableUpdate? = when (state) {
        is UpdateUiState.Available -> state.update
        is UpdateUiState.Downloading -> state.update
        is UpdateUiState.ReadyToInstall -> state.update
        is UpdateUiState.Installing -> state.update
        is UpdateUiState.PendingUserAction -> state.update
        is UpdateUiState.Error -> state.update
        UpdateUiState.Idle, UpdateUiState.Checking, UpdateUiState.UpToDate -> null
    }
}
