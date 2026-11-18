/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import java.util.Base64

/**
 * Search route args are query parameters. A folder key (`folder:/storage/...`) is cut at `/`
 * by route matching, so scope and album key travel as URL-safe base64.
 */
internal object SearchArgs {
    private const val MARK = "b64."

    fun pack(value: String): String {
        if (value.isEmpty()) return value
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
        return MARK + encoded
    }

    fun unpack(value: String): String {
        if (!value.startsWith(MARK)) return value
        val bytes = Base64.getUrlDecoder().decode(value.removePrefix(MARK))
        return String(bytes, Charsets.UTF_8)
    }
}

internal fun searchRoute(
    scope: String = "global",
    albumKey: String = "",
    query: String = "",
    sort: String = "newest",
    openFilters: Boolean = false,
): SearchRoute = SearchRoute(
    scope = SearchArgs.pack(scope),
    albumKey = SearchArgs.pack(albumKey),
    query = query,
    sort = sort,
    openFilters = openFilters,
)

internal fun SearchRoute.unpacked(): SearchRoute = copy(
    scope = SearchArgs.unpack(scope),
    albumKey = SearchArgs.unpack(albumKey),
)
