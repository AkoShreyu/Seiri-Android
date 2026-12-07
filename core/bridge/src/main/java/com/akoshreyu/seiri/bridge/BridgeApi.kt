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
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.SocketFactory
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

data class BridgeEndpoint(
    val bridgeId: String,
    val host: String,
    val port: Int,
    val spkiSha256Hex: String,
    val deviceId: String,
    val token: String,
)

data class PairedDeviceResult(
    val response: PairResponse,
    val spkiSha256Hex: String,
)

sealed interface PutProxyResult {
    data class Ok(val response: PutChunkResponse) : PutProxyResult
    data class OffsetMismatch(val currentOffset: Long) : PutProxyResult
}

sealed interface BridgeApiResult<out T> {
    data class Success<T>(val value: T) : BridgeApiResult<T>
    data class HttpError(
        val status: Int,
        val code: String,
        val message: String,
        val retryAfterSec: Int? = null,
    ) : BridgeApiResult<Nothing>

    data class NetworkError(val message: String, val cause: Throwable? = null) : BridgeApiResult<Nothing>
    data class ProtocolIncompatible(val message: String) : BridgeApiResult<Nothing>
    data class PinMismatch(val expectedShort: String, val actualShort: String) : BridgeApiResult<Nothing>
}

interface BridgeApi {
    suspend fun fetchInfo(
        host: String,
        port: Int,
        spkiPinHex: String?,
        deviceId: String? = null,
        token: String? = null,
    ): BridgeApiResult<BridgeInfoResponse>

    suspend fun probeAndPair(
        host: String,
        port: Int,
        deviceName: String,
        appVersion: String,
        sixDigitCode: String,
        expectedSpkiPrefixHex: String? = null,
    ): BridgeApiResult<PairedDeviceResult>

    suspend fun unpair(endpoint: BridgeEndpoint): BridgeApiResult<Unit>

    suspend fun createJob(
        endpoint: BridgeEndpoint,
        request: CreateJobRequest,
    ): BridgeApiResult<CreateJobResponse>

    suspend fun getJobStatus(
        endpoint: BridgeEndpoint,
        serverJobId: String,
    ): BridgeApiResult<JobStatusResponse>

    suspend fun headProxyOffset(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        itemKey: String,
    ): BridgeApiResult<Long>

    suspend fun putProxy(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        itemKey: String,
        offset: Long,
        proxyFile: File,
    ): BridgeApiResult<PutProxyResult>

    suspend fun headOriginalOffset(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        itemKey: String,
    ): BridgeApiResult<Long>

    suspend fun putOriginalChunk(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        itemKey: String,
        offset: Long,
        chunkBytes: Int,
        originalFile: File,
        originalSha256Hex: String,
    ): BridgeApiResult<PutProxyResult>

    suspend fun getResults(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        afterSeq: Int,
        limit: Int = 500,
    ): BridgeApiResult<ResultsResponse>

    suspend fun ackResults(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        upToSeq: Int,
    ): BridgeApiResult<Unit>

    suspend fun cancelJob(
        endpoint: BridgeEndpoint,
        serverJobId: String,
    ): BridgeApiResult<Unit>

    suspend fun deleteJob(
        endpoint: BridgeEndpoint,
        serverJobId: String,
    ): BridgeApiResult<Unit>
}

object BridgeHostParser {
    fun parseHostPort(
        raw: String,
        defaultPort: Int = BridgeContract.DEFAULT_PORT,
    ): Pair<String, Int>? {
        val trimmed = raw.trim().removeSuffix("/")
        if (trimmed.isEmpty()) return null
        val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
        val host = uri.host?.trim()?.removePrefix("[")?.removeSuffix("]") ?: return null
        if (host.isEmpty()) return null
        val port = if (uri.port in 1..65535) uri.port else defaultPort
        return host to port
    }

    fun checkProtocolCompatibility(range: BridgeProtocolRange): String? = when {
        range.max < BridgeContract.PROTOCOL_MIN ->
            "PC Seiri Bridge is outdated (protocol v${range.max}). Update Seiri Bridge on your PC."
        BridgeContract.PROTOCOL_MAX < range.min ->
            "Seiri on this phone is outdated (bridge requires v${range.min}). Update Seiri on this phone."
        else -> null
    }
}

class HttpBridgeApi(
    private val context: Context,
) : BridgeApi {
    override suspend fun fetchInfo(
        host: String,
        port: Int,
        spkiPinHex: String?,
        deviceId: String?,
        token: String?,
    ): BridgeApiResult<BridgeInfoResponse> = withContext(Dispatchers.IO) {
        val auth = if (!deviceId.isNullOrBlank() && !token.isNullOrBlank()) "$deviceId.$token" else null
        executeJson<BridgeInfoResponse>(
            method = "GET",
            host = host,
            port = port,
            path = "/v1/info",
            spkiPinHex = spkiPinHex,
            bearer = auth,
            bodyJson = null,
            timeoutMs = CONNECT_TIMEOUT_MS,
        ).let { result ->
            if (result is BridgeApiResult.Success) {
                val incompatible = BridgeHostParser.checkProtocolCompatibility(result.value.protocol)
                if (incompatible != null) {
                    return@withContext BridgeApiResult.ProtocolIncompatible(incompatible)
                }
            }
            result
        }
    }

    override suspend fun probeAndPair(
        host: String,
        port: Int,
        deviceName: String,
        appVersion: String,
        sixDigitCode: String,
        expectedSpkiPrefixHex: String?,
    ): BridgeApiResult<PairedDeviceResult> = withContext(Dispatchers.IO) {
        val normalizedCode = sixDigitCode.replace("-", "").trim()
        if (normalizedCode.length != 6 || normalizedCode.any { !it.isDigit() }) {
            return@withContext BridgeApiResult.HttpError(
                status = 400,
                code = "pairing_failed",
                message = "Enter the 6-digit pairing code shown on your PC.",
            )
        }

        // First probe TLS & /v1/info without pinning so we capture the leaf SPKI once,
        // then immediately send POST /v1/pair pinned to that exact SPKI.
        val capturedSpki = arrayOfNulls<ByteArray>(1)
        val probeTm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull() ?: throw CertificateException("No server certificate")
                capturedSpki[0] = BridgeCrypto.spkiSha256(leaf)
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

        val infoResult = executeWithTrustManager<BridgeInfoResponse>(
            method = "GET",
            host = host,
            port = port,
            path = "/v1/info",
            trustManager = probeTm,
            bearer = null,
            bodyJson = null,
            timeoutMs = CONNECT_TIMEOUT_MS,
        )
        when (infoResult) {
            is BridgeApiResult.Success -> {
                BridgeHostParser.checkProtocolCompatibility(infoResult.value.protocol)?.let { msg ->
                    return@withContext BridgeApiResult.ProtocolIncompatible(msg)
                }
                if (!infoResult.value.pairingOpen) {
                    return@withContext BridgeApiResult.HttpError(
                        status = 403,
                        code = "pairing_closed",
                        message = "Pairing window is closed on this PC. Open 'Pair a phone' in Seiri Bridge.",
                    )
                }
            }
            is BridgeApiResult.HttpError -> return@withContext infoResult
            is BridgeApiResult.NetworkError -> return@withContext infoResult
            is BridgeApiResult.ProtocolIncompatible -> return@withContext infoResult
            is BridgeApiResult.PinMismatch -> return@withContext infoResult
        }

        val spkiBytes = capturedSpki[0]
            ?: return@withContext BridgeApiResult.NetworkError("Server did not present a TLS certificate.")
        val spkiHex = with(BridgeCrypto) { spkiBytes.toHexLower() }
        val expectedPin = expectedSpkiPrefixHex?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (expectedPin != null && !spkiHex.startsWith(expectedPin)) {
            return@withContext BridgeApiResult.PinMismatch(expectedPin.take(8), spkiHex.take(8))
        }
        val nonce = BridgeCrypto.randomNonce(16)
        val clientProof = BridgeCrypto.computePairingProof(
            sixDigitCode = normalizedCode,
            label = "cli",
            clientNonce = nonce,
            spkiSha256 = spkiBytes,
        )
        val pairReq = PairRequest(
            deviceName = deviceName.ifBlank { "Android phone" },
            platform = "android",
            appVersion = appVersion,
            clientNonce = BridgeCrypto.base64Encode(nonce),
            proof = BridgeCrypto.base64Encode(clientProof),
        )

        val pairResult = executeJson<PairResponse>(
            method = "POST",
            host = host,
            port = port,
            path = "/v1/pair",
            spkiPinHex = spkiHex,
            bearer = null,
            bodyJson = BridgeJson.encodeToString(PairRequest.serializer(), pairReq),
            timeoutMs = CONNECT_TIMEOUT_MS,
        )
        when (pairResult) {
            is BridgeApiResult.Success -> {
                val res = pairResult.value
                BridgeHostParser.checkProtocolCompatibility(res.protocol)?.let { msg ->
                    return@withContext BridgeApiResult.ProtocolIncompatible(msg)
                }
                val expectedServerProof = BridgeCrypto.computePairingProof(
                    sixDigitCode = normalizedCode,
                    label = "srv",
                    clientNonce = nonce,
                    spkiSha256 = spkiBytes,
                )
                val actualServerProof = runCatching { BridgeCrypto.base64Decode(res.serverProof) }.getOrNull()
                if (actualServerProof == null || !BridgeCrypto.constantTimeEquals(expectedServerProof, actualServerProof)) {
                    return@withContext BridgeApiResult.HttpError(
                        status = 403,
                        code = "pairing_failed",
                        message = "PC server proof verification failed. Check the pairing code and try again.",
                    )
                }
                BridgeApiResult.Success(PairedDeviceResult(res, spkiHex))
            }
            is BridgeApiResult.HttpError -> pairResult
            is BridgeApiResult.NetworkError -> pairResult
            is BridgeApiResult.ProtocolIncompatible -> pairResult
            is BridgeApiResult.PinMismatch -> pairResult
        }
    }

    override suspend fun unpair(endpoint: BridgeEndpoint): BridgeApiResult<Unit> =
        withContext(Dispatchers.IO) {
            executeEmpty(
                method = "DELETE",
                host = endpoint.host,
                port = endpoint.port,
                path = "/v1/devices/me",
                spkiPinHex = endpoint.spkiSha256Hex,
                bearer = "${endpoint.deviceId}.${endpoint.token}",
                bodyJson = null,
            )
        }

    override suspend fun createJob(
        endpoint: BridgeEndpoint,
        request: CreateJobRequest,
    ): BridgeApiResult<CreateJobResponse> = withContext(Dispatchers.IO) {
        executeJson(
            method = "POST",
            host = endpoint.host,
            port = endpoint.port,
            path = "/v1/jobs",
            spkiPinHex = endpoint.spkiSha256Hex,
            bearer = "${endpoint.deviceId}.${endpoint.token}",
            bodyJson = BridgeJson.encodeToString(CreateJobRequest.serializer(), request),
        )
    }

    override suspend fun getJobStatus(
        endpoint: BridgeEndpoint,
        serverJobId: String,
    ): BridgeApiResult<JobStatusResponse> = withContext(Dispatchers.IO) {
        executeJson(
            method = "GET",
            host = endpoint.host,
            port = endpoint.port,
            path = "/v1/jobs/$serverJobId",
            spkiPinHex = endpoint.spkiSha256Hex,
            bearer = "${endpoint.deviceId}.${endpoint.token}",
            bodyJson = null,
        )
    }

    override suspend fun headProxyOffset(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        itemKey: String,
    ): BridgeApiResult<Long> = headUploadOffset(
        endpoint = endpoint,
        path = "/v1/jobs/$serverJobId/items/$itemKey/proxy",
    )

    override suspend fun putProxy(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        itemKey: String,
        offset: Long,
        proxyFile: File,
    ): BridgeApiResult<PutProxyResult> = putFileSlice(
        endpoint = endpoint,
        path = "/v1/jobs/$serverJobId/items/$itemKey/proxy?offset=${offset.coerceAtLeast(0L)}",
        offset = offset,
        maxSliceBytes = Long.MAX_VALUE,
        file = proxyFile,
        contentSha256Hex = itemKey,
    )

    override suspend fun headOriginalOffset(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        itemKey: String,
    ): BridgeApiResult<Long> = headUploadOffset(
        endpoint = endpoint,
        path = "/v1/jobs/$serverJobId/items/$itemKey/original",
    )

    override suspend fun putOriginalChunk(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        itemKey: String,
        offset: Long,
        chunkBytes: Int,
        originalFile: File,
        originalSha256Hex: String,
    ): BridgeApiResult<PutProxyResult> = putFileSlice(
        endpoint = endpoint,
        path = "/v1/jobs/$serverJobId/items/$itemKey/original?offset=${offset.coerceAtLeast(0L)}",
        offset = offset,
        maxSliceBytes = chunkBytes.toLong().coerceAtLeast(64 * 1024L),
        file = originalFile,
        contentSha256Hex = originalSha256Hex,
    )

    private suspend fun headUploadOffset(
        endpoint: BridgeEndpoint,
        path: String,
    ): BridgeApiResult<Long> = withContext(Dispatchers.IO) {
        var conn: HttpsURLConnection? = null
        try {
            conn = openConnection(
                method = "HEAD",
                host = endpoint.host,
                port = endpoint.port,
                path = path,
                trustManager = pinnedTrustManager(endpoint.spkiSha256Hex),
                bearer = "${endpoint.deviceId}.${endpoint.token}",
                timeoutMs = IO_TIMEOUT_MS,
            )
            val code = conn.responseCode
            if (code in 200..299) {
                val offset = conn.getHeaderField(BridgeContract.HEADER_UPLOAD_OFFSET)?.toLongOrNull() ?: 0L
                BridgeApiResult.Success(offset.coerceAtLeast(0L))
            } else {
                parseError(conn, code)
            }
        } catch (e: Exception) {
            mapConnectionFailure(e, "Network error")
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun putFileSlice(
        endpoint: BridgeEndpoint,
        path: String,
        offset: Long,
        maxSliceBytes: Long,
        file: File,
        contentSha256Hex: String,
    ): BridgeApiResult<PutProxyResult> = withContext(Dispatchers.IO) {
        if (!file.isFile) {
            return@withContext BridgeApiResult.NetworkError("Upload file is missing: ${file.name}")
        }
        val fileLen = file.length()
        val startOffset = offset.coerceIn(0L, fileLen)
        val remaining = (fileLen - startOffset).coerceAtMost(maxSliceBytes)
        var conn: HttpsURLConnection? = null
        try {
            conn = openConnection(
                method = "PUT",
                host = endpoint.host,
                port = endpoint.port,
                path = path,
                trustManager = pinnedTrustManager(endpoint.spkiSha256Hex),
                bearer = "${endpoint.deviceId}.${endpoint.token}",
                timeoutMs = IO_TIMEOUT_MS,
            ).apply {
                doOutput = true
                setRequestProperty("Content-Type", "application/octet-stream")
                setRequestProperty(BridgeContract.HEADER_CONTENT_SHA256, contentSha256Hex)
                setFixedLengthStreamingMode(remaining)
            }

            FileInputStream(file).use { input ->
                if (startOffset > 0L) {
                    var skipped = 0L
                    while (skipped < startOffset) {
                        val step = input.skip(startOffset - skipped)
                        if (step <= 0L) {
                            if (input.read() < 0) break
                            skipped += 1L
                        } else {
                            skipped += step
                        }
                    }
                }
                conn.outputStream.use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var left = remaining
                    while (left > 0L) {
                        val toRead = minOf(buffer.size.toLong(), left).toInt()
                        val read = input.read(buffer, 0, toRead)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        left -= read
                    }
                    out.flush()
                }
            }

            val code = conn.responseCode
            val bodyText = readStream(if (code in 200..299) conn.inputStream else conn.errorStream)
            when {
                code in 200..299 -> {
                    val dto = BridgeJson.decodeFromString(PutChunkResponse.serializer(), bodyText)
                    BridgeApiResult.Success(PutProxyResult.Ok(dto))
                }
                code == 409 -> {
                    val conflict = runCatching {
                        BridgeJson.decodeFromString(PutConflictResponse.serializer(), bodyText)
                    }.getOrNull()
                    if (conflict != null) {
                        BridgeApiResult.Success(PutProxyResult.OffsetMismatch(conflict.offset))
                    } else {
                        parseErrorBody(code, bodyText)
                    }
                }
                else -> parseErrorBody(code, bodyText)
            }
        } catch (e: Exception) {
            mapConnectionFailure(e, "Upload failed")
        } finally {
            conn?.disconnect()
        }
    }

    override suspend fun getResults(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        afterSeq: Int,
        limit: Int,
    ): BridgeApiResult<ResultsResponse> = withContext(Dispatchers.IO) {
        executeJson(
            method = "GET",
            host = endpoint.host,
            port = endpoint.port,
            path = "/v1/jobs/$serverJobId/results?after=$afterSeq&limit=$limit",
            spkiPinHex = endpoint.spkiSha256Hex,
            bearer = "${endpoint.deviceId}.${endpoint.token}",
            bodyJson = null,
        )
    }

    override suspend fun ackResults(
        endpoint: BridgeEndpoint,
        serverJobId: String,
        upToSeq: Int,
    ): BridgeApiResult<Unit> = withContext(Dispatchers.IO) {
        executeEmpty(
            method = "POST",
            host = endpoint.host,
            port = endpoint.port,
            path = "/v1/jobs/$serverJobId/ack",
            spkiPinHex = endpoint.spkiSha256Hex,
            bearer = "${endpoint.deviceId}.${endpoint.token}",
            bodyJson = BridgeJson.encodeToString(AckRequest.serializer(), AckRequest(upToSeq)),
        )
    }

    override suspend fun cancelJob(
        endpoint: BridgeEndpoint,
        serverJobId: String,
    ): BridgeApiResult<Unit> = withContext(Dispatchers.IO) {
        executeEmpty(
            method = "POST",
            host = endpoint.host,
            port = endpoint.port,
            path = "/v1/jobs/$serverJobId/cancel",
            spkiPinHex = endpoint.spkiSha256Hex,
            bearer = "${endpoint.deviceId}.${endpoint.token}",
            bodyJson = null,
        )
    }

    override suspend fun deleteJob(
        endpoint: BridgeEndpoint,
        serverJobId: String,
    ): BridgeApiResult<Unit> = withContext(Dispatchers.IO) {
        executeEmpty(
            method = "DELETE",
            host = endpoint.host,
            port = endpoint.port,
            path = "/v1/jobs/$serverJobId",
            spkiPinHex = endpoint.spkiSha256Hex,
            bearer = "${endpoint.deviceId}.${endpoint.token}",
            bodyJson = null,
        )
    }

    private inline fun <reified T> executeJson(
        method: String,
        host: String,
        port: Int,
        path: String,
        spkiPinHex: String?,
        bearer: String?,
        bodyJson: String?,
        timeoutMs: Int = IO_TIMEOUT_MS,
    ): BridgeApiResult<T> {
        val tm = if (spkiPinHex != null) pinnedTrustManager(spkiPinHex) else trustAllSingleUse()
        return executeWithTrustManager(method, host, port, path, tm, bearer, bodyJson, timeoutMs)
    }

    private inline fun <reified T> executeWithTrustManager(
        method: String,
        host: String,
        port: Int,
        path: String,
        trustManager: X509TrustManager,
        bearer: String?,
        bodyJson: String?,
        timeoutMs: Int,
    ): BridgeApiResult<T> {
        var conn: HttpsURLConnection? = null
        return try {
            conn = openConnection(method, host, port, path, trustManager, bearer, timeoutMs)
            if (bodyJson != null) {
                val bytes = bodyJson.toByteArray(Charsets.UTF_8)
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val code = conn.responseCode
            val text = readStream(if (code in 200..299) conn.inputStream else conn.errorStream)
            if (code in 200..299) {
                BridgeApiResult.Success(BridgeJson.decodeFromString<T>(text))
            } else {
                parseErrorBody(code, text)
            }
        } catch (e: Exception) {
            mapConnectionFailure(e, "Connection failed")
        } finally {
            conn?.disconnect()
        }
    }

    private fun executeEmpty(
        method: String,
        host: String,
        port: Int,
        path: String,
        spkiPinHex: String,
        bearer: String?,
        bodyJson: String?,
    ): BridgeApiResult<Unit> {
        var conn: HttpsURLConnection? = null
        return try {
            conn = openConnection(method, host, port, path, pinnedTrustManager(spkiPinHex), bearer, IO_TIMEOUT_MS)
            if (bodyJson != null) {
                val bytes = bodyJson.toByteArray(Charsets.UTF_8)
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val code = conn.responseCode
            if (code in 200..299) {
                BridgeApiResult.Success(Unit)
            } else {
                parseError(conn, code)
            }
        } catch (e: Exception) {
            mapConnectionFailure(e, "Connection failed")
        } finally {
            conn?.disconnect()
        }
    }

    private fun openConnection(
        method: String,
        host: String,
        port: Int,
        path: String,
        trustManager: X509TrustManager,
        bearer: String?,
        timeoutMs: Int,
    ): HttpsURLConnection {
        val ssl = SSLContext.getInstance("TLS")
        ssl.init(null, arrayOf(trustManager), SecureRandom())
        val wifiNetwork = resolveWifiNetworkIfNeeded(host)
        val socketFactory: SSLSocketFactory = if (wifiNetwork != null) {
            NetworkBoundSslSocketFactory(ssl.socketFactory, wifiNetwork.socketFactory)
        } else {
            ssl.socketFactory
        }

        val urlHost = if (':' in host && !host.startsWith("[")) "[$host]" else host
        val url = URI("https://$urlHost:$port$path").toURL()
        val conn = (wifiNetwork?.openConnection(url) ?: url.openConnection()) as HttpsURLConnection
        conn.sslSocketFactory = socketFactory
        // Hostname verification is replaced by SPKI certificate pinning (§4).
        conn.hostnameVerifier = HostnameVerifier { _, _ -> true }
        conn.requestMethod = method
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.useCaches = false
        conn.setRequestProperty(BridgeContract.HEADER_PROTOCOL, BridgeContract.PROTOCOL_VERSION.toString())
        if (!bearer.isNullOrBlank()) {
            conn.setRequestProperty("Authorization", "Bearer $bearer")
        }
        return conn
    }

    private fun resolveWifiNetworkIfNeeded(host: String): Network? {
        if (host == "10.0.2.2" || host == "127.0.0.1" || host == "::1" || host.equals("localhost", ignoreCase = true)) {
            return null
        }
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val active = cm.activeNetwork
        if (active != null && cm.getNetworkCapabilities(active)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            return active
        }
        @Suppress("DEPRECATION")
        return cm.allNetworks.firstOrNull { net ->
            cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    private fun parseError(conn: HttpsURLConnection, status: Int): BridgeApiResult.HttpError {
        val text = readStream(conn.errorStream)
        return parseErrorBody(status, text)
    }

    internal fun parseErrorBody(status: Int, text: String): BridgeApiResult.HttpError {
        val parsed = runCatching {
            BridgeJson.decodeFromString(BridgeErrorEnvelope.serializer(), text)
        }.getOrNull()?.error
        if (parsed != null) {
            return BridgeApiResult.HttpError(
                status = status,
                code = parsed.code,
                message = parsed.message,
                retryAfterSec = parsed.retryAfterSec,
            )
        }
        return BridgeApiResult.HttpError(
            status = status,
            code = if (status == 401) "unauthorized" else "http_$status",
            message = text.ifBlank { "HTTP $status" },
        )
    }

    internal fun mapConnectionFailure(e: Throwable, fallbackMessage: String): BridgeApiResult<Nothing> {
        var cur: Throwable? = e
        while (cur != null) {
            if (cur is PinMismatchException) {
                return BridgeApiResult.PinMismatch(cur.expectedShort, cur.actualShort)
            }
            cur = cur.cause
        }
        return BridgeApiResult.NetworkError(e.message ?: fallbackMessage, e)
    }

    private fun readStream(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    internal fun pinnedTrustManager(expectedPinHex: String): X509TrustManager {
        val expected = expectedPinHex.lowercase()
        return object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull() ?: throw CertificateException("No server certificate")
                val actual = BridgeCrypto.spkiSha256Hex(leaf)
                if (!actual.equals(expected, ignoreCase = true)) {
                    throw PinMismatchException(expected.take(8), actual.take(8))
                }
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
    }

    private fun trustAllSingleUse(): X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    internal class PinMismatchException(
        val expectedShort: String,
        val actualShort: String,
    ) : CertificateException("PC TLS certificate changed (expected $expectedShort, got $actualShort)")

    private class NetworkBoundSslSocketFactory(
        private val delegate: SSLSocketFactory,
        private val rawFactory: SocketFactory,
    ) : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
        override fun createSocket(): Socket = delegate.createSocket()
        override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket =
            delegate.createSocket(s, host, port, autoClose)
        override fun createSocket(host: String, port: Int): Socket =
            delegate.createSocket(rawFactory.createSocket(host, port), host, port, true)
        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            delegate.createSocket(rawFactory.createSocket(host, port, localHost, localPort), host, port, true)
        override fun createSocket(host: InetAddress, port: Int): Socket =
            delegate.createSocket(rawFactory.createSocket(host, port), host.hostAddress ?: "", port, true)
        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
            delegate.createSocket(rawFactory.createSocket(address, port, localAddress, localPort), address.hostAddress ?: "", port, true)
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 8_000
        const val IO_TIMEOUT_MS = 30_000
    }
}
