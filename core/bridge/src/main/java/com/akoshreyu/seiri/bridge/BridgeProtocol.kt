/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object BridgeContract {
    const val CONTRACT_ID = "seiri-bridge-contract/1.0"
    const val PROTOCOL_MIN = 1
    const val PROTOCOL_MAX = 1
    const val PROTOCOL_VERSION = 1
    const val HEADER_PROTOCOL = "X-Seiri-Protocol"
    const val HEADER_CONTENT_SHA256 = "X-Content-SHA256"
    const val HEADER_UPLOAD_OFFSET = "Upload-Offset"
    const val DEFAULT_PORT = 47821
    const val MAX_ITEMS_PER_JOB = 2000
    const val TAG_INPUT_EDGE = 448
}

val BridgeJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

@Serializable
data class BridgeProtocolRange(
    val min: Int,
    val max: Int,
)

@Serializable
data class BridgeModelInfo(
    val id: String,
    val sha256: String,
    val preprocess: String,
    val general: Float,
    val character: Float,
)

@Serializable
data class BridgeTaggerInfo(
    val ready: Boolean,
    val provider: String,
    val models: List<BridgeModelInfo> = emptyList(),
    val modelSig: String = "",
    val maxTags: Int = 128,
)

@Serializable
data class BridgeLimits(
    val maxItemsPerJob: Int = BridgeContract.MAX_ITEMS_PER_JOB,
    val maxProxyBytes: Long = 5L * 1024L * 1024L,
    val maxOriginalBytes: Long = 500L * 1024L * 1024L,
    val tagInputEdge: Int = BridgeContract.TAG_INPUT_EDGE,
    val uploadChunkBytes: Int = 1_048_576,
)

@Serializable
data class BridgeLeaseInfo(
    val busyWith: String? = null,
)

@Serializable
data class BridgeQueueInfo(
    val pendingJobs: Int = 0,
)

@Serializable
data class BridgeBackupInfo(
    val allowed: Boolean = false,
)

@Serializable
data class BridgeInfoResponse(
    val bridgeId: String,
    val name: String,
    val protocol: BridgeProtocolRange,
    val pairingOpen: Boolean,
    val bridgeVersion: String? = null,
    val tagger: BridgeTaggerInfo? = null,
    val limits: BridgeLimits? = null,
    val lease: BridgeLeaseInfo? = null,
    val queue: BridgeQueueInfo? = null,
    val backup: BridgeBackupInfo? = null,
)

@Serializable
data class PairRequest(
    val deviceName: String,
    val platform: String = "android",
    val appVersion: String,
    val clientNonce: String,
    val proof: String,
)

@Serializable
data class PairResponse(
    val deviceId: String,
    val token: String,
    val bridgeId: String,
    val bridgeName: String,
    val protocol: BridgeProtocolRange,
    val serverProof: String,
)

@Serializable
data class BridgeJobSource(
    val albumPath: String? = null,
    val albumName: String? = null,
)

@Serializable
data class BridgeJobOptions(
    val profile: String = "android",
    val backup: Boolean = false,
    val policy: String = "merge",
)

@Serializable
data class BridgeCreateJobItem(
    val itemKey: String,
    val ext: String,
    val origName: String,
    val origBytes: Long,
    val proxyBytes: Long,
    val width: Int,
    val height: Int,
)

@Serializable
data class CreateJobRequest(
    val clientJobId: String,
    val source: BridgeJobSource? = null,
    val options: BridgeJobOptions = BridgeJobOptions(),
    val items: List<BridgeCreateJobItem>,
)

@Serializable
data class CreatedItemStatus(
    val itemKey: String,
    val state: String,
    val error: String? = null,
)

@Serializable
data class CreateJobResponse(
    val jobId: String,
    val state: String,
    val uploadChunkBytes: Int,
    val items: List<CreatedItemStatus>,
)

@Serializable
data class BridgeJobCounts(
    val total: Int,
    val uploaded: Int,
    val tagged: Int,
    val failed: Int,
    val skipped: Int,
)

@Serializable
data class BridgeJobQueueStatus(
    val position: Int = 0,
    val waitingFor: String? = null,
)

@Serializable
data class JobStatusResponse(
    val jobId: String,
    val state: String,
    val counts: BridgeJobCounts,
    val queue: BridgeJobQueueStatus = BridgeJobQueueStatus(),
    val lastSeq: Int = 0,
    val modelSig: String? = null,
    val message: String? = null,
)

@Serializable
data class PutChunkResponse(
    val offset: Long,
    val complete: Boolean,
)

@Serializable
data class PutConflictResponse(
    val offset: Long,
)

@Serializable
data class BridgeTagResult(
    val seq: Int,
    val itemKey: String,
    val status: String,
    val sidecar: String? = null,
    val tagCount: Int? = null,
    val rating: String? = null,
    val modelSig: String? = null,
    val error: String? = null,
    val message: String? = null,
    val retryable: Boolean? = null,
)

@Serializable
data class ResultsResponse(
    val lastSeq: Int,
    val done: Boolean,
    val results: List<BridgeTagResult>,
)

@Serializable
data class AckRequest(
    val upToSeq: Int,
)

@Serializable
data class BridgeErrorDetail(
    val code: String,
    val message: String,
    val retryAfterSec: Int? = null,
)

@Serializable
data class BridgeErrorEnvelope(
    val error: BridgeErrorDetail,
)

object BridgePolicy {
    const val MERGE = "merge"
    const val REPLACE = "replace"

    fun normalize(value: String?): String = if (value == REPLACE) REPLACE else MERGE
}
