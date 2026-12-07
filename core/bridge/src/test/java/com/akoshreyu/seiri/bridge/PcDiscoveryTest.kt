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
import com.akoshreyu.seiri.bridge.db.BridgeJobEntity
import com.akoshreyu.seiri.data.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PcDiscoveryTest {

    @Test
    fun parsesTxtAttributesAndPrefersPrivateIpv4() {
        val attrs = mapOf(
            "v" to "1".toByteArray(),
            "id" to "guid-123".toByteArray(),
            "name" to "Workstation".toByteArray(),
            "fp" to "ABCDEF12".toByteArray(),
        )
        val addresses = listOf(
            InetAddress.getByName("::1"),
            InetAddress.getByName("fe80::1"),
            InetAddress.getByName("127.0.0.1"),
            InetAddress.getByName("192.168.1.44"),
        )
        val parsed = NsdTxtParser.parse("Seiri PC", 47821, attrs, addresses, nowMillis = 1000L)!!
        assertEquals("guid-123", parsed.bridgeId)
        assertEquals("Workstation", parsed.name)
        assertEquals("192.168.1.44", parsed.host)
        assertEquals(47821, parsed.port)
        assertEquals("abcdef12", parsed.spkiFingerprintPrefix)
        assertEquals(1, parsed.protocolMax)

        // Missing bridgeId or invalid port returns null.
        assertNull(NsdTxtParser.parse("X", 47821, emptyMap(), addresses, 1000L))
        assertNull(NsdTxtParser.parse("X", 0, attrs, addresses, 1000L))
    }

    @Test
    fun repositoryUpdatesDhcpEndpointAndFetchesLastAlbumModelSig() = runBlocking {
        val tempRoot = Files.createTempDirectory("seiri-disc-test").toFile()
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, BridgeDatabase::class.java).allowMainThreadQueries().build()
        try {
            val prefs = UserPreferences(
                PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) {
                    File(tempRoot, "prefs.preferences_pb")
                },
            )
            val cipher = object : TokenCipher {
                override fun encrypt(plainText: String) = EncryptedSecret(plainText, "iv")
                override fun decrypt(ciphertextBase64: String, ivBase64: String) = ciphertextBase64
            }
            val repo = PairedPcRepository(db.bridge(), prefs, cipher)
            repo.savePaired(
                PairResponse("dev-1", "tok-1", "bridge-1", "Desk", BridgeProtocolRange(1, 1), "srv"),
                spkiSha256Hex = "a".repeat(64),
                host = "192.168.1.10",
                port = 47821,
                nowMillis = 500L,
            )

            repo.updateEndpoint("bridge-1", "192.168.1.99", 47822)
            val updated = repo.get("bridge-1")!!
            assertEquals("192.168.1.99", updated.lastHost)
            assertEquals(47822, updated.lastPort)
            assertEquals("a".repeat(64), updated.spkiSha256)

            db.bridge().upsertJob(
                BridgeJobEntity(
                    localJobId = "j1",
                    pcId = "bridge-1",
                    pcName = "Desk",
                    albumPath = "/storage/emulated/0/Pictures/Art",
                    albumName = "Art",
                    policy = BridgePolicy.MERGE,
                    wifiOnly = true,
                    chargingOnly = false,
                    state = BridgeJobState.COMPLETED,
                    totalItems = 5,
                    skippedVideos = 0,
                    alreadyTaggedCount = 0,
                    modelSig = "wd-eva02@v3",
                    createdAt = 1000L,
                    updatedAt = 2000L,
                ),
            )
            assertEquals("wd-eva02@v3", db.bridge().lastCompletedModelSigForAlbum("/storage/emulated/0/Pictures/Art"))
        } finally {
            db.close()
            tempRoot.deleteRecursively()
        }
    }
}
