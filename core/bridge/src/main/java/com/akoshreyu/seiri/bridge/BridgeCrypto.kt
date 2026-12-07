/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.io.FileInputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedSecret(
    val ciphertextBase64: String,
    val ivBase64: String,
)

interface TokenCipher {
    fun encrypt(plainText: String): EncryptedSecret
    fun decrypt(ciphertextBase64: String, ivBase64: String): String
}

object BridgeCrypto {
    private val random = SecureRandom()

    fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    fun sha256Hex(bytes: ByteArray): String =
        sha256(bytes).toHexLower()

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHexLower()
    }

    fun spkiSha256(certificate: X509Certificate): ByteArray =
        sha256(certificate.publicKey.encoded)

    fun spkiSha256Hex(certificate: X509Certificate): String =
        spkiSha256(certificate).toHexLower()

    fun randomNonce(size: Int = 16): ByteArray =
        ByteArray(size).also(random::nextBytes)

    fun base64Encode(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    fun base64Decode(text: String): ByteArray =
        Base64.decode(text, Base64.DEFAULT)

    fun constantTimeEquals(left: ByteArray, right: ByteArray): Boolean =
        MessageDigest.isEqual(left, right)

    /**
     * Computes HMAC-SHA256(key = UTF8(normalizedCode), msg = UTF8(label) || clientNonce || spkiSha256).
     * Matches desktop PairingService.ComputeProof byte-for-byte.
     */
    fun computePairingProof(
        sixDigitCode: String,
        label: String,
        clientNonce: ByteArray,
        spkiSha256: ByteArray,
    ): ByteArray {
        val normalized = sixDigitCode.replace("-", "").trim()
        val keyBytes = normalized.toByteArray(Charsets.UTF_8)
        val labelBytes = label.toByteArray(Charsets.UTF_8)
        val msg = ByteArray(labelBytes.size + clientNonce.size + spkiSha256.size)
        System.arraycopy(labelBytes, 0, msg, 0, labelBytes.size)
        System.arraycopy(clientNonce, 0, msg, labelBytes.size, clientNonce.size)
        System.arraycopy(spkiSha256, 0, msg, labelBytes.size + clientNonce.size, spkiSha256.size)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        return mac.doFinal(msg)
    }

    fun ByteArray.toHexLower(): String {
        val chars = CharArray(size * 2)
        val hex = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }
}

class AndroidKeystoreTokenCipher(
    private val keyAlias: String = DEFAULT_ALIAS,
) : TokenCipher {
    override fun encrypt(plainText: String): EncryptedSecret {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return EncryptedSecret(
            ciphertextBase64 = BridgeCrypto.base64Encode(encrypted),
            ivBase64 = BridgeCrypto.base64Encode(cipher.iv),
        )
    }

    override fun decrypt(ciphertextBase64: String, ivBase64: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = BridgeCrypto.base64Decode(ivBase64)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        val plain = cipher.doFinal(BridgeCrypto.base64Decode(ciphertextBase64))
        return String(plain, Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val DEFAULT_ALIAS = "seiri_bridge_device_token_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
    }
}
