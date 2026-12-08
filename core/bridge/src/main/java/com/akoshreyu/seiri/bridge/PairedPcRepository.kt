/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import com.akoshreyu.seiri.bridge.db.BridgeDao
import com.akoshreyu.seiri.bridge.db.PairedPcEntity
import com.akoshreyu.seiri.data.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap

data class PairedPc(
    val bridgeId: String,
    val name: String,
    val spkiSha256: String,
    val lastHost: String,
    val lastPort: Int,
    val deviceId: String,
    val isDefault: Boolean,
    val lastSeenAt: Long,
    val revoked: Boolean = false,
    val modelSig: String? = null,
)

class PairedPcRepository(
    private val dao: BridgeDao,
    private val preferences: UserPreferences,
    private val cipher: TokenCipher = AndroidKeystoreTokenCipher(),
) {
    /** Hosts that failed the SPKI pin after a discovery update. Cleared when that host later passes. */
    private val rejectedDiscovery = ConcurrentHashMap<String, String>()
    val pcs: Flow<List<PairedPc>> = combine(
        dao.observePcs(),
        preferences.bridgeDefaultPcId,
    ) { rows, defaultId ->
        rows.map { row ->
            row.toDomain(isDefault = if (defaultId != null) row.bridgeId == defaultId else row.isDefault)
        }
    }

    val defaultPc: Flow<PairedPc?> = pcs.map { list ->
        list.firstOrNull { it.isDefault } ?: list.firstOrNull()
    }

    suspend fun list(): List<PairedPc> {
        val defaultId = preferences.bridgeDefaultPcId.first()
        return dao.listPcs().map { row ->
            row.toDomain(isDefault = if (defaultId != null) row.bridgeId == defaultId else row.isDefault)
        }
    }

    suspend fun get(bridgeId: String): PairedPc? {
        val defaultId = preferences.bridgeDefaultPcId.first()
        return dao.getPc(bridgeId)?.let { row ->
            row.toDomain(isDefault = if (defaultId != null) row.bridgeId == defaultId else row.isDefault)
        }
    }

    suspend fun defaultOrFirst(): PairedPc? {
        val all = list()
        return all.firstOrNull { it.isDefault } ?: all.firstOrNull()
    }

    suspend fun endpointFor(bridgeId: String): BridgeEndpoint? {
        val entity = dao.getPc(bridgeId) ?: return null
        val plainToken = runCatching {
            cipher.decrypt(entity.encryptedToken, entity.tokenIv)
        }.getOrNull() ?: return null
        return BridgeEndpoint(
            bridgeId = entity.bridgeId,
            host = entity.lastHost,
            port = entity.lastPort,
            spkiSha256Hex = entity.spkiSha256,
            deviceId = entity.deviceId,
            token = plainToken,
        )
    }

    suspend fun savePaired(
        pairResponse: PairResponse,
        spkiSha256Hex: String,
        host: String,
        port: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): PairedPc {
        val encrypted = cipher.encrypt(pairResponse.token)
        val hadPcs = dao.listPcs().any { it.bridgeId != pairResponse.bridgeId }
        val makeDefault = !hadPcs || preferences.bridgeDefaultPcId.first() == null ||
            preferences.bridgeDefaultPcId.first() == pairResponse.bridgeId
        rejectedDiscovery.remove(pairResponse.bridgeId)
        val entity = PairedPcEntity(
            bridgeId = pairResponse.bridgeId,
            name = pairResponse.bridgeName,
            spkiSha256 = spkiSha256Hex,
            lastHost = host,
            lastPort = port,
            pinnedHost = host,
            pinnedPort = port,
            deviceId = pairResponse.deviceId,
            encryptedToken = encrypted.ciphertextBase64,
            tokenIv = encrypted.ivBase64,
            isDefault = makeDefault,
            lastSeenAt = nowMillis,
            revoked = false,
            modelSig = null,
        )
        dao.upsertPc(entity)
        if (makeDefault) {
            dao.setDefaultPc(entity.bridgeId)
            preferences.setBridgeDefaultPcId(entity.bridgeId)
        }
        return entity.toDomain(makeDefault)
    }

    suspend fun setDefault(bridgeId: String) {
        dao.setDefaultPc(bridgeId)
        preferences.setBridgeDefaultPcId(bridgeId)
    }

    suspend fun updateSeen(bridgeId: String, host: String, port: Int, modelSig: String? = null, nowMillis: Long = System.currentTimeMillis()) {
        dao.updatePcSeen(bridgeId, host, port, nowMillis)
        if (modelSig != null) {
            dao.updatePcModelSig(bridgeId, modelSig, nowMillis)
        }
        if (rejectedDiscovery[bridgeId] == discoveryKey(host, port)) {
            rejectedDiscovery.remove(bridgeId)
        }
    }

    suspend fun updateEndpoint(bridgeId: String, host: String, port: Int) {
        dao.updatePcEndpoint(bridgeId, host, port)
    }

    fun isRejectedDiscovery(bridgeId: String, host: String, port: Int): Boolean =
        rejectedDiscovery[bridgeId] == discoveryKey(host, port)

    /**
     * A pin failure on [failedHost] drops that discovery and restores the last host
     * whose certificate matched the stored SPKI.
     */
    suspend fun revertAfterPinMismatch(bridgeId: String, failedHost: String, failedPort: Int) {
        val entity = dao.getPc(bridgeId) ?: return
        val pinnedHost = entity.pinnedHost
        val pinnedPort = entity.pinnedPort
        if (pinnedHost.isNotBlank() && pinnedPort in 1..65535 &&
            (failedHost != pinnedHost || failedPort != pinnedPort)
        ) {
            rejectedDiscovery[bridgeId] = discoveryKey(failedHost, failedPort)
        }
        restorePinned(entity)
    }

    /** Drops a discovered address that never completed a pinned handshake (for example after process death). */
    suspend fun revertUnverifiedEndpoints() {
        for (row in dao.listPcs()) {
            restorePinned(row)
        }
    }

    private suspend fun restorePinned(entity: PairedPcEntity) {
        val pinnedHost = entity.pinnedHost
        val pinnedPort = entity.pinnedPort
        if (pinnedHost.isBlank() || pinnedPort !in 1..65535) return
        if (entity.lastHost == pinnedHost && entity.lastPort == pinnedPort) return
        dao.updatePcEndpoint(entity.bridgeId, pinnedHost, pinnedPort)
    }

    private fun discoveryKey(host: String, port: Int) = "$host\u0000$port"

    suspend fun markRevoked(bridgeId: String) {
        dao.markPcRevoked(bridgeId)
    }

    suspend fun removeLocal(bridgeId: String) {
        dao.deletePc(bridgeId)
        val remaining = dao.listPcs()
        if (preferences.bridgeDefaultPcId.first() == bridgeId) {
            val next = remaining.firstOrNull()?.bridgeId
            preferences.setBridgeDefaultPcId(next)
            if (next != null) dao.setDefaultPc(next)
        }
    }

    private fun PairedPcEntity.toDomain(isDefault: Boolean) = PairedPc(
        bridgeId = bridgeId,
        name = name,
        spkiSha256 = spkiSha256,
        lastHost = lastHost,
        lastPort = lastPort,
        deviceId = deviceId,
        isDefault = isDefault,
        lastSeenAt = lastSeenAt,
        revoked = revoked,
        modelSig = modelSig,
    )
}
