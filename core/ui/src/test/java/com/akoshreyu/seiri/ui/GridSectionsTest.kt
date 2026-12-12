/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridSectionsTest {
    private val utc = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 11, 17)

    @Test
    fun monthCollapsesDaysAndDayKeepsThem() {
        val first = LocalDate.of(2026, 11, 17).atStartOfDay(utc).toInstant().toEpochMilli()
        val second = LocalDate.of(2026, 11, 18).atStartOfDay(utc).toInstant().toEpochMilli()
        val dayA = timeBucket(first, SectionGrain.Day, utc)
        val dayB = timeBucket(second, SectionGrain.Day, utc)
        val monthA = timeBucket(first, SectionGrain.Month, utc)
        val monthB = timeBucket(second, SectionGrain.Month, utc)
        assertTrue(dayA != dayB)
        assertEquals(monthA, monthB)
        assertEquals(SectionGrain.Month, sectionGrain(GridZoomLevel.Month))
        assertEquals(SectionGrain.Day, sectionGrain(GridZoomLevel.Day))
        assertEquals(SectionGrain.Day, sectionGrain(GridZoomLevel.Comfortable))
    }

    @Test
    fun nullBucketsStickToTheNeighbourAndThenSplit() {
        assertEquals(listOf<Long?>(5, 5, 5, 5, 5, 9), fillBuckets(listOf(null, 5, null, 5, null, 9)))
        assertEquals(listOf(null, null), fillBuckets(listOf(null, null)))
        val spans = sectionSpans(fillBuckets(listOf(5L, 5L, 9L)))
        assertEquals(2, spans.size)
        assertEquals(SectionSpan(5L, 0, 2), spans[0])
        assertEquals(SectionSpan(9L, 2, 3), spans[1])
    }

    @Test
    fun titlesUseTodayYesterdayAndTheMonthBucket() {
        val todayBucket = today.toEpochDay()
        assertEquals(SectionTitle.Today, sectionTitle(todayBucket, SectionGrain.Day, today))
        assertEquals(SectionTitle.Yesterday, sectionTitle(todayBucket - 1, SectionGrain.Day, today))
        assertEquals(SectionTitle.Day(2026, 11, 1), sectionTitle(todayBucket - 16, SectionGrain.Day, today))
        val month = today.year * 12L + (today.monthValue - 1)
        assertEquals(SectionTitle.Month(2026, 11), sectionTitle(month, SectionGrain.Month, today))
    }

    @Test
    fun squareHeadersPushTheNextSectionDown() {
        val spans = listOf(SectionSpan(1L, 0, 3), SectionSpan(2L, 3, 4))
        val geometry = layoutSquareSections(spans, columns = 3, cellPx = 100f, gapPx = 3f, headerPx = 48f)
        assertEquals(0f, geometry.headerTops[0], 0f)
        assertEquals(51f, geometry.cellRects[0].top, 0f)
        assertEquals(103f, geometry.cellRects[1].left, 0f)
        assertEquals(154f, geometry.headerTops[1], 0f)
        assertEquals(205f, geometry.cellRects[3].top, 0f)
        assertEquals(5, geometry.mediaSlot[3])
        assertTrue(geometry.slots[0] is GridSlot.Header)
        assertTrue(geometry.slots[1] is GridSlot.Cell)
    }

    @Test
    fun masonryLayoutAlternatesShortestColumnAndPushesHeadersDown() {
        val spans = listOf(SectionSpan(1L, 0, 3), SectionSpan(2L, 3, 4))
        // 2 columns, viewport width 206, gap 6 -> colWidth = (206 - 6) / 2 = 100
        // Item 0: aspect 1.0 -> height 100 -> placed in lane 0 (top 54, bottom 154)
        // Item 1: aspect 2.0 -> height 50 -> placed in lane 1 (top 54, bottom 104)
        // Item 2: aspect 1.0 -> height 100 -> minH is lane 1 (104) -> placed in lane 1 (top 110, bottom 210)
        // Header 1: maxCol is max(154, 210) = 210 -> headerTop = 210 + 6 = 216
        val aspects = listOf(1.0f, 2.0f, 1.0f, 1.0f)
        val geometry = layoutMasonrySections(
            spans = spans,
            aspects = aspects,
            columns = 2,
            viewportWidthPx = 206f,
            gapPx = 6f,
            headerPx = 48f,
        )
        assertEquals(0f, geometry.headerTops[0], 0f)
        assertEquals(54f, geometry.cellRects[0].top, 0f)
        assertEquals(0f, geometry.cellRects[0].left, 0f)
        assertEquals(100f, geometry.cellRects[0].height, 0f)

        assertEquals(54f, geometry.cellRects[1].top, 0f)
        assertEquals(106f, geometry.cellRects[1].left, 0f)
        assertEquals(50f, geometry.cellRects[1].height, 0f)

        // Item 2 placed in lane 1 at 104 + 6 = 110
        assertEquals(110f, geometry.cellRects[2].top, 0f)
        assertEquals(106f, geometry.cellRects[2].left, 0f)

        // Header 1 placed at max(154, 210) + 6 = 216
        assertEquals(216f, geometry.headerTops[1], 0f)
        // Item 3 placed after header at 216 + 48 + 6 = 270
        assertEquals(270f, geometry.cellRects[3].top, 0f)
        assertEquals(5, geometry.mediaSlot[3])
    }

    @Test
    fun pillHidesNearItsHeaderAndWhileSelecting() {
        val tops = listOf(0f, 200f, 500f)
        assertEquals(0, activeSectionIndex(tops, scrollY = 0f))
        assertEquals(0, activeSectionIndex(tops, scrollY = 199f))
        assertEquals(1, activeSectionIndex(tops, scrollY = 200f))
        assertFalse(datePillVisible(headerViewportY = 0f, thresholdPx = 150f, selectionActive = false))
        assertFalse(datePillVisible(headerViewportY = -149f, thresholdPx = 150f, selectionActive = false))
        assertTrue(datePillVisible(headerViewportY = -150f, thresholdPx = 150f, selectionActive = false))
        assertFalse(datePillVisible(headerViewportY = -400f, thresholdPx = 150f, selectionActive = true))
    }

    @Test
    fun scrubberMapsTheThumbOntoTheItemRange() {
        val travel = scrubberTravelPx(trackPx = 800f, thumbPx = 69f, bottomInsetPx = 14f)
        assertEquals(745f, travel, 0f)
        assertEquals(0f, scrubberFraction(fingerY = 34.5f, stickyTop = 0f, thumbPx = 69f, travelPx = travel), 1e-3f)
        assertEquals(1f, scrubberFraction(fingerY = 10_000f, stickyTop = 0f, thumbPx = 69f, travelPx = travel), 0f)
        assertEquals(0, scrubberIndex(0f, count = 5))
        assertEquals(4, scrubberIndex(1f, count = 5))
        assertEquals(2, scrubberIndex(0.5f, count = 5))
        assertEquals(0.25f, scrollFraction(scrollY = 100f, contentHeight = 800f, viewportHeight = 400f), 0f)
        assertTrue(scrubberIgnoresMove(0.5f, slopPx = 1f))
        assertFalse(scrubberIgnoresMove(1f, slopPx = 1f))
        assertNull(cellAt(emptyList(), 0f, 0f))
    }

    @Test
    fun scrubberUsesTheFullIndexNotOnlyTheLoadedPage() {
        assertEquals(99, scrubMediaIndex(fraction = 1f, loadedCount = 12, indexedCount = 100))
        assertEquals(0, scrubMediaIndex(fraction = 0f, loadedCount = 12, indexedCount = 100))
        assertEquals(50, scrubMediaIndex(fraction = 0.5f, loadedCount = 12, indexedCount = 100))
        assertEquals(4, scrubMediaIndex(fraction = 1f, loadedCount = 5, indexedCount = 0))
    }

    @Test
    fun rowHitUsesTheCellInsideTheRowNotTheContentScroll() {
        val rects = listOf(
            GridRect(0f, 400f, 100f, 80f),
            GridRect(104f, 400f, 90f, 80f),
        )
        assertEquals(0, rowMediaAt(rects, 0..1, localX = 10f, localY = 40f))
        assertEquals(1, rowMediaAt(rects, 0..1, localX = 150f, localY = 10f))
        assertNull(rowMediaAt(rects, 0..1, localX = 150f, localY = 90f))
        assertNull(rowMediaAt(rects, 0..1, localX = 102f, localY = 10f))
    }

    @Test
    fun comfortableSectionsMapRowsAndMediaSlots() {
        val spans = listOf(SectionSpan(1L, 0, 4))
        val aspects = listOf(1.5f, 1.2f, 0.8f, 1.0f)
        val geometry = layoutComfortableSections(
            spans = spans,
            aspects = aspects,
            widthPx = 1080,
            gapPx = 6,
            headerPx = 48f,
            targetRowPx = 400,
            minRowPx = 250,
            maxRowPx = 600,
            minHorizontalGapPx = 6,
        )
        assertFalse(geometry.slots.isEmpty())
        assertTrue(geometry.slots[0] is GridSlot.Header)
        assertTrue(geometry.slots[1] is GridSlot.Row)
        assertEquals(4, geometry.mediaSlot.size)
        // All 4 media items have assigned row slot indices >= 1
        for (i in 0 until 4) {
            assertTrue(geometry.mediaSlot[i] >= 1)
        }
    }

    @Test
    fun multiColumnGeometriesHaveIndependentMediaSlots() {
        val spans = listOf(SectionSpan(1L, 0, 10))
        val geo5 = layoutSquareSections(spans, columns = 5, cellPx = 100f, gapPx = 2f, headerPx = 40f)
        val geo3 = layoutSquareSections(spans, columns = 3, cellPx = 150f, gapPx = 4f, headerPx = 40f)
        val geo2 = layoutSquareSections(spans, columns = 2, cellPx = 200f, gapPx = 6f, headerPx = 40f)

        assertEquals(11, geo5.slots.size) // 1 header + 10 cells
        assertEquals(11, geo3.slots.size)
        assertEquals(11, geo2.slots.size)

        // media index 5:
        assertEquals(6, geo5.mediaSlot[5])
        assertEquals(6, geo3.mediaSlot[5])
        assertEquals(6, geo2.mediaSlot[5])
    }

    @Test
    fun sectionSelectionIdsRequireAProvablyCompleteSnapshot() {
        val holes = listOf<Long?>(1L, null, null, 4L, 5L)
        assertEquals(
            emptyList<Long>(),
            sectionSelectionIds(0, 4, pageCount = 5, listComplete = false) { holes[it] },
        )
        assertEquals(emptyList<Long>(), sectionSelectionIds(2, 2, pageCount = 5, listComplete = true) { holes[it] })
        val loaded = listOf<Long?>(1L, 2L, 3L, 4L, 5L)
        assertEquals(
            listOf(1L, 2L),
            sectionSelectionIds(0, 2, pageCount = 5, listComplete = false) { loaded[it] },
        )
        assertEquals(
            emptyList<Long>(),
            sectionSelectionIds(0, 5, pageCount = 5, listComplete = false) { loaded[it] },
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L, 5L),
            sectionSelectionIds(0, 5, pageCount = 5, listComplete = true) { loaded[it] },
        )
    }

    @Test
    fun verifiedSpanIdsDropAListThatIsNoLongerTheTappedSequence() {
        val times = longArrayOf(5L, 5L, 4L)
        val ids = longArrayOf(1L, 2L, 3L)
        assertEquals(
            listOf(2L, 3L),
            verifiedSpanIds(1, 3, pageCountAtTap = 3, generationAtTap = 4L, generationNow = 4L, times, ids, times),
        )
        assertEquals(
            emptyList<Long>(),
            verifiedSpanIds(1, 3, pageCountAtTap = 3, generationAtTap = 4L, generationNow = 5L, times, ids, times),
        )
        assertEquals(
            emptyList<Long>(),
            verifiedSpanIds(0, 2, pageCountAtTap = 3, generationAtTap = 4L, generationNow = 4L, times, longArrayOf(1L, 2L), longArrayOf(5L, 5L)),
        )
        val shiftedTimes = longArrayOf(9L, 5L, 4L)
        assertEquals(
            emptyList<Long>(),
            verifiedSpanIds(0, 2, pageCountAtTap = 3, generationAtTap = 4L, generationNow = 4L, times, ids, shiftedTimes),
        )
        assertEquals(
            emptyList<Long>(),
            verifiedSpanIds(0, 4, pageCountAtTap = 3, generationAtTap = 4L, generationNow = 4L, times, ids, times),
        )
    }

    @Test
    fun verifiedLoadedSpanIdsRequireTheTappedPageAndTheSameBounds() {
        val ids = longArrayOf(10L, 11L, 12L, 13L)
        val times = longArrayOf(1L, 1L, 2L, 2L)
        val snapshot = listOf<Long?>(10L, 11L, 12L, 13L)
        assertEquals(
            listOf(10L, 11L),
            verifiedLoadedSpanIds(0, 2, 4, 7L, 7L, { snapshot[it] }, ids, times) { it },
        )
        assertEquals(
            emptyList<Long>(),
            verifiedLoadedSpanIds(0, 2, 4, 7L, 8L, { snapshot[it] }, ids, times) { it },
        )
        assertEquals(
            emptyList<Long>(),
            verifiedLoadedSpanIds(0, 2, 2, 7L, 7L, { listOf<Long?>(10L, 11L)[it] }, ids, times) { it },
        )
        val shifted = listOf<Long?>(10L, 99L, 12L, 13L)
        assertEquals(
            emptyList<Long>(),
            verifiedLoadedSpanIds(0, 2, 4, 7L, 7L, { shifted[it] }, ids, times) { it },
        )
        val holes = listOf<Long?>(10L, null, 12L, 13L)
        assertEquals(
            listOf(12L, 13L),
            verifiedLoadedSpanIds(2, 4, 4, 7L, 7L, { holes[it] }, ids, times) { it },
        )
        assertEquals(
            emptyList<Long>(),
            verifiedLoadedSpanIds(0, 3, 4, 7L, 7L, { snapshot[it] }, ids, times) { it },
        )
        assertEquals(
            emptyList<Long>(),
            verifiedLoadedSpanIds(1, 3, 4, 7L, 7L, { snapshot[it] }, ids, times) { it },
        )
    }

    @Test
    fun sectionSpansFromTimesMatchesSectionSpansAndHandlesEmpty() {
        assertEquals(emptyList<SectionSpan>(), sectionSpansFromTimes(LongArray(0), SectionGrain.Day, utc))

        val day1 = LocalDate.of(2026, 11, 15).atStartOfDay(utc).toInstant().toEpochMilli()
        val day2 = LocalDate.of(2026, 11, 16).atStartOfDay(utc).toInstant().toEpochMilli()
        val times = longArrayOf(day2 + 1000, day2 + 500, day1 + 200, day1 + 100, day1)
        val directSpans = sectionSpansFromTimes(times, SectionGrain.Day, utc)
        val bucketSpans = sectionSpans(times.map { timeBucket(it, SectionGrain.Day, utc) })

        assertEquals(bucketSpans, directSpans)
        assertEquals(2, directSpans.size)
        assertEquals(0, directSpans[0].start)
        assertEquals(2, directSpans[0].endExclusive)
        assertEquals(2, directSpans[1].start)
        assertEquals(5, directSpans[1].endExclusive)
    }

    @Test
    fun comfortableSectionsGeneratesCorrectPlacementsAndRowSlots() {
        val spans = listOf(SectionSpan(1L, 0, 8))
        val aspects = listOf(1f, 1.5f, 0.8f, 1.2f, 1.1f, 1.3f, 0.9f, 1f)
        val geo = layoutComfortableSections(
            spans = spans,
            aspects = aspects,
            widthPx = 800,
            gapPx = 4,
            headerPx = 40f,
            targetRowPx = 200,
            minRowPx = 150,
            maxRowPx = 260,
        )

        assertEquals(8, geo.cellRects.size)
        for (i in 0 until 8) {
            val rect = geo.cellRects[i]
            assertTrue(rect.width > 0f)
            assertTrue(rect.height > 0f)
            assertTrue(geo.mediaSlot[i] >= 1)
        }
        assertTrue(geo.headerTops[0] == 0f)
    }

    @Test
    fun albumGridGeometriesDispatchesCorrectModeGeometries() {
        val spans = listOf(SectionSpan(1L, 0, 4))
        val compact = layoutSquareSections(spans, columns = 5, cellPx = 100f, gapPx = 2f, headerPx = 40f)
        val comfortable = layoutSquareSections(spans, columns = 3, cellPx = 150f, gapPx = 4f, headerPx = 40f)
        val zoomedIn = layoutSquareSections(spans, columns = 2, cellPx = 200f, gapPx = 6f, headerPx = 40f)

        val geoms = AlbumGridGeometries(
            compact = compact,
            comfortable = comfortable,
            zoomedIn = zoomedIn,
            zoomedInMode = GalleryLayoutMode.MASONRY_GRID,
        )

        assertEquals(compact, geoms.geometryFor(GalleryLayoutMode.COMPACT_GRID))
        assertEquals(comfortable, geoms.geometryFor(GalleryLayoutMode.COMFORTABLE_GRID))
        assertEquals(zoomedIn, geoms.geometryFor(GalleryLayoutMode.MASONRY_GRID))
        assertEquals(zoomedIn, geoms.geometryFor(GalleryLayoutMode.RIVER_GRID))
        assertEquals(SectionGeometry.Empty, AlbumGridGeometries.Empty.geometryFor(GalleryLayoutMode.COMFORTABLE_GRID))
    }

    @Test
    fun sectionSpansPreserveOwnGrainSoMonthBucketsNeverFormatAsFutureEpochDays() {
        val dec11 = LocalDate.of(2026, 12, 11)
        val decMillis = dec11.atStartOfDay(utc).toInstant().toEpochMilli()
        val times = longArrayOf(decMillis)

        val monthSpans = sectionSpansFromTimes(times, SectionGrain.Month, utc)
        val daySpans = sectionSpansFromTimes(times, SectionGrain.Day, utc)

        assertEquals(SectionGrain.Month, monthSpans.single().grain)
        assertEquals(SectionGrain.Day, daySpans.single().grain)
        assertEquals(
            SectionTitle.Month(2026, 12),
            sectionTitle(monthSpans.single().bucket!!, monthSpans.single().grain, dec11),
        )
        assertEquals(
            SectionTitle.Today,
            sectionTitle(daySpans.single().bucket!!, daySpans.single().grain, dec11),
        )
        val bucketedMonth = sectionSpans(listOf(timeBucket(decMillis, SectionGrain.Month, utc)), SectionGrain.Month)
        assertEquals(SectionGrain.Month, bucketedMonth.single().grain)
    }
}
