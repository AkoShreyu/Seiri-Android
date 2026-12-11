/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data.update

/**
 * Semantic Version parser and comparator supporting optional leading `v` and pre-release tags
 * (e.g. `0.6.0-beta.1 < 0.6.0`). Build metadata (`+...`) is ignored per SemVer 2.0.0.
 */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: List<String> = emptyList(),
) : Comparable<SemVer> {

    val normalized: String
        get() = buildString {
            append("$major.$minor.$patch")
            if (preRelease.isNotEmpty()) {
                append('-')
                append(preRelease.joinToString("."))
            }
        }

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        if (preRelease.isEmpty() && other.preRelease.isEmpty()) return 0
        if (preRelease.isEmpty()) return 1
        if (other.preRelease.isEmpty()) return -1

        val count = minOf(preRelease.size, other.preRelease.size)
        for (i in 0 until count) {
            val a = preRelease[i]
            val b = other.preRelease[i]
            if (a == b) continue
            val aNum = a.toLongOrNull()
            val bNum = b.toLongOrNull()
            return when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1 // Numeric identifiers always have lower precedence than non-numeric.
                bNum != null -> 1
                else -> a.compareTo(b)
            }
        }
        return preRelease.size.compareTo(other.preRelease.size)
    }

    companion object {
        private val CoreRegex = Regex("""^(\d+)\.(\d+)\.(\d+)$""")

        fun parse(raw: String): SemVer? {
            val stripped = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+').trim()
            if (stripped.isEmpty()) return null
            val dashIndex = stripped.indexOf('-')
            val corePart = if (dashIndex >= 0) stripped.substring(0, dashIndex) else stripped
            val prePart = if (dashIndex >= 0) stripped.substring(dashIndex + 1) else null
            val match = CoreRegex.matchEntire(corePart) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            val preIds = if (prePart == null) {
                emptyList()
            } else {
                val parts = prePart.split('.')
                if (parts.any { it.isEmpty() }) return null
                parts
            }
            return SemVer(major, minor, patch, preIds)
        }
    }
}
