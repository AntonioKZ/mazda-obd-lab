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
