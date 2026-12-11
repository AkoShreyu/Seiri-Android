/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.core.net.toUri
import com.akoshreyu.seiri.data.MediaItem

object ClipboardCopy {
    fun copyMedia(context: Context, item: MediaItem): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        val clip = ClipData.newUri(context.contentResolver, item.displayName, item.contentUri.toUri())
        clipboard.setPrimaryClip(clip)
        return true
    }

    /**
     * Items to place on the clipboard. Null when [resolved] is not every selected id,
     * so a loaded page is not reported as the whole selection.
     */
    fun itemsForClipboard(selected: Set<Long>, resolved: List<MediaItem>): List<MediaItem>? {
        if (selected.isEmpty() || resolved.size != selected.size) return null
        for (item in resolved) {
            if (item.id !in selected) return null
        }
        return resolved
    }

    fun copyMediaList(context: Context, items: List<MediaItem>): Boolean {
        if (items.isEmpty()) return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        val clip = ClipData.newUri(context.contentResolver, items.first().displayName, items.first().contentUri.toUri())
        for (i in 1 until items.size) {
            clip.addItem(ClipData.Item(items[i].contentUri.toUri()))
        }
        clipboard.setPrimaryClip(clip)
        return true
    }
}
