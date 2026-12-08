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
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

            val pinned = db.bridge().getPc("bridge-1")!!
            assertEquals("192.168.1.10", pinned.pinnedHost)
            assertEquals(47821, pinned.pinnedPort)
            repo.revertAfterPinMismatch("bridge-1", "192.168.1.99", 47822)
            val restored = repo.get("bridge-1")!!
            assertEquals("192.168.1.10", restored.lastHost)
            assertEquals(47821, restored.lastPort)
            assertTrue(repo.isRejectedDiscovery("bridge-1", "192.168.1.99", 47822))
            assertFalse(repo.isRejectedDiscovery("bridge-1", "192.168.1.10", 47821))
        } finally {
            db.close()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun spkiPrefixMustMatchStoredPin() {
        val spki = "ab".repeat(32)
        assertTrue(NsdTxtParser.spkiPrefixMatches("ABABABAB", spki))
        assertTrue(NsdTxtParser.spkiPrefixMatches(spki, spki))
        assertFalse(NsdTxtParser.spkiPrefixMatches("abababab", "ac" + "ab".repeat(31)))
        assertFalse(NsdTxtParser.spkiPrefixMatches(null, spki))
        assertFalse(NsdTxtParser.spkiPrefixMatches("", spki))
        assertFalse(NsdTxtParser.spkiPrefixMatches("abc", spki))
        assertFalse(NsdTxtParser.spkiPrefixMatches("zzzzzzzz", spki))
    }

    @Test
    fun migration2To3CopiesPinnedEndpointFromLastHost() {
        val tempRoot = Files.createTempDirectory("seiri-mig-23").toFile()
        val dbFile = File(tempRoot, "v2-bridge.db")
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ApplicationProvider.getApplicationContext())
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE bridge_pc (bridge_id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, spki_sha256 TEXT NOT NULL, last_host TEXT NOT NULL, last_port INTEGER NOT NULL, device_id TEXT NOT NULL, encrypted_token TEXT NOT NULL, token_iv TEXT NOT NULL, is_default INTEGER NOT NULL, last_seen_at INTEGER NOT NULL, revoked INTEGER NOT NULL, model_sig TEXT)",
                        )
                        db.execSQL(
                            "INSERT INTO bridge_pc VALUES ('b1','Desk','aa', '192.168.1.10', 47821, 'dev', 'tok', 'iv', 1, 10, 0, NULL)",
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        try {
            val rawDb = helper.writableDatabase
            BridgeDatabase.MIGRATION_2_3.migrate(rawDb)
            rawDb.query("SELECT pinned_host, pinned_port FROM bridge_pc WHERE bridge_id = 'b1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("192.168.1.10", c.getString(0))
                assertEquals(47821, c.getInt(1))
            }
        } finally {
            helper.close()
            tempRoot.deleteRecursively()
        }
    }
}
