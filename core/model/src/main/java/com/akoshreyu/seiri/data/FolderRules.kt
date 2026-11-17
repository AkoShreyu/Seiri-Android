/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

/**
 * Decides which file paths belong in the gallery.
 *
 * A path is hidden when any segment starts with ".", when any folder segment is
 * named "thumbnail" (ASCII case-insensitive), or when it is inside a hidden folder.
 * Hidden folders match on a segment boundary: hiding `/Pictures/Twit` does not hide
 * `/Pictures/Twitter`.
 */
object FolderRules {
    fun normalizeFolderPath(path: String): String = path.replace('\\', '/').trimEnd('/')

    fun isPathVisible(path: String, hiddenFolders: Collection<String>): Boolean {
        val normalized = normalizeFolderPath(path)
        if (normalized.isEmpty()) return false
        val segments = normalized.split('/').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return false
        if (segments.any { it.startsWith(".") }) return false
        val folders = segments.dropLast(1)
        if (folders.any { it.equals(THUMBNAIL_FOLDER, ignoreCase = true) }) return false
        for (hidden in hiddenFolders) {
            val folder = normalizeFolderPath(hidden)
            if (folder.isEmpty()) continue
            if (normalized == folder || normalized.startsWith("$folder/")) return false
        }
        return true
    }

    /**
     * Library scan clause. Trashed rows stay even when Android has moved them under a dot
     * path (`/.trash-storage/.trashed-…`), which [visibilitySelection] would otherwise drop.
     * Non-trashed dot paths stay hidden.
     */
    fun libraryScanSelection(
        dataColumn: String,
        trashedColumn: String,
        hiddenFolders: Collection<String>,
    ): SqlSelection {
        val visibility = visibilitySelection(dataColumn, hiddenFolders)
        return SqlSelection("($trashedColumn != 0 OR (${visibility.clause}))", visibility.args)
    }

    /**
     * SQL fragment matching [isPathVisible] for a MediaStore `_data` column.
     * [dataColumn] is the column name, passed in so this function stays free of Android APIs.
     */
    fun visibilitySelection(dataColumn: String, hiddenFolders: Collection<String>): SqlSelection {
        val clauses = mutableListOf(
            "$dataColumn NOT LIKE ? ESCAPE '\\'",
            "$dataColumn NOT LIKE ? ESCAPE '\\'",
        )
        val args = mutableListOf("%/.%", "%/$THUMBNAIL_FOLDER/%")
        val folders = hiddenFolders.map(::normalizeFolderPath).filter { it.isNotEmpty() }.distinct()
        for (folder in folders) {
            clauses += "$dataColumn NOT LIKE ? ESCAPE '\\'"
            args += escapeLike(folder) + "/%"
            clauses += "$dataColumn != ?"
            args += folder
        }
        return SqlSelection(clauses.joinToString(" AND "), args)
    }

    /** Files whose immediate parent is [folder]. Nested directories are excluded. */
    fun directChildrenSelection(dataColumn: String, folder: String): SqlSelection {
        val escaped = escapeLike(normalizeFolderPath(folder))
        return SqlSelection(
            "$dataColumn LIKE ? ESCAPE '\\' AND $dataColumn NOT LIKE ? ESCAPE '\\'",
            listOf("$escaped/%", "$escaped/%/%"),
        )
    }

    /** LIKE pattern matching everything under [folder], with `%`, `_`, and `\` escaped. */
    fun likePrefix(folder: String): String = escapeLike(normalizeFolderPath(folder)) + "/%"

    /**
     * Rewrites [path] when it is [from] or a child of it. Other paths stay put, so
     * `/Pictures/Twit` does not rewrite `/Pictures/Twitter`.
     */
    fun rewriteRoot(path: String, from: String, to: String): String {
        val normal = normalizeFolderPath(path)
        val source = normalizeFolderPath(from)
        val dest = normalizeFolderPath(to)
        if (source.isEmpty() || dest.isEmpty()) return normal
        if (normal == source) return dest
        val prefix = "$source/"
        if (normal.startsWith(prefix)) return dest + normal.removePrefix(source)
        return normal
    }

    private fun escapeLike(literal: String): String = buildString(literal.length) {
        for (character in literal) {
            if (character == '\\' || character == '%' || character == '_') append('\\')
            append(character)
        }
    }

    private const val THUMBNAIL_FOLDER = "thumbnail"
}

data class SqlSelection(val clause: String, val args: List<String>)
