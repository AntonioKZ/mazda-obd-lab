package com.mazdaobdlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicatorHelpTest {
    @Test fun everySportConsumptionChartAndAccelerationIndicatorHasDetailedHelp() {
        val ids = IndicatorHelpCatalog.sportIds + IndicatorHelpCatalog.consumptionIds +
            IndicatorHelpCatalog.chartSeriesIds.values + IndicatorHelpCatalog.accelerationIds +
            listOf("chart_panel", "chart_model")
        assertEquals(55, ids.toSet().size) // shared indicators reuse one explanation across tabs
        ids.toSet().forEach { id ->
            val help = IndicatorHelpCatalog.require(id)
            assertTrue(id, help.title.isNotBlank())
            assertTrue(id, help.unit.isNotBlank())
            assertTrue(id, help.source.length >= 12)
            assertTrue(id, help.measures.length >= 25)
            assertTrue(id, help.practical.length >= 25)
            assertTrue(id, help.typical.length >= 25)
            assertTrue(id, help.warning.length >= 25)
        }
    }

    @Test fun inventoryCountsMatchVisiblePanels() {
        assertEquals(18, IndicatorHelpCatalog.sportIds.size)
        assertEquals(20, IndicatorHelpCatalog.consumptionIds.size)
        assertEquals(19, IndicatorHelpCatalog.chartSeriesIds.size)
        assertEquals(30, IndicatorHelpCatalog.accelerationIds.size)
        assertTrue(IndicatorHelpCatalog.all.size >= 55)
    }

    @Test fun estimatesAndVisualBandsAreDeclaredNotDiagnoses() {
        listOf("gear", "power", "wheel_power", "torque", "instant_consumption",
            "range", "average_consumption", "dpf_trigger", "dpf_pm").forEach { id ->
            val text = IndicatorHelpCatalog.require(id).let {
                "${it.source} ${it.typical} ${it.warning}".lowercase()
            }
            assertTrue(id, listOf("stim", "indicativ", "modello", "non è", "non sono")
                .any { it in text })
        }
        assertTrue(IndicatorHelpCatalog.require("power").warning.contains("banco"))
        assertTrue(IndicatorHelpCatalog.require("accel_safety").warning.contains("strada pubblica"))
        assertTrue(IndicatorHelpCatalog.require("accel_time").warning.contains("GPS"))
        assertTrue(IndicatorHelpCatalog.require("accel_curve_power_rpm").warning.contains("banco"))
        assertTrue(IndicatorHelpCatalog.require("gear").warning.contains("letta da 01A4"))
    }

    @Test fun chartLegendsFitHonorPortraitLandscapeAndLargeFont() {
        // Conservative fullscreen content: portrait panel ~336x164dp,
        // landscape panel ~250x217dp after minimal bar/padding.
        listOf(
            Triple(336f, 164f, 1f), Triple(250f, 217f, 1f),
            Triple(336f, 164f, 1.5f), Triple(250f, 217f, 1.5f),
            Triple(336f, 164f, 2f), Triple(250f, 217f, 2f)
        ).forEach { (width, height, fontScale) ->
            listOf(3, 4).forEach { count ->
                val layout = chartLegendLayout(width, height, count, fontScale)
                assertEquals(2, layout.columns)
                assertEquals((count + 1) / 2, layout.rows)
                assertTrue(layout.fits(width, height))
                assertTrue(layout.cellWidthDp >= 110f)
                assertTrue(layout.legendHeightDp <= 66f)
            }
        }
    }

    @Test fun legendStatsAreCompactAndComplete() {
        assertEquals("↓1 μ2 ↑3", chartLegendStatsText(1.0, 2.0, 3.0, 0, true))
        assertEquals("min 1.0 · media 2.0 · max 3.0",
            chartLegendStatsText(1.0, 2.0, 3.0, 1, false))
        assertEquals("↓— μ— ↑—", chartLegendStatsText(null, null, null, 0, true))
    }
}
