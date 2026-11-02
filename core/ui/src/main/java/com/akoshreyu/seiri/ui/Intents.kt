/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

fun launchIntent(context: Context, intent: Intent): Boolean {
    val toLaunch = Intent(intent)
    if (context !is Activity) {
        toLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val resolved = context.packageManager.resolveActivity(toLaunch, PackageManager.MATCH_DEFAULT_ONLY)
    if (resolved == null) return false
    return try {
        context.startActivity(toLaunch)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
