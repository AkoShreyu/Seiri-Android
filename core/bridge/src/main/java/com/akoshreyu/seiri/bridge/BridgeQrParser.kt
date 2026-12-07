/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import java.net.URI
import java.net.URLDecoder

data class QrPairingPayload(
    val host: String,
    val port: Int,
    val code: String,
    val spkiPrefixHex: String?,
)

object BridgeQrParser {
    private val HEX_RE = Regex("^[0-9a-fA-F]{8,64}$")

    fun parse(raw: String): QrPairingPayload? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("seiribridge", ignoreCase = true)) return null
        if (!uri.host.equals("pair", ignoreCase = true)) return null

        val params = parseQuery(uri.rawQuery ?: return null)
        val rawHost = params["h"]?.trim().orEmpty()
        if (rawHost.isEmpty()) return null
        val host = rawHost.removePrefix("[").removeSuffix("]")
        if (host.isEmpty()) return null

        val port = params["p"]?.trim()?.takeIf { it.isNotEmpty() }?.let { rawPort ->
            rawPort.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        } ?: BridgeContract.DEFAULT_PORT

        val code = params["c"]?.replace("-", "")?.trim().orEmpty()
        if (code.length != 6 || code.any { !it.isDigit() }) return null

        val rawFp = params["fp"]?.trim()?.takeIf { it.isNotEmpty() }
        val fp = if (rawFp != null) {
            if (!HEX_RE.matches(rawFp)) return null
            rawFp.lowercase()
        } else {
            null
        }

        return QrPairingPayload(
            host = host,
            port = port,
            code = code,
            spkiPrefixHex = fp,
        )
    }

    private fun parseQuery(rawQuery: String): Map<String, String> {
        if (rawQuery.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val value = if (idx >= 0) pair.substring(idx + 1) else ""
            val decodedKey = URLDecoder.decode(key, Charsets.UTF_8)
            val decodedVal = URLDecoder.decode(value, Charsets.UTF_8)
            out[decodedKey] = decodedVal
        }
        return out
    }
}
