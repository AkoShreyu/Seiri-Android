/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Determinate linear progress bar that uses Material 3 Expressive [LinearWavyProgressIndicator]
 * when animations are enabled and falls back to a static-wave [LinearProgressIndicator] under reduced motion.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SeiriLinearProgressIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    if (rememberSeiriAnimationsEnabled()) {
        LinearWavyProgressIndicator(
            progress = progress,
            modifier = modifier.fillMaxWidth(),
            color = color,
            trackColor = trackColor,
        )
    } else {
        LinearProgressIndicator(
            progress = progress,
            modifier = modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = color,
            trackColor = trackColor,
            strokeCap = StrokeCap.Round,
        )
    }
}

/**
 * Indeterminate circular indicator using [CircularWavyProgressIndicator] when animations are enabled,
 * falling back to [CircularProgressIndicator] under reduced motion.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SeiriCircularProgressIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    strokeWidth: Dp = 2.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = Color.Transparent,
    wavelength: Dp = 6.dp,
    gapSize: Dp = 1.dp,
) {
    if (rememberSeiriAnimationsEnabled()) {
        val strokePx = with(LocalDensity.current) { strokeWidth.toPx() }
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
        CircularWavyProgressIndicator(
            modifier = modifier.size(size),
            color = color,
            trackColor = trackColor,
            stroke = stroke,
            trackStroke = stroke,
            gapSize = gapSize,
            wavelength = wavelength,
        )
    } else {
        CircularProgressIndicator(
            modifier = modifier.size(size),
            strokeWidth = strokeWidth,
            color = color,
            trackColor = trackColor,
        )
    }
}

/**
 * Generic indeterminate loading placeholder using Material 3 Expressive [LoadingIndicator] when animations
 * are enabled, falling back to [CircularProgressIndicator] under reduced motion.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SeiriLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    if (rememberSeiriAnimationsEnabled()) {
        LoadingIndicator(
            modifier = modifier,
            color = color,
        )
    } else {
        CircularProgressIndicator(
            modifier = modifier,
            color = color,
        )
    }
}

/**
 * Short fade+slide [AnimatedContent] wrapper for live-updating progress counters,
 * bypassing the transition when reduced motion is enabled.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SeiriAnimatedCountText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
) {
    if (rememberSeiriAnimationsEnabled()) {
        val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<androidx.compose.ui.unit.IntOffset>()
        AnimatedContent(
            targetState = text,
            modifier = modifier,
            contentAlignment = Alignment.CenterEnd,
            transitionSpec = {
                (fadeIn(effectsSpec) + slideInVertically(spatialSpec) { it / 3 }) togetherWith
                    (fadeOut(effectsSpec) + slideOutVertically(spatialSpec) { -it / 3 })
            },
            label = "seiriCount",
        ) { value ->
            Text(
                text = value,
                style = style,
                fontWeight = fontWeight,
                color = color,
            )
        }
    } else {
        Text(
            text = text,
            style = style,
            fontWeight = fontWeight,
            color = color,
            modifier = modifier,
        )
    }
}
