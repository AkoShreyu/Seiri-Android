/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private class QuinticSettleSpec(
    private val durationMillis: () -> Int,
) : AnimationSpec<Float> {
    override fun <V : AnimationVector> vectorize(
        converter: TwoWayConverter<Float, V>,
    ): VectorizedAnimationSpec<V> {
        val duration = durationMillis().coerceIn(1, ViewerMotion.SETTLE_CAP_MS)
        return tween<Float>(durationMillis = duration, easing = Quintic).vectorize(converter)
    }
}

private val Quintic: Easing = Easing { quinticEaseOut(it) }

/**
 * 24 dp is applied by the pager. A fling changes page only when travel exceeds 25 dp and
 * speed exceeds 400 dp/s; otherwise the pager's 0.4 positional threshold decides.
 * Settle uses the ViewPager duration, capped at 600 ms, with quintic ease-out.
 */
@Composable
internal fun viewerPagerFlingBehavior(state: PagerState): TargetedFlingBehavior {
    val density = LocalDensity.current
    val durationHolder = remember { intArrayOf(ViewerMotion.SETTLE_CAP_MS) }
    val spec = remember { QuinticSettleSpec { durationHolder[0] } }
    val inner = PagerDefaults.flingBehavior(
        state = state,
        snapAnimationSpec = spec,
        snapPositionalThreshold = ViewerMotion.SNAP_POSITIONAL_THRESHOLD,
    )
    val minDistance = with(density) { ViewerMotion.FLING_DISTANCE_DP.dp.toPx() }
    val minVelocity = with(density) { ViewerMotion.FLING_VELOCITY_DP_PER_SEC.dp.toPx() }
    val pageMargin = with(density) { ViewerMotion.PAGE_GAP_DP.dp.toPx() }
    return remember(inner, minDistance, minVelocity, pageMargin, state) {
        object : TargetedFlingBehavior {
            override suspend fun ScrollScope.performFling(
                initialVelocity: Float,
                onRemainingDistanceUpdated: (Float) -> Unit,
            ): Float {
                val page = state.layoutInfo.pageSize.toFloat()
                val dx = state.currentPageOffsetFraction * page
                val velocity = if (
                    abs(initialVelocity) > minVelocity && !pagerFlingCommits(dx, initialVelocity, minDistance, minVelocity)
                ) {
                    0f
                } else {
                    initialVelocity
                }
                durationHolder[0] = viewPagerSettleDurationMillis(dx, velocity, page, pageMargin)
                return with(inner) { performFling(velocity, onRemainingDistanceUpdated) }
            }
        }
    }
}
