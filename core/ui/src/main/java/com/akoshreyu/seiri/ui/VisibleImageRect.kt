/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

/**
 * The photo as drawn with [androidx.compose.ui.layout.ContentScale.Fit], then user zoom and pan.
 * [userScale] is 1 when the user has not zoomed. [panX] and [panY] shift the scaled rect
 * after it has been centered. The clipped fields stay inside the container.
 */
data class VisibleImageRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val unclippedLeft: Float,
    val unclippedTop: Float,
    val unclippedWidth: Float,
    val unclippedHeight: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

fun visibleImageRect(
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
    userScale: Float = 1f,
    panX: Float = 0f,
    panY: Float = 0f,
): VisibleImageRect {
    if (containerWidth <= 0f || containerHeight <= 0f || imageWidth <= 0f || imageHeight <= 0f) {
        return VisibleImageRect(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    }
    val fit = minOf(containerWidth / imageWidth, containerHeight / imageHeight)
    val scale = fit * userScale.coerceAtLeast(0f)
    val drawnWidth = imageWidth * scale
    val drawnHeight = imageHeight * scale
    return clipImageRect(
        containerWidth = containerWidth,
        containerHeight = containerHeight,
        unclippedLeft = containerWidth / 2f + panX - drawnWidth / 2f,
        unclippedTop = containerHeight / 2f + panY - drawnHeight / 2f,
        unclippedWidth = drawnWidth,
        unclippedHeight = drawnHeight,
    )
}

/** Clips an already-positioned photo rect to the container. */
fun clipImageRect(
    containerWidth: Float,
    containerHeight: Float,
    unclippedLeft: Float,
    unclippedTop: Float,
    unclippedWidth: Float,
    unclippedHeight: Float,
): VisibleImageRect {
    if (containerWidth <= 0f || containerHeight <= 0f) {
        return VisibleImageRect(0f, 0f, 0f, 0f, unclippedLeft, unclippedTop, unclippedWidth, unclippedHeight)
    }
    val clipLeft = unclippedLeft.coerceIn(0f, containerWidth)
    val clipTop = unclippedTop.coerceIn(0f, containerHeight)
    val clipRight = (unclippedLeft + unclippedWidth).coerceIn(0f, containerWidth)
    val clipBottom = (unclippedTop + unclippedHeight).coerceIn(0f, containerHeight)
    return VisibleImageRect(
        left = clipLeft,
        top = clipTop,
        width = (clipRight - clipLeft).coerceAtLeast(0f),
        height = (clipBottom - clipTop).coerceAtLeast(0f),
        unclippedLeft = unclippedLeft,
        unclippedTop = unclippedTop,
        unclippedWidth = unclippedWidth,
        unclippedHeight = unclippedHeight,
    )
}
