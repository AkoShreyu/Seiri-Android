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
     * Forward navigation and non-album pops finish their crossfade at this fraction of
     * [MOTION_MILLIS]. A NavHost seek samples the tween at `progress * duration` and then
     * applies this easing, so the fade is done once progress reaches the fraction.
     */
    const val CONTENT_FADE_FRACTION = 0.3f

    /**
     * Album pops finish the outgoing fade at this fraction of back progress.
     *
     * Navigation-compose 2.10.2 seeks with raw `NavigationEvent.progress`
     * (`SeekableTransitionState.seekTo` samples `duration * progress`, then easing).
     * That progress is `BackProgressAnimator`'s spring (stiffness 1500, critical damping,
     * scaled by 100), and `WindowOnBackInvokedDispatcher` rebases the tracker on the first
     * move after `onBackStarted`. On a 1080px, 420dpi screen the linear threshold is 412dp,
     * so touch progress would be drag/width — but the rebase makes DOWN x=2, MOVE x=200,
     * MOVE x=350 settle at `(350 - 200) / 1080 ≈ 0.14`, and a fast swipe lags near 0.15.
     * A fade that ended at 0.30 is still about half opaque there (the grid seen at x=350).
     * Ending at 0.12 is under that delivered progress, so the album is clear. Button back
     * plays this same tween.
     */
    const val ALBUM_POP_FADE_FRACTION = 0.12f

    val ContentFadeEasing: Easing = Easing { fraction ->
        (fraction / CONTENT_FADE_FRACTION).coerceIn(0f, 1f)
    }

    val AlbumPopFadeEasing: Easing = Easing { fraction ->
        (fraction / ALBUM_POP_FADE_FRACTION).coerceIn(0f, 1f)
    }

    /** Crossfade for forward navigation and pops other than leaving an album. */
    val ContentFadeSpec: FiniteAnimationSpec<Float> = tween(
        durationMillis = MOTION_MILLIS,
        easing = ContentFadeEasing,
    )

    /** Outgoing fade when leaving an album, for both the predictive gesture and button back. */
    val AlbumPopFadeSpec: FiniteAnimationSpec<Float> = tween(
        durationMillis = MOTION_MILLIS,
        easing = AlbumPopFadeEasing,
    )

    fun media(id: Long): String = "media:$id"

    fun album(albumKey: String): String = "album:$albumKey"
}

val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Shared element driven by the NavHost's transition. Bounds keep the full [SeiriShare.MOTION_MILLIS]
 * tween. A matched element (the album cover) is drawn in the overlay, so the screen fade does not
 * multiply it. An unmatched key, including a grid thumbnail, stays in the fading parent.
 * `renderInOverlayDuringTransition` only lifts an element once a match is configured.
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
