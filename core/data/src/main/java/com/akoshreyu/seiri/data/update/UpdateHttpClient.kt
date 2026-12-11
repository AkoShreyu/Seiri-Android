/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.update

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class HttpResponseData(
    val statusCode: Int,
    val body: String,
    val etag: String? = null,
)

interface UpdateHttpClient {
    fun getText(
        url: String,
        userAgent: String,
        accept: String? = null,
        ifNoneMatch: String? = null,
        maxBytes: Int = 512 * 1024,
    ): HttpResponseData

    fun downloadToFile(
        url: String,
        destination: File,
        userAgent: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        isCancelled: () -> Boolean,
    )
}

class UrlConnectionUpdateHttpClient : UpdateHttpClient {

    override fun getText(
        url: String,
        userAgent: String,
        accept: String?,
        ifNoneMatch: String?,
        maxBytes: Int,
    ): HttpResponseData {
        val conn = openFollowedConnection(url, userAgent, accept, ifNoneMatch)
        return try {
            val code = conn.responseCode
            val etag = conn.getHeaderField("ETag")
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { input ->
                val buffer = ByteArray(4096)
                var total = 0
                val out = java.io.ByteArrayOutputStream()
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        throw IOException("Response exceeded $maxBytes bytes")
                    }
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }.orEmpty()
            HttpResponseData(statusCode = code, body = body, etag = etag)
        } finally {
            conn.disconnect()
        }
    }

    override fun downloadToFile(
        url: String,
        destination: File,
        userAgent: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        isCancelled: () -> Boolean,
    ) {
        val conn = openFollowedConnection(url, userAgent, accept = null, ifNoneMatch = null)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("Download failed with HTTP $code")
            }
            val totalBytes = conn.contentLengthLong
            destination.parentFile?.mkdirs()
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            var lastReported = -1L
            conn.inputStream.use { input ->
                FileOutputStream(destination).use { output ->
                    while (true) {
                        if (isCancelled()) {
                            throw java.util.concurrent.CancellationException("Download cancelled")
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= 64 * 1024L || (totalBytes > 0 && downloaded >= totalBytes)) {
                            lastReported = downloaded
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }
            onProgress(downloaded, if (totalBytes > 0) totalBytes else downloaded)
        } finally {
            conn.disconnect()
        }
    }

    private fun openFollowedConnection(
        initialUrl: String,
        userAgent: String,
        accept: String?,
        ifNoneMatch: String?,
    ): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            if (!isAllowedGitHubUrl(currentUrl)) {
                throw SecurityException("Blocked redirect or host outside GitHub: $currentUrl")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", userAgent)
                if (hop == 0 && !accept.isNullOrBlank()) {
                    setRequestProperty("Accept", accept)
                }
                if (hop == 0 && !ifNoneMatch.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", ifNoneMatch)
                }
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect ($code) missing Location header")
                }
                currentUrl = URI(currentUrl).resolve(location).toString()
                continue
            }
            return conn
        }
        throw IOException("Too many redirects")
    }

    companion object {
        private const val MAX_REDIRECTS = 5
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000

        /**
         * Allows only HTTPS URLs hosted on github.com, api.github.com, or *.githubusercontent.com.
         */
        fun isAllowedGitHubUrl(urlString: String): Boolean {
            val uri = runCatching { URI(urlString) }.getOrNull() ?: return false
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            return host == "github.com" ||
                host == "api.github.com" ||
                host.endsWith(".githubusercontent.com")
        }
    }
}
