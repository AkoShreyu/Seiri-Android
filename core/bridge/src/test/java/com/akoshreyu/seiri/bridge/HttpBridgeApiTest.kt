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
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.Principal
import java.security.PublicKey
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.SSLHandshakeException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HttpBridgeApiTest {

    @Test
    fun parseErrorBodyHandlesBridgeEnvelopesAndFallbacks() {
        val api = HttpBridgeApi(ApplicationProvider.getApplicationContext())

        val revoked = api.parseErrorBody(
            401,
            """{"error":{"code":"device_revoked","message":"Removed by PC"}}""",
        )
        assertEquals(401, revoked.status)
        assertEquals("device_revoked", revoked.code)
        assertEquals("Removed by PC", revoked.message)

        val busy = api.parseErrorBody(
            429,
            """{"error":{"code":"busy","message":"Busy","retryAfterSec":7}}""",
        )
        assertEquals(429, busy.status)
        assertEquals("busy", busy.code)
        assertEquals(7, busy.retryAfterSec)

        val plainUnauthorized = api.parseErrorBody(401, "unauthorized")
        assertEquals("unauthorized", plainUnauthorized.code)

        val serverError = api.parseErrorBody(500, "")
        assertEquals("http_500", serverError.code)
        assertEquals("HTTP 500", serverError.message)
    }

    @Test
    fun pinnedTrustManagerAndFailureUnwrappingDetectSpkiMismatch() {
        val api = HttpBridgeApi(ApplicationProvider.getApplicationContext())
        val pairGen = KeyPairGenerator.getInstance("EC")
        pairGen.initialize(256)
        val kp1 = pairGen.generateKeyPair()
        val kp2 = pairGen.generateKeyPair()

        val cert1 = FakeCert(kp1.public)
        val cert2 = FakeCert(kp2.public)
        val expectedHex = BridgeCrypto.spkiSha256Hex(cert1)

        val tm = api.pinnedTrustManager(expectedHex)
        // Matching leaf passes silently.
        tm.checkServerTrusted(arrayOf(cert1), "EC")

        // Mismatched leaf throws PinMismatchException even when wrapped inside SSLHandshakeException.
        try {
            tm.checkServerTrusted(arrayOf(cert2), "EC")
            fail("Expected PinMismatchException")
        } catch (pinEx: HttpBridgeApi.PinMismatchException) {
            val wrapped = SSLHandshakeException("TLS failure").apply { initCause(pinEx) }
            val mapped = api.mapConnectionFailure(wrapped, "Connection failed")
            assertTrue(mapped is BridgeApiResult.PinMismatch)
            val mismatch = mapped as BridgeApiResult.PinMismatch
            assertEquals(expectedHex.take(8), mismatch.expectedShort)
            assertEquals(BridgeCrypto.spkiSha256Hex(cert2).take(8), mismatch.actualShort)
        }

        val network = api.mapConnectionFailure(IOException("Connection timed out"), "fallback")
        assertTrue(network is BridgeApiResult.NetworkError)
    }

    private class FakeCert(private val key: PublicKey) : X509Certificate() {
        override fun getPublicKey(): PublicKey = key
        override fun getEncoded(): ByteArray = ByteArray(0)
        override fun verify(key: PublicKey?) = Unit
        override fun verify(key: PublicKey?, sigProvider: String?) = Unit
        override fun toString(): String = "FakeCert"
        override fun hasUnsupportedCriticalExtension(): Boolean = false
        override fun getCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
        override fun getNonCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
        override fun getExtensionValue(oid: String?): ByteArray? = null
        override fun checkValidity() = Unit
        override fun checkValidity(date: Date?) = Unit
        override fun getVersion(): Int = 3
        override fun getSerialNumber(): BigInteger = BigInteger.ONE
        @Deprecated("Deprecated in X509Certificate")
        override fun getIssuerDN(): Principal = Principal { "CN=Fake" }
        @Deprecated("Deprecated in X509Certificate")
        override fun getSubjectDN(): Principal = Principal { "CN=Fake" }
        override fun getNotBefore(): Date = Date(0)
        override fun getNotAfter(): Date = Date(Long.MAX_VALUE)
        override fun getTBSCertificate(): ByteArray = ByteArray(0)
        override fun getSignature(): ByteArray = ByteArray(0)
        override fun getSigAlgName(): String = "SHA256withECDSA"
        override fun getSigAlgOID(): String = "1.2.840.10045.4.3.2"
        override fun getSigAlgParams(): ByteArray? = null
        override fun getIssuerUniqueID(): BooleanArray? = null
        override fun getSubjectUniqueID(): BooleanArray? = null
        override fun getKeyUsage(): BooleanArray? = null
        override fun getBasicConstraints(): Int = -1
    }
}
