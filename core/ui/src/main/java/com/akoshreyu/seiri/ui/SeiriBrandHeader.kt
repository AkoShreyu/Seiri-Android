/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * Tracks whether the home brand header entrance animation has already played in this process
 * so navigating back to Collections does not replay it.
 */
object SeiriBrandLaunchState {
    @Volatile
    var hasAnimated: Boolean = false

    fun reset() {
        hasAnimated = false
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SeiriBrandHeader(
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.app_display_name),
) {
    val animationsEnabled = rememberSeiriAnimationsEnabled()
    val shouldAnimate = remember(animationsEnabled) {
        animationsEnabled && !SeiriBrandLaunchState.hasAnimated
    }
    var settled by remember(shouldAnimate) { mutableStateOf(!shouldAnimate) }
    val logoScale = remember(shouldAnimate) { Animatable(if (shouldAnimate) 0.7f else 1f) }
    val logoRotation = remember(shouldAnimate) { Animatable(if (shouldAnimate) -10f else 0f) }
    val letterProgress = remember(shouldAnimate, title) {
        List(title.length) { Animatable(if (shouldAnimate) 0f else 1f) }
    }

    if (shouldAnimate) {
        val logoSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        val letterSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
        LaunchedEffect(title) {
            SeiriBrandLaunchState.hasAnimated = true
            val jobs = buildList {
                add(launch { logoScale.animateTo(1f, logoSpec) })
                add(launch { logoRotation.animateTo(0f, logoSpec) })
                title.indices.forEach { index ->
                    add(
                        launch {
                            delay(index * LETTER_STAGGER_MS)
                            letterProgress[index].animateTo(1f, letterSpec)
                        },
                    )
                }
            }
            jobs.joinAll()
            settled = true
        }
    }

    val slideOffsetPx = with(LocalDensity.current) { 8.dp.toPx() }
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            text = AnnotatedString(title)
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_seiri_hearts),
            contentDescription = null,
            modifier = Modifier
                .size(26.dp)
                .graphicsLayer {
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                    rotationZ = logoRotation.value
                },
        )
        if (settled) {
            Text(
                text = title,
                fontFamily = Lora,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                modifier = Modifier.clearAndSetSemantics {},
            )
        } else {
            Row(modifier = Modifier.clearAndSetSemantics {}) {
                title.forEachIndexed { index, ch ->
                    val progress = letterProgress[index].value
                    Text(
                        text = ch.toString(),
                        fontFamily = Lora,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        modifier = Modifier.graphicsLayer {
                            alpha = progress.coerceIn(0f, 1f)
                            translationY = (1f - progress) * slideOffsetPx
                        },
                    )
                }
            }
        }
    }
}

private const val LETTER_STAGGER_MS = 35L
