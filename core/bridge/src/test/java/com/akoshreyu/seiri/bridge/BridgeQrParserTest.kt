/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BridgeQrParserTest {
    @Test
    fun parsesValidQrUriWithAndWithoutPortOrFp() {
        val fullPin = "0123456789abcdef".repeat(4)
        val parsed = BridgeQrParser.parse("seiribridge://pair?h=192.168.68.105&p=47821&c=123-456&fp=$fullPin")!!
        assertEquals("192.168.68.105", parsed.host)
        assertEquals(47821, parsed.port)
        assertEquals("123456", parsed.code)
        assertEquals(fullPin, parsed.spkiPrefixHex)

        val minimal = BridgeQrParser.parse("seiribridge://pair?h=192.168.1.50&c=654321")!!
        assertEquals("192.168.1.50", minimal.host)
        assertEquals(BridgeContract.DEFAULT_PORT, minimal.port)
        assertEquals("654321", minimal.code)
        assertNull(minimal.spkiPrefixHex)
    }

    @Test
    fun rejectsMalformedQrPayloads() {
        assertNull(BridgeQrParser.parse(""))
        assertNull(BridgeQrParser.parse("https://example.com/pair?h=1.2.3.4&c=123456"))
        assertNull(BridgeQrParser.parse("seiribridge://other?h=1.2.3.4&c=123456"))
        assertNull(BridgeQrParser.parse("seiribridge://pair?h=1.2.3.4&c=12345"))
        assertNull(BridgeQrParser.parse("seiribridge://pair?h=1.2.3.4&p=99999&c=123456"))
        assertNull(BridgeQrParser.parse("seiribridge://pair?h=1.2.3.4&c=123456&fp=not-hex"))
    }
}
