/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import com.akoshreyu.seiri.data.MediaItem

/** Wallpaper-style "set as". Null for video and for a blank mime. */
internal fun setAsIntent(item: MediaItem): Intent? {
    val attach = imageIntent(item, Intent.ACTION_ATTACH_DATA) ?: return null
    attach.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(attach, null)
}

/** External editor. Read and write grants. Null for video and for a blank mime. */
internal fun editIntent(item: MediaItem): Intent? {
    val edit = imageIntent(item, Intent.ACTION_EDIT) ?: return null
    edit.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    return edit
}

internal fun resolvesActivity(context: Context, intent: Intent): Boolean {
    val target = if (intent.action == Intent.ACTION_CHOOSER) {
        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) ?: intent
    } else {
        intent
    }
    return context.packageManager.resolveActivity(target, PackageManager.MATCH_DEFAULT_ONLY) != null
}

private fun imageIntent(item: MediaItem, action: String): Intent? {
    if (item.isVideo || item.mimeType.isBlank()) return null
    return Intent(action).apply {
        setDataAndType(item.contentUri.toUri(), item.mimeType)
    }
}
