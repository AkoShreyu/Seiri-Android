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
