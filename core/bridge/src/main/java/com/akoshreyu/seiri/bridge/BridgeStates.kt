/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

object BridgeJobState {
    const val PREPARING = "preparing"
    const val UPLOADING = "uploading"
    const val RUNNING = "running"
    const val BACKING_UP = "backing_up"
    const val PAUSED = "paused"
    const val COMPLETED = "completed"
    const val COMPLETED_WITH_ERRORS = "completedWithErrors"
    const val CANCELLED = "cancelled"
    const val FAILED = "failed"

    val ACTIVE_STATES = listOf(PREPARING, UPLOADING, RUNNING, BACKING_UP, PAUSED)
    val RUNNING_STATES = listOf(PREPARING, UPLOADING, RUNNING, BACKING_UP)
    val TERMINAL_STATES = listOf(COMPLETED, COMPLETED_WITH_ERRORS, CANCELLED, FAILED)
}

object BridgeItemState {
    const val DECLARED = "declared"
    const val PREPARED = "prepared"
    const val UPLOADED = "uploaded"
    const val QUEUED = "queued"
    const val TAGGING = "tagging"
    const val RESULT_READY = "result_ready"
    const val TAGGED = "tagged"
    const val FAILED = "failed"
    const val SKIPPED = "skipped"
}

object BridgeBackupState {
    const val NONE = "none"
    const val PENDING = "pending"
    const val BACKED_UP = "backed_up"
    const val FAILED = "failed"
    const val SKIPPED = "skipped"
}

data class BridgeProgressUi(
    val localJobId: String,
    val albumName: String,
    val pcName: String,
    val state: String,
    val done: Int,
    val total: Int,
    val waitingFor: String? = null,
    val paused: Boolean = false,
    val interrupted: Boolean = false,
    val backupEnabled: Boolean = false,
    val backedUp: Int = 0,
) {
    val fraction: Float
        get() = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
}

data class BridgeSelectionSummary(
    val imageIds: List<Long>,
    val albumPath: String,
    val albumName: String,
    val skippedVideos: Int,
    val alreadyTaggedCount: Int,
    val totalOrigBytes: Long,
    val estimatedProxyBytes: Long,
)

data class PcLiveStatus(
    val bridgeId: String,
    val online: Boolean,
    val checkedAt: Long,
    val modelSig: String? = null,
    val busyWith: String? = null,
    val taggerReady: Boolean = true,
    val revoked: Boolean = false,
    val error: String? = null,
    val backupAllowed: Boolean = false,
    val maxOriginalBytes: Long = 500L * 1024L * 1024L,
)
