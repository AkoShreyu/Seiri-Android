/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.SigningInfo
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

data class ApkArchiveMetadata(
    val packageName: String,
    val versionCode: Long,
    val signerSha256Hex: Set<String>,
)

interface ApkInspector {
    fun readInstalledApp(): ApkArchiveMetadata?
    fun readArchive(apkFile: File): ApkArchiveMetadata?
}

sealed interface ApkVerifyResult {
    data object Ok : ApkVerifyResult
    data class Failed(val message: String, val isSignerMismatch: Boolean = false) : ApkVerifyResult
}

class AndroidApkInspector(private val context: Context) : ApkInspector {

    override fun readInstalledApp(): ApkArchiveMetadata? {
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val info = runCatching {
            context.packageManager.getPackageInfo(context.packageName, flags)
        }.getOrNull() ?: return null
        return info.toMetadata()
    }

    override fun readArchive(apkFile: File): ApkArchiveMetadata? {
        if (!apkFile.isFile) return null
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val info = runCatching {
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
        }.getOrNull() ?: return null
        return info.toMetadata()
    }

    private fun PackageInfo.toMetadata(): ApkArchiveMetadata {
        val signers = extractSignerDigests(signingInfo)
        return ApkArchiveMetadata(
            packageName = packageName.orEmpty(),
            versionCode = longVersionCode,
            signerSha256Hex = signers,
        )
    }

    private fun extractSignerDigests(signingInfo: SigningInfo?): Set<String> {
        if (signingInfo == null) return emptySet()
        val certs = signingInfo.apkContentsSigners?.takeIf { it.isNotEmpty() }
            ?: signingInfo.signingCertificateHistory
            ?: return emptySet()
        val digest = MessageDigest.getInstance("SHA-256")
        return certs.map { sig ->
            digest.reset()
            digest.digest(sig.toByteArray()).toHexLower()
        }.toSet()
    }
}

class ApkVerifier(private val inspector: ApkInspector) {

    fun verify(apkFile: File, expectedSha256Text: String): ApkVerifyResult {
        val expectedHash = parseSha256File(expectedSha256Text)
            ?: return ApkVerifyResult.Failed("Invalid SHA-256 checksum file.")
        if (!apkFile.isFile) {
            return ApkVerifyResult.Failed("Downloaded APK is missing.")
        }
        val actualHash = runCatching { computeFileSha256(apkFile) }.getOrNull()
            ?: return ApkVerifyResult.Failed("Couldn't compute APK checksum.")
        if (!actualHash.equals(expectedHash, ignoreCase = true)) {
            return ApkVerifyResult.Failed("Update verification failed (SHA-256 mismatch).")
        }

        val installed = inspector.readInstalledApp()
            ?: return ApkVerifyResult.Failed("Couldn't inspect installed app signature.")
        val archive = inspector.readArchive(apkFile)
            ?: return ApkVerifyResult.Failed("Couldn't read downloaded APK.")

        if (archive.packageName != installed.packageName) {
            return ApkVerifyResult.Failed("Downloaded APK package (${archive.packageName}) does not match Seiri.")
        }
        if (archive.versionCode <= installed.versionCode) {
            return ApkVerifyResult.Failed("Downloaded APK version (${archive.versionCode}) is not newer than installed (${installed.versionCode}).")
        }
        val signersMatch = archive.signerSha256Hex.isNotEmpty() &&
            archive.signerSha256Hex.intersect(installed.signerSha256Hex).isNotEmpty()
        if (!signersMatch) {
            return ApkVerifyResult.Failed(
                message = "This release was signed with a different key; install it manually after uninstalling",
                isSignerMismatch = true,
            )
        }
        return ApkVerifyResult.Ok
    }

    companion object {
        private val Hex64Regex = Regex("^[0-9a-fA-F]{64}$")

        fun parseSha256File(text: String): String? {
            val token = text.trim().split(Regex("\\s+")).firstOrNull()?.trim() ?: return null
            return if (Hex64Regex.matches(token)) token.lowercase() else null
        }

        fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().toHexLower()
        }
    }
}

private fun ByteArray.toHexLower(): String = joinToString("") { "%02x".format(it) }
