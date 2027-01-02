/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import android.content.Context
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.akoshreyu.seiri.bridge.db.BridgeDatabase
import com.akoshreyu.seiri.bridge.db.BridgeJobEntity
import com.akoshreyu.seiri.bridge.db.BridgeJobItemEntity
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface PairAttemptResult {
    data class Paired(val pc: PairedPc) : PairAttemptResult
    data class Failed(val message: String, val errorCode: String? = null) : PairAttemptResult
}

/**
 * Coordinates PC pairing, job planning, WorkManager scheduling, status observation,
 * and reconciliation after process kills.
 */
class BridgeController(
    context: Context,
    private val preferences: UserPreferences,
    private val repository: MediaRepository,
    val database: BridgeDatabase = BridgeDatabase.create(context),
    val api: BridgeApi = HttpBridgeApi(context),
    val pcRepository: PairedPcRepository = PairedPcRepository(database.bridge(), preferences),
    val discovery: PcDiscovery = NsdPcDiscovery(context),
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dao = database.bridge()
    private val planner = BridgeJobPlanner(
        dao = dao,
        cacheDirProvider = { appContext.cacheDir },
    )
    private val writeBack = SidecarWriteBack(
        dao = dao,
        target = RepositorySidecarWriteTarget(repository),
    )
    private val engine = BridgeJobEngine(
        context = appContext,
        dao = dao,
        pcRepository = pcRepository,
        api = api,
        writeBack = writeBack,
        cacheRootProvider = { appContext.cacheDir },
        onRefreshAfterConflict = { repository.refresh() },
        onJobMessage = { msg -> repository.publishJobMessage(msg) },
        onResolveUpdatedEndpoint = { endpoint -> resolveUpdatedEndpointFromDiscovery(endpoint) },
    )

    val discoveredPcs: StateFlow<List<DiscoveredPc>> = discovery.discovered
    val discoveryActive: StateFlow<Boolean> = discovery.active

    private val _interruptedJob = MutableStateFlow<BridgeJobEntity?>(null)
    val interruptedJob: StateFlow<BridgeJobEntity?> = _interruptedJob.asStateFlow()

    val bridgeEnabled: StateFlow<Boolean> = preferences.bridgeEnabled
        .stateIn(scope, SharingStarted.Eagerly, false)

    val pairedPcs: StateFlow<List<PairedPc>> = pcRepository.pcs
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val hasPairedPc: StateFlow<Boolean> = pairedPcs.map { it.isNotEmpty() }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val allJobs: StateFlow<List<BridgeJobEntity>> = dao.observeJobs()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val activeJob: StateFlow<BridgeJobEntity?> = allJobs.map { list ->
        list.firstOrNull { it.state in BridgeJobState.ACTIVE_STATES }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val activeProgress: StateFlow<BridgeProgressUi?> = combine(
        bridgeEnabled,
        activeJob,
        interruptedJob,
    ) { enabled, job, interrupted ->
        if (!enabled || job == null) return@combine null
        val done = when (job.state) {
            BridgeJobState.PREPARING -> job.preparedCount
            BridgeJobState.UPLOADING -> job.uploadedCount
            BridgeJobState.BACKING_UP -> job.backedUpCount
            else -> job.taggedCount + job.failedCount + job.skippedCount
        }
        val totalForBar = if (job.state == BridgeJobState.BACKING_UP && job.taggedCount > 0) {
            job.taggedCount
        } else {
            job.totalItems
        }
        BridgeProgressUi(
            localJobId = job.localJobId,
            albumName = job.albumName,
            pcName = job.pcName,
            state = job.state,
            done = done,
            total = totalForBar,
            waitingFor = job.waitingFor,
            paused = job.state == BridgeJobState.PAUSED,
            interrupted = interrupted?.localJobId == job.localJobId,
            backupEnabled = job.backupEnabled,
            backedUp = job.backedUpCount,
        )
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private val _pcStatuses = MutableStateFlow<Map<String, PcLiveStatus>>(emptyMap())
    val pcStatuses: StateFlow<Map<String, PcLiveStatus>> = _pcStatuses.asStateFlow()

    @Volatile
    private var lastStatusRefreshMs: Long = 0L

    /** True when bridge is enabled and at least one paired, non-revoked PC was seen online. */
    val hasOnlinePc: StateFlow<Boolean> = combine(
        bridgeEnabled,
        pairedPcs,
        pcStatuses,
    ) { enabled, pcs, statuses ->
        enabled && pcs.any { pc ->
            val st = statuses[pc.bridgeId]
            st?.online == true && !st.revoked
        }
    }.stateIn(scope, SharingStarted.Eagerly, false)

    init {
        scope.launch {
            pcRepository.revertUnverifiedEndpoints()
            discovery.discovered.collect { list ->
                if (list.isNotEmpty()) {
                    reconcileDiscoveredEndpoints(list)
                }
            }
        }
    }

    fun observeJobItems(localJobId: String): Flow<List<BridgeJobItemEntity>> =
        dao.observeItemsForJob(localJobId)

    fun observeJobPreviewItems(localJobId: String, limit: Int = 4): Flow<List<BridgeJobItemEntity>> =
        dao.observePreviewItems(localJobId, limit)

    suspend fun setEnabled(enabled: Boolean) {
        preferences.setBridgeEnabled(enabled)
    }

    fun startDiscovery(usePickerFallback: Boolean = false) {
        discovery.start(usePickerFallback)
    }

    fun stopDiscovery() {
        discovery.stop()
    }

    suspend fun lastModelSigForAlbum(albumPath: String): String? =
        dao.lastCompletedModelSigForAlbum(albumPath)

    suspend fun isAlbumBackupEnabled(albumPath: String): Boolean =
        preferences.isAlbumBackupEnabled(albumPath)

    suspend fun pairManual(
        rawHostPort: String,
        sixDigitCode: String,
        appVersion: String,
        expectedSpkiPrefixHex: String? = null,
    ): PairAttemptResult {
        if (!LocalNetworkPermission.isGranted(appContext)) {
            return PairAttemptResult.Failed("Local network permission is required to connect to your PC.")
        }
        val parsed = BridgeHostParser.parseHostPort(rawHostPort)
            ?: return PairAttemptResult.Failed("Enter a valid PC IP address or host (for example 192.168.1.42).")
        val (host, port) = parsed
        val deviceName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android phone"
        return when (val result = api.probeAndPair(host, port, deviceName, appVersion, sixDigitCode, expectedSpkiPrefixHex)) {
            is BridgeApiResult.Success -> {
                val saved = pcRepository.savePaired(
                    pairResponse = result.value.response,
                    spkiSha256Hex = result.value.spkiSha256Hex,
                    host = host,
                    port = port,
                )
                refreshPcStatus(saved.bridgeId)
                PairAttemptResult.Paired(saved)
            }
            is BridgeApiResult.HttpError -> PairAttemptResult.Failed(result.message, result.code)
            is BridgeApiResult.NetworkError -> PairAttemptResult.Failed(
                "Can't reach PC at $host:$port. Check both devices are on the same Wi-Fi without client isolation.",
            )
            is BridgeApiResult.ProtocolIncompatible -> PairAttemptResult.Failed(result.message)
            is BridgeApiResult.PinMismatch -> PairAttemptResult.Failed(
                "Certificate mismatch (${result.expectedShort} vs ${result.actualShort}).",
            )
        }
    }

    suspend fun refreshPcStatus(bridgeId: String): PcLiveStatus? {
        val pc = pcRepository.get(bridgeId) ?: return null
        val endpoint = pcRepository.endpointFor(bridgeId)
        val now = System.currentTimeMillis()
        val info = api.fetchInfo(
            host = pc.lastHost,
            port = pc.lastPort,
            spkiPinHex = pc.spkiSha256,
            deviceId = endpoint?.deviceId,
            token = endpoint?.token,
        )
        val status = when (info) {
            is BridgeApiResult.Success -> {
                val res = info.value
                pcRepository.updateSeen(pc.bridgeId, pc.lastHost, pc.lastPort, res.tagger?.modelSig, now)
                PcLiveStatus(
                    bridgeId = pc.bridgeId,
                    online = true,
                    checkedAt = now,
                    modelSig = res.tagger?.modelSig,
                    busyWith = res.lease?.busyWith,
                    taggerReady = res.tagger?.ready ?: true,
                    revoked = false,
                    backupAllowed = res.backup?.allowed == true,
                    maxOriginalBytes = res.limits?.maxOriginalBytes ?: (500L * 1024L * 1024L),
                )
            }
            is BridgeApiResult.HttpError -> {
                if (info.code == "device_revoked") {
                    pcRepository.markRevoked(pc.bridgeId)
                    PcLiveStatus(
                        bridgeId = pc.bridgeId,
                        online = true,
                        checkedAt = now,
                        revoked = true,
                        error = "This PC removed this phone",
                    )
                } else {
                    PcLiveStatus(
                        bridgeId = pc.bridgeId,
                        online = false,
                        checkedAt = now,
                        error = info.message,
                    )
                }
            }
            is BridgeApiResult.ProtocolIncompatible -> PcLiveStatus(
                bridgeId = pc.bridgeId,
                online = false,
                checkedAt = now,
                error = info.message,
            )
            is BridgeApiResult.PinMismatch -> {
                pcRepository.revertAfterPinMismatch(pc.bridgeId, pc.lastHost, pc.lastPort)
                PcLiveStatus(
                    bridgeId = pc.bridgeId,
                    online = false,
                    checkedAt = now,
                    error = "PC certificate changed (${info.expectedShort} != ${info.actualShort}). Re-pair needed.",
                )
            }
            is BridgeApiResult.NetworkError -> PcLiveStatus(
                bridgeId = pc.bridgeId,
                online = false,
                checkedAt = now,
                error = "Offline or unreachable",
            )
        }
        _pcStatuses.value = _pcStatuses.value + (bridgeId to status)
        return status
    }

    suspend fun refreshAllPcStatuses() {
        lastStatusRefreshMs = System.currentTimeMillis()
        for (pc in pcRepository.list()) {
            refreshPcStatus(pc.bridgeId)
        }
    }

    /** Refreshes paired PC online status at most once per [maxAgeMs] when bridge is enabled. */
    suspend fun refreshAllPcStatusesIfStale(maxAgeMs: Long = 15_000L) {
        if (!bridgeEnabled.value || pairedPcs.value.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastStatusRefreshMs < maxAgeMs) return
        refreshAllPcStatuses()
    }

    suspend fun setDefaultPc(bridgeId: String) {
        pcRepository.setDefault(bridgeId)
    }

    suspend fun forgetPc(bridgeId: String) {
        val endpoint = pcRepository.endpointFor(bridgeId)
        if (endpoint != null) {
            runCatching { api.unpair(endpoint) }
        }
        pcRepository.removeLocal(bridgeId)
        _pcStatuses.value = _pcStatuses.value - bridgeId
    }

    suspend fun summarizeSelection(
        ids: Collection<Long>,
        albumPath: String,
        albumName: String,
    ): BridgeSelectionSummary {
        val items = repository.itemsByIds(ids)
        return planner.summarize(items, albumPath, albumName)
    }

    suspend fun estimateProxyBytes(imageIds: List<Long>): Long = withContext(Dispatchers.IO) {
        val items = repository.itemsByIds(imageIds.take(20))
        if (items.isEmpty()) return@withContext 0L
        val sampleMedianTotal = ProxyEncoder.estimateProxyBytes(items.map { File(it.path) }, sampleLimit = 20)
        if (items.isEmpty()) 0L else (sampleMedianTotal / items.size) * imageIds.size.toLong()
    }

    suspend fun startJob(
        imageIds: List<Long>,
        pcId: String,
        albumPath: String,
        albumName: String,
        policy: String,
        wifiOnly: Boolean,
        chargingOnly: Boolean,
        backupEnabled: Boolean = false,
    ): PlanJobResult {
        val pc = pcRepository.get(pcId)
            ?: return PlanJobResult.Rejected("Selected PC is no longer paired.")
        val items = repository.itemsByIds(imageIds)
        val planResult = planner.planJob(
            items = items,
            pc = pc,
            albumPath = albumPath,
            albumName = albumName,
            policy = policy,
            wifiOnly = wifiOnly,
            chargingOnly = chargingOnly,
            backupEnabled = backupEnabled,
        )
        if (planResult is PlanJobResult.Planned) {
            if (planResult.job.state in BridgeJobState.ACTIVE_STATES) {
                enqueueWorker(planResult.job)
            } else {
                repository.publishJobMessage("${planResult.job.albumName}: ${planResult.job.skippedCount} skipped")
            }
        }
        return planResult
    }

    suspend fun pauseJob(localJobId: String) {
        dao.updateJobState(localJobId, BridgeJobState.PAUSED, null, "Paused", System.currentTimeMillis())
        WorkManager.getInstance(appContext).cancelUniqueWork(BridgeJobWorker.uniqueWorkName(localJobId))
        _interruptedJob.value = null
    }

    suspend fun resumeJob(localJobId: String) {
        val job = dao.getJob(localJobId) ?: return
        if (job.state in BridgeJobState.TERMINAL_STATES) return
        dao.updateJobState(localJobId, BridgeJobState.RUNNING, null, null, System.currentTimeMillis())
        _interruptedJob.value = null
        enqueueWorker(job)
    }

    suspend fun cancelJob(localJobId: String) {
        val job = dao.getJob(localJobId) ?: return
        dao.updateJobState(localJobId, BridgeJobState.CANCELLED, null, null, System.currentTimeMillis())
        WorkManager.getInstance(appContext).cancelUniqueWork(BridgeJobWorker.uniqueWorkName(localJobId))
        _interruptedJob.value = null
        val endpoint = pcRepository.endpointFor(job.pcId)
        if (endpoint != null) {
            for (chunk in dao.chunksForJob(localJobId)) {
                val sid = chunk.serverJobId ?: continue
                runCatching { api.cancelJob(endpoint, sid) }
            }
        }
        runCatching { File(appContext.cacheDir, "bridge/$localJobId").deleteRecursively() }
    }

    suspend fun retryFailed(localJobId: String): PlanJobResult {
        val previous = dao.getJob(localJobId)
            ?: return PlanJobResult.Rejected("Job not found.")
        val pc = pcRepository.get(previous.pcId) ?: pcRepository.defaultOrFirst()
            ?: return PlanJobResult.Rejected("No paired PC available.")
        val wifiOnly = preferences.bridgeWifiOnly.first()
        val chargingOnly = preferences.bridgeChargingOnly.first()
        val res = planner.planRetryFailed(localJobId, repository, pc, wifiOnly, chargingOnly)
        if (res is PlanJobResult.Planned && res.job.state in BridgeJobState.ACTIVE_STATES) {
            enqueueWorker(res.job)
        }
        return res
    }

    suspend fun clearFinishedJobs() {
        dao.clearFinishedJobs(BridgeJobState.TERMINAL_STATES)
    }

    fun reconcileOnVisible() {
        scope.launch {
            val running = dao.findLatestJobInStates(BridgeJobState.RUNNING_STATES)
            if (running == null) {
                _interruptedJob.value = null
                return@launch
            }
            val infos = runCatching {
                WorkManager.getInstance(appContext)
                    .getWorkInfosForUniqueWork(BridgeJobWorker.uniqueWorkName(running.localJobId))
                    .get()
            }.getOrDefault(emptyList())
            val activeScheduled = infos.any {
                it.state == WorkInfo.State.RUNNING ||
                    it.state == WorkInfo.State.ENQUEUED ||
                    it.state == WorkInfo.State.BLOCKED
            }
            _interruptedJob.value = if (activeScheduled) null else running
        }
    }

    internal suspend fun runJobInWorker(
        localJobId: String,
        isStopped: () -> Boolean,
        stopReason: () -> Int,
        onProgress: suspend (EngineNotificationProgress) -> Unit,
    ): EngineOutcome = engine.run(localJobId, isStopped, stopReason, onProgress)

    internal suspend fun reconcileDiscoveredEndpoints(discovered: List<DiscoveredPc>) {
        val byId = discovered.associateBy { it.bridgeId }
        val paired = pcRepository.list()
        for (pc in paired) {
            val hit = byId[pc.bridgeId] ?: continue
            val hostChanged = hit.host != pc.lastHost || hit.port != pc.lastPort
            val accepted = hostChanged && discoveredHostAccepted(hit, pc.spkiSha256)
            if (accepted) {
                pcRepository.updateEndpoint(pc.bridgeId, hit.host, hit.port)
            }
            val currentStatus = _pcStatuses.value[pc.bridgeId]
            if (accepted || currentStatus == null || !currentStatus.online) {
                refreshPcStatus(pc.bridgeId)
            }
        }
    }

    internal suspend fun resolveUpdatedEndpointFromDiscovery(current: BridgeEndpoint): BridgeEndpoint? {
        val hit = discovery.discovered.value.firstOrNull { it.bridgeId == current.bridgeId } ?: return null
        if (!discoveredHostAccepted(hit, current.spkiSha256Hex)) return null
        if (hit.host != current.host || hit.port != current.port) {
            pcRepository.updateEndpoint(current.bridgeId, hit.host, hit.port)
            return current.copy(host = hit.host, port = hit.port)
        }
        return null
    }

    private fun discoveredHostAccepted(hit: DiscoveredPc, storedSpkiSha256: String): Boolean {
        if (!NsdTxtParser.spkiPrefixMatches(hit.spkiFingerprintPrefix, storedSpkiSha256)) return false
        if (pcRepository.isRejectedDiscovery(hit.bridgeId, hit.host, hit.port)) return false
        return true
    }

    private fun enqueueWorker(job: BridgeJobEntity) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (job.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresCharging(job.chargingOnly)
            .build()
        val request = OneTimeWorkRequestBuilder<BridgeJobWorker>()
            .setConstraints(constraints)
            .setInputData(
                workDataOf(
                    BridgeJobWorker.KEY_LOCAL_JOB_ID to job.localJobId,
                    BridgeJobWorker.KEY_ALBUM_NAME to job.albumName,
                    BridgeJobWorker.KEY_TOTAL to job.totalItems,
                ),
            )
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            BridgeJobWorker.uniqueWorkName(job.localJobId),
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        const val EXTRA_OPEN_TAG_ON_PC = "com.akoshreyu.seiri.OPEN_TAG_ON_PC"
    }
}
