/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.update

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.akoshreyu.seiri.data.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class SemVerAndRepositoryTest {

    @Test
    fun semVerParsesAndComparesPrereleasesCorrectly() {
        val beta1 = SemVer.parse("v0.6.0-beta.1")!!
        val beta2 = SemVer.parse("0.6.0-beta.2")!!
        val beta10 = SemVer.parse("0.6.0-beta.10")!!
        val rc1 = SemVer.parse("0.6.0-rc.1")!!
        val stable = SemVer.parse("0.6.0+build42")!!
        val patch = SemVer.parse("v0.6.1")!!

        assertTrue(beta1 < beta2)
        assertTrue(beta2 < beta10)
        assertTrue(beta10 < rc1)
        assertTrue(rc1 < stable)
        assertTrue(stable < patch)
        assertEquals("0.6.0-beta.1", beta1.normalized)
        assertEquals("0.6.0", stable.normalized)
        assertNull(SemVer.parse("not-a-version"))
    }

    @Test
    fun redirectAllowlistPermitsOnlyGitHubHttpsHosts() {
        assertTrue(UrlConnectionUpdateHttpClient.isAllowedGitHubUrl("https://api.github.com/repos/AkoShreyu/Seiri-Android/releases/latest"))
        assertTrue(UrlConnectionUpdateHttpClient.isAllowedGitHubUrl("https://github.com/AkoShreyu/Seiri-Android/releases/download/v0.6.1/Seiri-0.6.1.apk"))
        assertTrue(UrlConnectionUpdateHttpClient.isAllowedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertFalse(UrlConnectionUpdateHttpClient.isAllowedGitHubUrl("http://github.com/AkoShreyu/Seiri-Android"))
        assertFalse(UrlConnectionUpdateHttpClient.isAllowedGitHubUrl("https://github.com.evil.example/Seiri.apk"))
        assertFalse(UrlConnectionUpdateHttpClient.isAllowedGitHubUrl("https://evil.example/Seiri.apk"))
    }

    @Test
    fun latestReleaseSelectsMatchingApkAndSha256Assets() = runBlocking {
        val prefs = tempPreferences()
        val http = FakeUpdateHttpClient(
            responses = ArrayDeque(
                listOf(
                    Result.success(
                        HttpResponseData(
                            statusCode = 200,
                            etag = "\"etag-1\"",
                            body = """
                            {
                              "tag_name": "v0.6.1",
                              "body": "Bug fixes and polish.",
                              "prerelease": false,
                              "draft": false,
                              "assets": [
                                {"name": "other.txt", "size": 12, "browser_download_url": "https://github.com/a/other.txt"},
                                {"name": "Seiri-0.6.1.apk", "size": 6500000, "browser_download_url": "https://github.com/AkoShreyu/Seiri-Android/releases/download/v0.6.1/Seiri-0.6.1.apk"},
                                {"name": "Seiri-0.6.1.apk.sha256", "size": 80, "browser_download_url": "https://github.com/AkoShreyu/Seiri-Android/releases/download/v0.6.1/Seiri-0.6.1.apk.sha256"}
                              ]
                            }
                            """.trimIndent(),
                        ),
                    ),
                ),
            ),
        )
        val repo = UpdateRepository(prefs, http, installedVersionProvider = { "0.6.0" }, clock = { 10_000L })

        val result = repo.checkForUpdates()
        assertTrue(result is UpdateCheckResult.Available)
        val update = (result as UpdateCheckResult.Available).update
        assertEquals("0.6.1", update.versionName)
        assertEquals("Seiri-0.6.1.apk", update.apkName)
        assertEquals(6500000L, update.apkSizeBytes)
        assertEquals("Bug fixes and polish.", update.releaseNotes)
    }

    @Test
    fun includePrereleasesSelectsHighestValidPrerelease() = runBlocking {
        val prefs = tempPreferences()
        prefs.setUpdateIncludePrereleases(true)
        val http = FakeUpdateHttpClient(
            responses = ArrayDeque(
                listOf(
                    Result.success(
                        HttpResponseData(
                            statusCode = 200,
                            body = """
                            [
                              {
                                "tag_name": "v0.7.0-draft",
                                "draft": true,
                                "prerelease": true,
                                "assets": []
                              },
                              {
                                "tag_name": "v0.6.1-beta.2",
                                "draft": false,
                                "prerelease": true,
                                "body": "Beta 2",
                                "assets": [
                                  {"name": "Seiri-0.6.1-beta.2.apk", "size": 6600000, "browser_download_url": "https://github.com/a/Seiri-0.6.1-beta.2.apk"},
                                  {"name": "Seiri-0.6.1-beta.2.apk.sha256", "size": 80, "browser_download_url": "https://github.com/a/Seiri-0.6.1-beta.2.apk.sha256"}
                                ]
                              },
                              {
                                "tag_name": "v0.6.1-beta.1",
                                "draft": false,
                                "prerelease": true,
                                "assets": [
                                  {"name": "Seiri-0.6.1-beta.1.apk", "size": 6500000, "browser_download_url": "https://github.com/a/Seiri-0.6.1-beta.1.apk"},
                                  {"name": "Seiri-0.6.1-beta.1.apk.sha256", "size": 80, "browser_download_url": "https://github.com/a/Seiri-0.6.1-beta.1.apk.sha256"}
                                ]
                              }
                            ]
                            """.trimIndent(),
                        ),
                    ),
                ),
            ),
        )
        val repo = UpdateRepository(prefs, http, installedVersionProvider = { "0.6.0" }, clock = { 10_000L })
        val result = repo.checkForUpdates()
        assertTrue(result is UpdateCheckResult.Available)
        assertEquals("0.6.1-beta.2", (result as UpdateCheckResult.Available).update.versionName)
        assertEquals(UpdateRepository.RELEASES_LIST_URL, http.requestedUrls.single())
    }

    @Test
    fun throttle24hAndEtag304AndQuietErrorsWork() = runBlocking {
        val prefs = tempPreferences()
        var now = 1_000_000L
        val http = FakeUpdateHttpClient(
            responses = ArrayDeque(
                listOf(
                    Result.success(
                        HttpResponseData(
                            statusCode = 200,
                            etag = "\"etag-v61\"",
                            body = """
                            {
                              "tag_name": "v0.6.1",
                              "body": "Cached release",
                              "prerelease": false,
                              "draft": false,
                              "assets": [
                                {"name": "Seiri-0.6.1.apk", "size": 100, "browser_download_url": "https://github.com/a/Seiri-0.6.1.apk"},
                                {"name": "Seiri-0.6.1.apk.sha256", "size": 70, "browser_download_url": "https://github.com/a/Seiri-0.6.1.apk.sha256"}
                              ]
                            }
                            """.trimIndent(),
                        ),
                    ),
                    Result.success(HttpResponseData(statusCode = 304, body = "")),
                    Result.success(HttpResponseData(statusCode = 403, body = "rate limited")),
                    Result.failure(IOException("offline")),
                ),
            ),
        )
        val repo = UpdateRepository(prefs, http, installedVersionProvider = { "0.6.0" }, clock = { now })

        // First auto-check runs and stores ETag + cached release.
        val first = repo.checkIfDue()
        assertTrue(first is UpdateCheckResult.Available)

        // Within 24 hours, checkIfDue returns null without hitting HTTP.
        now += 60_000L
        assertNull(repo.checkIfDue())
        assertEquals(1, http.requestedUrls.size)

        // After 24 hours, checkIfDue sends If-None-Match and receives 304 -> cached update returned.
        now += UpdateRepository.AUTO_CHECK_INTERVAL_MS
        val second = repo.checkIfDue()
        assertTrue(second is UpdateCheckResult.Available)
        assertEquals("\"etag-v61\"", http.ifNoneMatchHeaders[1])

        // 403 and IOException produce quiet Error results without throwing.
        val rateLimited = repo.checkForUpdates()
        assertTrue(rateLimited is UpdateCheckResult.Error)
        val offline = repo.checkForUpdates()
        assertTrue(offline is UpdateCheckResult.Error)
    }

    private fun tempPreferences(): UserPreferences {
        val file = Files.createTempDirectory("seiri-updater-prefs").resolve("prefs.preferences_pb").toFile()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.Unconfined)) { file }
        return UserPreferences(store)
    }

    private class FakeUpdateHttpClient(
        private val responses: ArrayDeque<Result<HttpResponseData>>,
    ) : UpdateHttpClient {
        val requestedUrls = mutableListOf<String>()
        val ifNoneMatchHeaders = mutableListOf<String?>()

        override fun getText(
            url: String,
            userAgent: String,
            accept: String?,
            ifNoneMatch: String?,
            maxBytes: Int,
        ): HttpResponseData {
            requestedUrls += url
            ifNoneMatchHeaders += ifNoneMatch
            return responses.removeFirst().getOrThrow()
        }

        override fun downloadToFile(
            url: String,
            destination: File,
            userAgent: String,
            onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            isCancelled: () -> Boolean,
        ) {
            error("Unused in repository test")
        }
    }
}
