/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing

/**
 * GM3 durations and the Photos/M3 easings from the gallery spec.
 * Use a token only where a call site names it. Do not restyle every animation to 300 ms.
 *
 * Tab-bar show/hide is [Short2] with [PlatformAccelerateDecelerate]: the Photos animator
 * sets no interpolator, so the platform `ViewPropertyAnimator` default applies.
 */
object SeiriMotion {
    const val Short1 = 50
    const val Short2 = 100
    const val Short3 = 150
    const val Short4 = 200
    const val Medium1 = 250
    const val Medium2 = 300
    const val Medium3 = 350
    const val Medium4 = 400
    const val Long1 = 450
    const val Long2 = 500
    const val Long3 = 550
    const val Long4 = 600
    const val ExtraLong1 = 700
    const val ExtraLong2 = 800
    const val ExtraLong3 = 900
    const val ExtraLong4 = 1000

    /** Cubic-bezier control points, x1 y1 x2 y2. Easings below are built from these. */
    val curves: Map<String, FloatArray> = mapOf(
        "fastOutSlowIn" to floatArrayOf(0.4f, 0.0f, 0.2f, 1.0f),
        "linearOutSlowIn" to floatArrayOf(0.0f, 0.0f, 0.2f, 1.0f),
        "fastOutLinearIn" to floatArrayOf(0.4f, 0.0f, 1.0f, 1.0f),
        "standard" to floatArrayOf(0.2f, 0.0f, 0.0f, 1.0f),
        "standardAccelerate" to floatArrayOf(0.3f, 0.0f, 1.0f, 1.0f),
        "standardDecelerate" to floatArrayOf(0.0f, 0.0f, 0.0f, 1.0f),
        "linear" to floatArrayOf(0.0f, 0.0f, 1.0f, 1.0f),
        "emphasizedAccelerate" to floatArrayOf(0.3f, 0.0f, 0.8f, 0.2f),
        "emphasizedDecelerate" to floatArrayOf(0.1f, 0.7f, 0.1f, 1.0f),
    )

    val FastOutSlowIn = curve("fastOutSlowIn")
    val LinearOutSlowIn = curve("linearOutSlowIn")
    val FastOutLinearIn = curve("fastOutLinearIn")
    val Standard = curve("standard")
    val StandardAccelerate = curve("standardAccelerate")
    val StandardDecelerate = curve("standardDecelerate")
    val Linear = curve("linear")
    val LegacyAccelerate = FastOutLinearIn
    val LegacyDecelerate = LinearOutSlowIn
    val EmphasizedAccelerate = curve("emphasizedAccelerate")
    val EmphasizedDecelerate = curve("emphasizedDecelerate")
    val QuinticEaseOut = Easing { quinticEaseOut(it) }
    val PlatformAccelerateDecelerate = Easing { platformAccelerateDecelerate(it) }

    /** `(t - 1)^5 + 1`, the ViewPager settle curve. */
    fun quinticEaseOut(t: Float): Float {
        val u = t - 1f
        return u * u * u * u * u + 1f
    }

    /** AccelerateDecelerateInterpolator: `cos((t + 1) π) / 2 + 0.5`. */
    fun platformAccelerateDecelerate(t: Float): Float =
        (kotlin.math.cos((t + 1.0) * Math.PI) / 2.0 + 0.5).toFloat()

    private fun curve(name: String): Easing {
        val points = curves.getValue(name)
        return CubicBezierEasing(points[0], points[1], points[2], points[3])
    }
}
