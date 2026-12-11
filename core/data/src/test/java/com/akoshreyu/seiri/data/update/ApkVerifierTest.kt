/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ApkVerifierTest {

    @Test
    fun parseSha256FileExtractsHexAndRejectsGarbage() {
        val hex = "a".repeat(64)
        assertEquals(hex, ApkVerifier.parseSha256File("$hex  Seiri-0.6.1.apk\n"))
        assertEquals(hex, ApkVerifier.parseSha256File(hex.uppercase()))
        assertNull(ApkVerifier.parseSha256File("not-a-hash Seiri.apk"))
    }

    @Test
    fun sha256MismatchFailsClosed() {
        val apk = Files.createTempFile("seiri-test", ".apk").toFile().apply {
            writeText("fake-apk-bytes")
        }
        val verifier = ApkVerifier(
            FakeApkInspector(
                installed = ApkArchiveMetadata("com.akoshreyu.seiri", 600L, setOf("sig1")),
                archive = ApkArchiveMetadata("com.akoshreyu.seiri", 601L, setOf("sig1")),
            ),
        )
        val result = verifier.verify(apk, "${"0".repeat(64)}  Seiri-0.6.1.apk")
        assertTrue(result is ApkVerifyResult.Failed)
        assertFalse((result as ApkVerifyResult.Failed).isSignerMismatch)
    }

    @Test
    fun signerMismatchAndVersionCodeAndPackageChecksAreEnforced() {
        val apk = Files.createTempFile("seiri-test", ".apk").toFile().apply {
            writeText("valid-apk-bytes")
        }
        val validSha = "${ApkVerifier.computeFileSha256(apk)}  Seiri-0.6.1.apk"

        // Matching package, higher versionCode, matching signer -> Ok
        val okVerifier = ApkVerifier(
            FakeApkInspector(
                installed = ApkArchiveMetadata("com.akoshreyu.seiri", 600L, setOf("release-sig")),
                archive = ApkArchiveMetadata("com.akoshreyu.seiri", 601L, setOf("release-sig")),
            ),
        )
        assertEquals(ApkVerifyResult.Ok, okVerifier.verify(apk, validSha))

        // Signer mismatch -> explicit message for old debug-signed installs
        val wrongSignerVerifier = ApkVerifier(
            FakeApkInspector(
                installed = ApkArchiveMetadata("com.akoshreyu.seiri", 600L, setOf("debug-sig")),
                archive = ApkArchiveMetadata("com.akoshreyu.seiri", 601L, setOf("release-sig")),
            ),
        )
        val signerFail = wrongSignerVerifier.verify(apk, validSha) as ApkVerifyResult.Failed
        assertTrue(signerFail.isSignerMismatch)
        assertEquals(
            "This release was signed with a different key; install it manually after uninstalling",
            signerFail.message,
        )

        // Non-newer versionCode -> Failed
        val downgradeVerifier = ApkVerifier(
            FakeApkInspector(
                installed = ApkArchiveMetadata("com.akoshreyu.seiri", 600L, setOf("release-sig")),
                archive = ApkArchiveMetadata("com.akoshreyu.seiri", 600L, setOf("release-sig")),
            ),
        )
        assertTrue(downgradeVerifier.verify(apk, validSha) is ApkVerifyResult.Failed)

        // Package mismatch -> Failed
        val wrongPkgVerifier = ApkVerifier(
            FakeApkInspector(
                installed = ApkArchiveMetadata("com.akoshreyu.seiri", 600L, setOf("release-sig")),
                archive = ApkArchiveMetadata("com.other.app", 601L, setOf("release-sig")),
            ),
        )
        assertTrue(wrongPkgVerifier.verify(apk, validSha) is ApkVerifyResult.Failed)
    }

    private class FakeApkInspector(
        private val installed: ApkArchiveMetadata?,
        private val archive: ApkArchiveMetadata?,
    ) : ApkInspector {
        override fun readInstalledApp(): ApkArchiveMetadata? = installed
        override fun readArchive(apkFile: File): ApkArchiveMetadata? = archive
    }
}
