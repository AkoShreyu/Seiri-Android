/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class BridgeCryptoTest {
    @Test
    fun pairingProofMatchesCanonicalWireFormula() {
        val nonce = ByteArray(16) { it.toByte() }
        val spki = ByteArray(32) { (it + 10).toByte() }
        val proofWithHyphen = BridgeCrypto.computePairingProof("123-456", "cli", nonce, spki)
        val proofPlain = BridgeCrypto.computePairingProof("123456", "cli", nonce, spki)
        assertArrayEquals(proofPlain, proofWithHyphen)

        val expectedMsg = "cli".toByteArray(Charsets.UTF_8) + nonce + spki
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec("123456".toByteArray(Charsets.UTF_8), "HmacSHA256"))
        }
        assertArrayEquals(mac.doFinal(expectedMsg), proofPlain)

        val wrongCode = BridgeCrypto.computePairingProof("654321", "cli", nonce, spki)
        assertFalse(BridgeCrypto.constantTimeEquals(proofPlain, wrongCode))

        val mitmSpki = ByteArray(32) { 99 }
        val mitmProof = BridgeCrypto.computePairingProof("123456", "cli", nonce, mitmSpki)
        assertFalse(BridgeCrypto.constantTimeEquals(proofPlain, mitmProof))
    }

    @Test
    fun hostParserHandlesCommonFormats() {
        assertEquals("192.168.1.42" to 47821, BridgeHostParser.parseHostPort("192.168.1.42"))
        assertEquals("192.168.1.42" to 48000, BridgeHostParser.parseHostPort("192.168.1.42:48000"))
        assertEquals("10.0.2.2" to 47821, BridgeHostParser.parseHostPort(" https://10.0.2.2/ "))
        assertEquals("my-pc.local" to 47821, BridgeHostParser.parseHostPort("my-pc.local"))
        assertEquals("fe80::1" to 47821, BridgeHostParser.parseHostPort("[fe80::1]:47821"))
        assertNull(BridgeHostParser.parseHostPort("   "))
    }

    @Test
    fun protocolCompatibilityChecksBounds() {
        assertNull(BridgeHostParser.checkProtocolCompatibility(BridgeProtocolRange(1, 1)))
        assertNull(BridgeHostParser.checkProtocolCompatibility(BridgeProtocolRange(1, 2)))
        assertNotNull(BridgeHostParser.checkProtocolCompatibility(BridgeProtocolRange(0, 0)))
        assertNotNull(BridgeHostParser.checkProtocolCompatibility(BridgeProtocolRange(2, 3)))
    }
}
