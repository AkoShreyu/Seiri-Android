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
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val GoogleSans = FontFamily(
    Font(R.font.google_sans_regular, FontWeight.Normal),
    Font(R.font.google_sans_medium, FontWeight.Medium),
    Font(R.font.google_sans_bold, FontWeight.Bold),
)

val Lora = FontFamily(
    Font(R.font.lora_regular, FontWeight.Normal),
    Font(R.font.lora_regular, FontWeight.Medium),
    Font(R.font.lora_regular, FontWeight.SemiBold),
    Font(R.font.lora_regular, FontWeight.Bold),
)

private val TitleFont = GoogleSans
private val ContentFont = GoogleSans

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

private val ExpressiveLight = lightColorScheme(
    primary = Color(0xFF9C4146),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDADA),
    onPrimaryContainer = Color(0xFF40000A),
    secondary = Color(0xFF775656),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDADA),
    onSecondaryContainer = Color(0xFF2C1516),
    background = Color(0xFFFFF8F7),
    surface = Color(0xFFFFF8F7),
    surfaceContainerHigh = Color(0xFFF3ECEB),
    surfaceContainerLow = Color(0xFFFBF2F1),
)

private val ExpressiveDark = darkColorScheme(
    primary = Color(0xFFFFB3B4),
    onPrimary = Color(0xFF5F121C),
    primaryContainer = Color(0xFF7D2A31),
    onPrimaryContainer = Color(0xFFFFDADA),
    secondary = Color(0xFFE7BDBE),
    onSecondary = Color(0xFF44292A),
    secondaryContainer = Color(0xFF5D3F40),
    onSecondaryContainer = Color(0xFFFFDADA),
    background = Color(0xFF1A1112),
    surface = Color(0xFF1A1112),
    surfaceContainerHigh = Color(0xFF2B2122),
    surfaceContainerLow = Color(0xFF201818),
)

private val OceanLight = lightColorScheme(
    primary = Color(0xFF006590),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8E6FF),
    onPrimaryContainer = Color(0xFF001E2F),
    secondary = Color(0xFF4F606E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2E5F5),
    onSecondaryContainer = Color(0xFF0B1D29),
    background = Color(0xFFF7F9FC),
    surface = Color(0xFFF7F9FC),
    surfaceContainerHigh = Color(0xFFE8EEF3),
    surfaceContainerLow = Color(0xFFF1F5F8),
)

private val OceanDark = darkColorScheme(
    primary = Color(0xFF86CFFF),
    onPrimary = Color(0xFF00344D),
    primaryContainer = Color(0xFF004C6E),
    onPrimaryContainer = Color(0xFFC8E6FF),
    secondary = Color(0xFFB6C9D8),
    onSecondary = Color(0xFF21323F),
    secondaryContainer = Color(0xFF384956),
    onSecondaryContainer = Color(0xFFD2E5F5),
    background = Color(0xFF0F1417),
    surface = Color(0xFF0F1417),
    surfaceContainerHigh = Color(0xFF22282C),
    surfaceContainerLow = Color(0xFF171D20),
)

private val ForestLight = lightColorScheme(
    primary = Color(0xFF236A4C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFAAF2C7),
    onPrimaryContainer = Color(0xFF002112),
    secondary = Color(0xFF4F6354),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1E8D5),
    onSecondaryContainer = Color(0xFF0C1F13),
    background = Color(0xFFF6FAF6),
    surface = Color(0xFFF6FAF6),
    surfaceContainerHigh = Color(0xFFE8EFE9),
    surfaceContainerLow = Color(0xFFF0F6F0),
)

private val ForestDark = darkColorScheme(
    primary = Color(0xFF8FD5AC),
    onPrimary = Color(0xFF003922),
    primaryContainer = Color(0xFF025134),
    onPrimaryContainer = Color(0xFFAAF2C7),
    secondary = Color(0xFFB6CCB9),
    onSecondary = Color(0xFF213527),
    secondaryContainer = Color(0xFF374B3D),
    onSecondaryContainer = Color(0xFFD1E8D5),
    background = Color(0xFF0F1511),
    surface = Color(0xFF0F1511),
    surfaceContainerHigh = Color(0xFF212823),
    surfaceContainerLow = Color(0xFF161D18),
)

private val BlossomLight = lightColorScheme(
    primary = Color(0xFF8C4A60),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = Color(0xFF3A071D),
    secondary = Color(0xFF74565F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E2),
    onSecondaryContainer = Color(0xFF2B151C),
    background = Color(0xFFFFF8F8),
    surface = Color(0xFFFFF8F8),
    surfaceContainerHigh = Color(0xFFF4EBEC),
    surfaceContainerLow = Color(0xFFFAF1F2),
)

private val BlossomDark = darkColorScheme(
    primary = Color(0xFFFFAFD2),
    onPrimary = Color(0xFF541D32),
    primaryContainer = Color(0xFF703349),
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = Color(0xFFE2BDC6),
    onSecondary = Color(0xFF422931),
    secondaryContainer = Color(0xFF5B3F48),
    onSecondaryContainer = Color(0xFFFFD9E2),
    background = Color(0xFF191113),
    surface = Color(0xFF191113),
    surfaceContainerHigh = Color(0xFF292022),
    surfaceContainerLow = Color(0xFF1F1719),
)

private val MonochromeLight = lightColorScheme(
    primary = Color(0xFF2E2E2E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E0E0),
    onPrimaryContainer = Color(0xFF141414),
    secondary = Color(0xFF5C5C5C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECECEC),
    onSecondaryContainer = Color(0xFF1A1A1A),
    background = Color(0xFFFBFBFB),
    surface = Color(0xFFFBFBFB),
    surfaceContainerHigh = Color(0xFFEFEFEF),
    surfaceContainerLow = Color(0xFFF5F5F5),
)

private val MonochromeDark = darkColorScheme(
    primary = Color(0xFFE2E2E2),
    onPrimary = Color(0xFF1A1A1A),
    primaryContainer = Color(0xFF383838),
    onPrimaryContainer = Color(0xFFEEEEEE),
    secondary = Color(0xFFC6C6C6),
    onSecondary = Color(0xFF2E2E2E),
    secondaryContainer = Color(0xFF454545),
    onSecondaryContainer = Color(0xFFE0E0E0),
    background = Color(0xFF121212),
    surface = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF262626),
    surfaceContainerLow = Color(0xFF1A1A1A),
)

@Composable
fun SeiriTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    palette: String = "system",
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when (palette) {
        "expressive" -> if (darkTheme) ExpressiveDark else ExpressiveLight
        "ocean" -> if (darkTheme) OceanDark else OceanLight
        "forest" -> if (darkTheme) ForestDark else ForestLight
        "blossom" -> if (darkTheme) BlossomDark else BlossomLight
        "monochrome" -> if (darkTheme) MonochromeDark else MonochromeLight
        else -> if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    val typography = remember { seiriTypography() }
    MaterialTheme(colorScheme = colorScheme, typography = typography, content = content)
}
