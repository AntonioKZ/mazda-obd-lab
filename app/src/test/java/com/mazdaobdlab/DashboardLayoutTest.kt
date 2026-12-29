package com.mazdaobdlab

import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardLayoutTest {
    @Test fun denseDashboardUsesThreePortraitAndFourLandscapeColumns() {
        assertEquals(3, dashboardColumns(360f, dense = true))
        assertEquals(4, dashboardColumns(800f, dense = true))
        assertEquals(2, dashboardColumns(360f, dense = false))
        assertEquals(3, dashboardColumns(800f, dense = false))
        assertEquals(2, dashboardColumns(360f, dense = true, fontScale = 1.3f))
    }
}

class FullscreenSportConsumptionLayoutTest {
    @org.junit.Test fun honorPortraitAndLandscapeFitWithoutScroll() {
        // Screenshot is 936x2048 px; use conservative 360x788dp portrait and 788x360dp landscape,
        // after the 36dp minimal bar and padding.
        val sportP = sportFullscreenLayout(348f, 740f)
        val sportL = sportFullscreenLayout(776f, 312f)
        val consP = consumptionFullscreenLayout(348f, 740f)
        val consL = consumptionFullscreenLayout(776f, 312f)
        org.junit.Assert.assertTrue(sportP.fitsHeight(740f))
        org.junit.Assert.assertTrue(sportL.fitsHeight(312f))
        org.junit.Assert.assertTrue(consP.fitsHeight(740f))
        org.junit.Assert.assertTrue(consL.fitsHeight(312f))
        org.junit.Assert.assertEquals(1f, sportP.rowWeights.sum(), 0.001f)
        org.junit.Assert.assertEquals(1f, consL.rowWeights.sum(), 0.001f)
    }
    @org.junit.Test fun largeSystemFontDegradesDetailsAndFonts() {
        val normal = sportFullscreenLayout(360f, 740f, 1f)
        val large = sportFullscreenLayout(360f, 740f, 1.5f)
        org.junit.Assert.assertTrue(normal.showDetails)
        org.junit.Assert.assertFalse(large.showDetails)
        org.junit.Assert.assertTrue(large.fontFactor < normal.fontFactor)
        org.junit.Assert.assertTrue(large.fitsHeight(740f))
    }
    @org.junit.Test fun gaugeDiameterNeverExceedsCell() {
        org.junit.Assert.assertTrue(gaugeDiameterDp(112f, 220f, 54f) <= 102f)
        org.junit.Assert.assertTrue(gaugeDiameterDp(150f, 170f, 54f) <= 116f)
        org.junit.Assert.assertEquals(36f, gaugeDiameterDp(30f, 50f, 54f), 0.01f)
    }
}
