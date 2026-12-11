/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.akoshreyu.seiri.bridge.db.BridgeDatabase
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.data.db.SeiriDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BridgeDiscoverySecurityTest {
    private lateinit var tempRoot: File
    private lateinit var indexDb: SeiriDatabase
    private lateinit var bridgeDb: BridgeDatabase
    private lateinit var preferences: UserPreferences
    private lateinit var repository: MediaRepository
    private lateinit var pcRepository: PairedPcRepository
    private lateinit var discovery: MutablePcDiscovery
    private lateinit var api: ScriptedInfoApi
    private lateinit var controller: BridgeController

    private val spki = "a".repeat(64)

    @Before
    fun setUp() = runBlocking {
        tempRoot = Files.createTempDirectory("seiri-disc-sec").toFile()
        val context = ApplicationProvider.getApplicationContext<Application>()
        preferences = UserPreferences(
            PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) {
                File(tempRoot, "prefs.preferences_pb")
            },
        )
        indexDb = Room.inMemoryDatabaseBuilder(context, SeiriDatabase::class.java).allowMainThreadQueries().build()
        bridgeDb = Room.inMemoryDatabaseBuilder(context, BridgeDatabase::class.java).allowMainThreadQueries().build()
        repository = MediaRepository(context, preferences, indexDb)
        pcRepository = PairedPcRepository(bridgeDb.bridge(), preferences, plainCipher)
        pcRepository.savePaired(
            PairResponse("dev-1", "tok-1", "bridge-1", "Desk", BridgeProtocolRange(1, 1), "srv"),
            spkiSha256Hex = spki,
            host = "192.168.1.10",
            port = 47821,
        )
        discovery = MutablePcDiscovery()
        api = ScriptedInfoApi()
        controller = BridgeController(
            context = context,
            preferences = preferences,
            repository = repository,
            database = bridgeDb,
            api = api,
            pcRepository = pcRepository,
            discovery = discovery,
        )
    }

    @After
    fun tearDown() {
        bridgeDb.close()
        indexDb.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun mismatchedFingerprintDoesNotReplacePairedHost() = runBlocking {
        controller.reconcileDiscoveredEndpoints(listOf(discovered("10.0.0.8", "bbbbbbbb")))
        val pc = pcRepository.get("bridge-1")!!
        assertEquals("192.168.1.10", pc.lastHost)
        assertEquals(47821, pc.lastPort)
        assertTrue(api.hosts.none { it == "10.0.0.8" })
    }

    @Test
    fun matchingFingerprintIsKeptWhenThePinSucceeds() = runBlocking {
        controller.reconcileDiscoveredEndpoints(listOf(discovered("10.0.0.8", "aaaaaaaa")))
        val pc = pcRepository.get("bridge-1")!!
        assertEquals("10.0.0.8", pc.lastHost)
        assertEquals(47821, pc.lastPort)
        assertEquals("10.0.0.8", bridgeDb.bridge().getPc("bridge-1")!!.pinnedHost)
        assertTrue(api.hosts.contains("10.0.0.8"))
    }

    @Test
    fun pinMismatchOnDiscoveredHostRestoresPinnedAddressAndRejectsIt() = runBlocking {
        api.pinMismatchHosts = setOf("10.0.0.8")
        controller.reconcileDiscoveredEndpoints(listOf(discovered("10.0.0.8", "aaaaaaaa")))
        val pc = pcRepository.get("bridge-1")!!
        assertEquals("192.168.1.10", pc.lastHost)
        assertEquals(47821, pc.lastPort)
        assertEquals("192.168.1.10", bridgeDb.bridge().getPc("bridge-1")!!.pinnedHost)
        assertTrue(pcRepository.isRejectedDiscovery("bridge-1", "10.0.0.8", 47821))

        api.hosts.clear()
        controller.reconcileDiscoveredEndpoints(listOf(discovered("10.0.0.8", "aaaaaaaa")))
        assertEquals("192.168.1.10", pcRepository.get("bridge-1")!!.lastHost)
        assertTrue(api.hosts.none { it == "10.0.0.8" })
    }

    @Test
    fun resolveIgnoresDiscoveredHostUntilFingerprintMatches() = runBlocking {
        // Mark the stored host online so a rejected advertisement does not refresh over a later update.
        controller.reconcileDiscoveredEndpoints(listOf(discovered("192.168.1.10", "aaaaaaaa")))
        val current = pcRepository.endpointFor("bridge-1")!!
        discovery.set(listOf(discovered("10.0.0.8", "bbbbbbbb")))
        assertNull(controller.resolveUpdatedEndpointFromDiscovery(current))
        assertEquals("192.168.1.10", pcRepository.get("bridge-1")!!.lastHost)

        discovery.set(listOf(discovered("10.0.0.8", "aaaaaaaa")))
        val updated = controller.resolveUpdatedEndpointFromDiscovery(current)
        assertEquals("10.0.0.8", updated?.host)
        assertEquals("10.0.0.8", pcRepository.get("bridge-1")!!.lastHost)
    }

    @Test
    fun startupDropsUnverifiedDiscoveredHost() = runBlocking {
        pcRepository.updateEndpoint("bridge-1", "10.0.0.8", 47821)
        val context = ApplicationProvider.getApplicationContext<Application>()
        BridgeController(
            context = context,
            preferences = preferences,
            repository = repository,
            database = bridgeDb,
            api = api,
            pcRepository = pcRepository,
            discovery = MutablePcDiscovery(),
        )
        val deadline = System.currentTimeMillis() + 5_000
        while (pcRepository.get("bridge-1")!!.lastHost != "192.168.1.10") {
            if (System.currentTimeMillis() > deadline) break
            Thread.sleep(20)
        }
        assertEquals("192.168.1.10", pcRepository.get("bridge-1")!!.lastHost)
        assertEquals(47821, pcRepository.get("bridge-1")!!.lastPort)
    }

    private fun discovered(host: String, fp: String) = DiscoveredPc(
        serviceName = "Seiri",
        bridgeId = "bridge-1",
        name = "Desk",
        host = host,
        port = 47821,
        spkiFingerprintPrefix = fp,
        protocolMax = 1,
        lastDiscoveredAt = 1L,
    )

    private class MutablePcDiscovery : PcDiscovery {
        private val pcs = MutableStateFlow<List<DiscoveredPc>>(emptyList())
        override val discovered: StateFlow<List<DiscoveredPc>> = pcs.asStateFlow()
        override val active: StateFlow<Boolean> = MutableStateFlow(false)
        override fun start(usePickerFallback: Boolean) = Unit
        override fun stop() = Unit
        fun set(list: List<DiscoveredPc>) {
            pcs.value = list
        }
    }

    private class ScriptedInfoApi : BridgeApi {
        val hosts = ArrayList<String>()
        var pinMismatchHosts: Set<String> = emptySet()

        override suspend fun fetchInfo(
            host: String,
            port: Int,
            spkiPinHex: String?,
            deviceId: String?,
            token: String?,
        ): BridgeApiResult<BridgeInfoResponse> {
            hosts += host
            if (host in pinMismatchHosts) {
                return BridgeApiResult.PinMismatch("aaaaaaaa", "bbbbbbbb")
            }
            return BridgeApiResult.Success(
                BridgeInfoResponse("bridge-1", "Desk", BridgeProtocolRange(1, 1), false),
            )
        }

        override suspend fun probeAndPair(
            host: String,
            port: Int,
            deviceName: String,
            appVersion: String,
            sixDigitCode: String,
            expectedSpkiPrefixHex: String?,
        ) = error("unused")

        override suspend fun unpair(endpoint: BridgeEndpoint) = BridgeApiResult.Success(Unit)
        override suspend fun createJob(endpoint: BridgeEndpoint, request: CreateJobRequest) = error("unused")
        override suspend fun getJobStatus(endpoint: BridgeEndpoint, serverJobId: String) = error("unused")
        override suspend fun headProxyOffset(endpoint: BridgeEndpoint, serverJobId: String, itemKey: String) = error("unused")
        override suspend fun putProxy(
            endpoint: BridgeEndpoint,
            serverJobId: String,
            itemKey: String,
            offset: Long,
            proxyFile: File,
        ) = error("unused")

        override suspend fun getResults(endpoint: BridgeEndpoint, serverJobId: String, afterSeq: Int, limit: Int) = error("unused")
        override suspend fun ackResults(endpoint: BridgeEndpoint, serverJobId: String, upToSeq: Int) = error("unused")
        override suspend fun headOriginalOffset(endpoint: BridgeEndpoint, serverJobId: String, itemKey: String) = error("unused")
        override suspend fun putOriginalChunk(
            endpoint: BridgeEndpoint,
            serverJobId: String,
            itemKey: String,
            offset: Long,
            chunkBytes: Int,
            originalFile: File,
            originalSha256Hex: String,
        ) = error("unused")

        override suspend fun cancelJob(endpoint: BridgeEndpoint, serverJobId: String) = error("unused")
        override suspend fun deleteJob(endpoint: BridgeEndpoint, serverJobId: String) = error("unused")
    }

    private val plainCipher = object : TokenCipher {
        override fun encrypt(plainText: String) = EncryptedSecret(plainText, "iv")
        override fun decrypt(ciphertextBase64: String, ivBase64: String) = ciphertextBase64
    }
}
