/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FloatingTabBarTest {
    @Test
    fun contentInsetIsTheBarPlusBothVerticalMargins() {
        assertEquals(56, FloatingTabMetrics.BarMinHeightDp)
        assertEquals(16, FloatingTabMetrics.OuterVerticalDp)
        assertEquals(88, FloatingTabMetrics.ContentInsetDp)
        assertEquals(3, FloatingTabMetrics.ElevationDp)
        assertEquals(56, FloatingTabMetrics.SearchDiameterDp)
        assertEquals(8, FloatingTabMetrics.SearchGapDp)
        assertEquals(24, FloatingTabMetrics.PillRadiusDp)
        assertEquals(14, FloatingTabMetrics.LabelDp)
        assertEquals(12, FloatingTabMetrics.LabelSmallDp)
        assertEquals(100, FloatingTabMetrics.SlideMillis)
        assertEquals(SeiriMotion.Short2, FloatingTabMetrics.SlideMillis)
    }

    @Test
    fun expanded14WinsWhenTheRowFits() {
        val chrome = resolveTabChrome(200f, 200f, 180f, 140f, 120f, 80f)
        assertEquals(TabChromeMode.Expanded, chrome.mode)
        assertEquals(14, chrome.labelDp)
    }

    @Test
    fun labelShrinksTo12BeforeTheIconDrops() {
        val chrome = resolveTabChrome(180f, 200f, 180f, 140f, 120f, 80f)
        assertEquals(TabChromeMode.Expanded, chrome.mode)
        assertEquals(12, chrome.labelDp)
    }

    @Test
    fun compactDropsTheIconAndKeepsTheLabel() {
        val chrome = resolveTabChrome(140f, 200f, 190f, 140f, 120f, 80f)
        assertEquals(TabChromeMode.Compact, chrome.mode)
        assertEquals(14, chrome.labelDp)
    }

    @Test
    fun compactLabelShrinksBeforeIconOnly() {
        val chrome = resolveTabChrome(120f, 200f, 190f, 140f, 120f, 80f)
        assertEquals(TabChromeMode.Compact, chrome.mode)
        assertEquals(12, chrome.labelDp)
    }

    @Test
    fun iconOnlyIsTheLastResort() {
        val chrome = resolveTabChrome(80f, 200f, 190f, 140f, 120f, 90f)
        assertEquals(TabChromeMode.IconOnly, chrome.mode)
        val stillIcons = resolveTabChrome(10f, 200f, 190f, 140f, 120f, 90f)
        assertEquals(TabChromeMode.IconOnly, stillIcons.mode)
    }

    @Test
    fun hideDistanceAddsTheNavInsetToTheChrome() {
        assertEquals(88f, tabBarHideDistanceDp(0f), 0f)
        assertEquals(136f, tabBarHideDistanceDp(48f), 0f)
    }
}
