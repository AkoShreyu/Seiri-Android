/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/** Keys shared by the home album cover, the album header, the grid thumbnail, and the viewer. */
object SeiriShare {
    const val MOTION_MILLIS = 300

    fun media(id: Long): String = "media:$id"

    fun album(albumKey: String): String = "album:$albumKey"
}

val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Shared element driven by the NavHost's transition. The same tween is seekable, so a predictive
 * back gesture scrubs this motion instead of playing a separate animation. No-op outside a
 * [SharedTransitionLayout].
 */
@Composable
fun Modifier.sharedTransitionKey(key: String?): Modifier {
    if (key == null) return this
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalNavAnimatedVisibilityScope.current ?: return this
    return with(shared) {
        sharedElement(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = animated,
            boundsTransform = { _, _ -> tween(durationMillis = SeiriShare.MOTION_MILLIS) },
        )
    }
}
