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
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/** Keys shared by the home album cover, the album header, the grid thumbnail, and the viewer. */
object SeiriShare {
    const val MOTION_MILLIS = 300

    /**
     * Non-shared content finishes fading at this fraction of [MOTION_MILLIS].
     * The rest of the motion is only the shared-element bounds change.
     */
    const val CONTENT_FADE_FRACTION = 0.3f

    /**
     * Maps transition progress so the fade reaches its end at [CONTENT_FADE_FRACTION] and holds.
     * Navigation-compose seeks predictive back with raw back-gesture progress and does not ease it.
     * On screens no wider than the platform 412dp linear threshold (a 1080px, 420dpi phone), that
     * progress equals drag distance divided by width, so 0.3 is 30% of the gesture.
     * Duration stays [MOTION_MILLIS], so a button pop samples the same curve.
     */
    val ContentFadeEasing: Easing = Easing { fraction ->
        (fraction / CONTENT_FADE_FRACTION).coerceIn(0f, 1f)
    }

    /** One fade spec for every NavHost enter and exit, including predictive back. */
    val ContentFadeSpec: FiniteAnimationSpec<Float> = tween(
        durationMillis = MOTION_MILLIS,
        easing = ContentFadeEasing,
    )

    fun media(id: Long): String = "media:$id"

    fun album(albumKey: String): String = "album:$albumKey"
}

val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Shared element driven by the NavHost's transition. Bounds keep the full [SeiriShare.MOTION_MILLIS]
 * tween. The element is drawn in the overlay (not with the screen fade), so it stays opaque while
 * non-shared content uses [SeiriShare.ContentFadeSpec]. Predictive back scrubs this same tween.
 * No-op outside a [SharedTransitionLayout].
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
            // Default is true. Set it so the screen fade cannot multiply this element's alpha.
            renderInOverlayDuringTransition = true,
        )
    }
}
