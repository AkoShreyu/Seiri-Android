/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

// Adapted from Coon Gallery (https://github.com/BOTPanzer/Coon-Gallery)
// GalleryTheme.kt — dynamic Material You colors that follow the system theme.

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Dynamic Material You. Schemes come from the wallpaper, not a fixed Photos blue.
 * Selected chrome uses `secondaryContainer` / `onSecondaryContainer`.
 *
 * Titles, headlines, and display follow the GM3 sizes. Google Sans is not bundled,
 * so both the title family and the content family are the generic sans; medium
 * weight marks the content-medium roles (titles small/medium, labels).
 */
private val TitleFont = FontFamily.SansSerif
private val ContentFont = FontFamily.SansSerif

fun seiriTypography(): Typography = Typography(
    displayLarge = title(57, 64),
    displayMedium = title(45, 52),
    displaySmall = title(36, 44),
    headlineLarge = title(32, 40),
    headlineMedium = title(28, 36),
    headlineSmall = title(24, 32),
    titleLarge = title(22, 28),
    titleMedium = content(16, 24, medium = true),
    titleSmall = content(14, 20, medium = true),
    bodyLarge = content(16, 24, medium = false),
    bodyMedium = content(14, 20, medium = false),
    bodySmall = content(12, 16, medium = false, tracking = 0.00833333f),
    labelLarge = content(14, 20, medium = true),
    labelMedium = content(12, 16, medium = true, tracking = 0.00833333f),
    labelSmall = content(11, 16, medium = true, tracking = 0.00909091f),
)

private fun title(size: Int, line: Int) = TextStyle(
    fontFamily = TitleFont,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = line.sp,
)

private fun content(size: Int, line: Int, medium: Boolean, tracking: Float = 0f) = TextStyle(
    fontFamily = ContentFont,
    fontWeight = if (medium) FontWeight.Medium else FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
)

@Composable
fun SeiriTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = if (darkTheme) {
        dynamicDarkColorScheme(context)
    } else {
        dynamicLightColorScheme(context)
    }
    val typography = remember { seiriTypography() }
    MaterialTheme(colorScheme = colorScheme, typography = typography, content = content)
}
