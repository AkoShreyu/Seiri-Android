/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.update

import com.akoshreyu.seiri.data.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException

class UpdateRepository(
    private val preferences: UserPreferences,
    private val httpClient: UpdateHttpClient = UrlConnectionUpdateHttpClient(),
    private val installedVersionProvider: () -> String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkIfDue(): UpdateCheckResult? {
        if (!preferences.updateAutoCheck.first()) return null
        val now = clock()
        val lastCheck = preferences.updateLastCheckAt.first()
        if (lastCheck > 0L && (now - lastCheck) < AUTO_CHECK_INTERVAL_MS) {
            return null
        }
        return checkForUpdates()
    }

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val installedRaw = installedVersionProvider()
        val installedVer = SemVer.parse(installedRaw)
            ?: return@withContext UpdateCheckResult.Error("Couldn't read installed app version")
        val includePrereleases = preferences.updateIncludePrereleases.first()
        val etag = preferences.updateLastEtag.first()
        val url = if (includePrereleases) RELEASES_LIST_URL else LATEST_RELEASE_URL
        val userAgent = "Seiri-Android/${installedVer.normalized}"
        val now = clock()

        val response = try {
            httpClient.getText(
                url = url,
                userAgent = userAgent,
                accept = GITHUB_ACCEPT,
                ifNoneMatch = etag,
            )
        } catch (_: IOException) {
            return@withContext UpdateCheckResult.Error("Couldn't check for updates")
        } catch (_: SecurityException) {
            return@withContext UpdateCheckResult.Error("Couldn't check for updates")
        }

        when (response.statusCode) {
            304 -> {
                preferences.touchUpdateCheckTime(now)
                val cached = preferences.updateCachedReleaseJson.first()?.let { raw ->
                    runCatching { json.decodeFromString(AvailableUpdate.serializer(), raw) }.getOrNull()
                }
                val cachedVer = cached?.let { SemVer.parse(it.versionName) }
                if (cached != null && cachedVer != null && cachedVer > installedVer) {
                    UpdateCheckResult.Available(cached)
                } else {
                    UpdateCheckResult.UpToDate
                }
            }
            in 200..299 -> {
                val releases = runCatching {
                    if (includePrereleases) {
                        json.decodeFromString(ListSerializer(GitHubReleaseDto.serializer()), response.body)
                    } else {
                        listOf(json.decodeFromString(GitHubReleaseDto.serializer(), response.body))
                    }
                }.getOrElse {
                    return@withContext UpdateCheckResult.Error("Couldn't read update information")
                }

                val best = selectUpdate(releases, installedVer, includePrereleases)
                val cachedJson = best?.let { json.encodeToString(AvailableUpdate.serializer(), it) }
                preferences.recordUpdateCheck(now, response.etag, cachedJson)
                if (best != null) {
                    UpdateCheckResult.Available(best)
                } else {
                    UpdateCheckResult.UpToDate
                }
            }
            403, 429 -> UpdateCheckResult.Error("Couldn't check for updates right now (rate limit)")
            404 -> {
                preferences.recordUpdateCheck(now, response.etag, null)
                UpdateCheckResult.UpToDate
            }
            else -> UpdateCheckResult.Error("Couldn't check for updates")
        }
    }

    internal fun selectUpdate(
        releases: List<GitHubReleaseDto>,
        installedVer: SemVer,
        includePrereleases: Boolean,
    ): AvailableUpdate? {
        val candidates = releases.mapNotNull { dto ->
            if (dto.draft) return@mapNotNull null
            if (!includePrereleases && dto.prerelease) return@mapNotNull null
            val semVer = SemVer.parse(dto.tagName) ?: return@mapNotNull null
            if (semVer <= installedVer) return@mapNotNull null
            val ver = semVer.normalized
            val apkAsset = dto.assets.firstOrNull { it.name == "Seiri-$ver.apk" } ?: return@mapNotNull null
            val shaAsset = dto.assets.firstOrNull { it.name == "Seiri-$ver.apk.sha256" } ?: return@mapNotNull null
            semVer to AvailableUpdate(
                tagName = dto.tagName,
                versionName = ver,
                releaseNotes = dto.body?.trim().orEmpty(),
                isPrerelease = dto.prerelease,
                apkName = apkAsset.name,
                apkUrl = apkAsset.downloadUrl,
                apkSizeBytes = apkAsset.size,
                sha256Url = shaAsset.downloadUrl,
            )
        }
        return candidates.maxByOrNull { it.first }?.second
    }

    companion object {
        const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/AkoShreyu/Seiri-Android/releases/latest"
        const val RELEASES_LIST_URL = "https://api.github.com/repos/AkoShreyu/Seiri-Android/releases?per_page=5"
        private const val GITHUB_ACCEPT = "application/vnd.github+json"
    }
}
