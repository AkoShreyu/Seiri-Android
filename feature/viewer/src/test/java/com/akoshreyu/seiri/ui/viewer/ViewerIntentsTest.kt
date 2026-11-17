/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import android.content.Intent
import com.akoshreyu.seiri.data.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ViewerIntentsTest {
    @Test
    fun setAsIntentIsAttachDataChooserForImages() {
        val image = item("image/jpeg")
        val chooser = setAsIntent(image)!!
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val attach = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(Intent.ACTION_ATTACH_DATA, attach.action)
        assertEquals("image/jpeg", attach.type)
        assertEquals(image.contentUri, attach.dataString)
        assertTrue(attach.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertNull(setAsIntent(item("video/mp4")))
        assertNull(setAsIntent(item("")))
    }

    @Test
    fun editIntentIsEditWithReadAndWriteForImages() {
        val image = item("image/png")
        val edit = editIntent(image)!!
        assertEquals(Intent.ACTION_EDIT, edit.action)
        assertEquals("image/png", edit.type)
        assertEquals(image.contentUri, edit.dataString)
        val grants = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        assertEquals(grants, edit.flags and grants)
        assertNull(editIntent(item("video/mp4")))
        assertNull(editIntent(item("")))
    }

    private fun item(mime: String) = MediaItem(
        id = 1,
        path = "/storage/emulated/0/DCIM/Camera/a.jpg",
        displayName = "a.jpg",
        mimeType = mime,
        dateTakenMillis = 0,
        dateModifiedMillis = 0,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/1",
    )
}
