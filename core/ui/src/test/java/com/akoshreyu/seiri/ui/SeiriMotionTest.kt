/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SeiriMotionTest {
    @Test
    fun durationsMatchGm3Tokens() {
        assertEquals(50, SeiriMotion.Short1)
        assertEquals(100, SeiriMotion.Short2)
        assertEquals(150, SeiriMotion.Short3)
        assertEquals(200, SeiriMotion.Short4)
        assertEquals(250, SeiriMotion.Medium1)
        assertEquals(300, SeiriMotion.Medium2)
        assertEquals(350, SeiriMotion.Medium3)
        assertEquals(400, SeiriMotion.Medium4)
        assertEquals(450, SeiriMotion.Long1)
        assertEquals(500, SeiriMotion.Long2)
        assertEquals(550, SeiriMotion.Long3)
        assertEquals(600, SeiriMotion.Long4)
        assertEquals(700, SeiriMotion.ExtraLong1)
        assertEquals(800, SeiriMotion.ExtraLong2)
        assertEquals(900, SeiriMotion.ExtraLong3)
        assertEquals(1000, SeiriMotion.ExtraLong4)
    }

    @Test
    fun sharedEasingsUseTheSpecControlPoints() {
        assertArrayEquals(floatArrayOf(0.4f, 0f, 0.2f, 1f), SeiriMotion.curves.getValue("fastOutSlowIn"), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0.2f, 1f), SeiriMotion.curves.getValue("linearOutSlowIn"), 0f)
        assertArrayEquals(floatArrayOf(0.4f, 0f, 1f, 1f), SeiriMotion.curves.getValue("fastOutLinearIn"), 0f)
        assertArrayEquals(floatArrayOf(0.2f, 0f, 0f, 1f), SeiriMotion.curves.getValue("standard"), 0f)
        assertArrayEquals(floatArrayOf(0.3f, 0f, 1f, 1f), SeiriMotion.curves.getValue("standardAccelerate"), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 1f), SeiriMotion.curves.getValue("standardDecelerate"), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f), SeiriMotion.curves.getValue("linear"), 0f)
        assertArrayEquals(floatArrayOf(0.3f, 0f, 0.8f, 0.2f), SeiriMotion.curves.getValue("emphasizedAccelerate"), 0f)
        assertArrayEquals(floatArrayOf(0.1f, 0.7f, 0.1f, 1f), SeiriMotion.curves.getValue("emphasizedDecelerate"), 0f)
        assertEquals(0f, SeiriMotion.FastOutSlowIn.transform(0f), 0.0001f)
        assertEquals(1f, SeiriMotion.LinearOutSlowIn.transform(1f), 0.0001f)
        assertEquals(0f, SeiriMotion.EmphasizedDecelerate.transform(0f), 0.0001f)
    }

    @Test
    fun quinticEaseOutMatchesThePagerPolynomial() {
        assertEquals(0f, SeiriMotion.quinticEaseOut(0f), 0.0001f)
        assertEquals(0.96875f, SeiriMotion.quinticEaseOut(0.5f), 0.0001f)
        assertEquals(1f, SeiriMotion.quinticEaseOut(1f), 0.0001f)
    }

    @Test
    fun platformDefaultIsAccelerateDecelerate() {
        assertEquals(0f, SeiriMotion.platformAccelerateDecelerate(0f), 0.0001f)
        assertEquals(0.5f, SeiriMotion.platformAccelerateDecelerate(0.5f), 0.0001f)
        assertEquals(1f, SeiriMotion.platformAccelerateDecelerate(1f), 0.0001f)
    }

    @Test
    fun gm3TypeRoles() {
        val type = seiriTypography()
        assertEquals(57.sp, type.displayLarge.fontSize)
        assertEquals(64.sp, type.displayLarge.lineHeight)
        assertEquals(22.sp, type.titleLarge.fontSize)
        assertEquals(28.sp, type.titleLarge.lineHeight)
        assertEquals(FontWeight.Normal, type.titleLarge.fontWeight)
        assertEquals(16.sp, type.titleMedium.fontSize)
        assertEquals(FontWeight.Medium, type.titleMedium.fontWeight)
        assertEquals(14.sp, type.titleSmall.fontSize)
        assertEquals(20.sp, type.titleSmall.lineHeight)
        assertEquals(16.sp, type.bodyLarge.fontSize)
        assertEquals(FontWeight.Normal, type.bodyLarge.fontWeight)
        assertEquals(14.sp, type.bodyMedium.fontSize)
        assertEquals(12.sp, type.bodySmall.fontSize)
        assertEquals(14.sp, type.labelLarge.fontSize)
        assertEquals(12.sp, type.labelMedium.fontSize)
        assertEquals(11.sp, type.labelSmall.fontSize)
        assertEquals(FontWeight.Medium, type.labelSmall.fontWeight)
    }
}
