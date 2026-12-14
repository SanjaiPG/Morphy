package com.example.morphy

import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.render.GridRevealRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RendererLogicTest {

    @Test
    fun clusterThresholds_coverAllCellsDeterministicallyWithinOpenUnitInterval() {
        val t1 = GridRevealRenderer.buildClusterThresholds(rows = 10, cols = 10, seed = 42L)
        val t2 = GridRevealRenderer.buildClusterThresholds(rows = 10, cols = 10, seed = 42L)

        val unique = mutableSetOf<Float>()
        for (r in 0 until 10) {
            for (c in 0 until 10) {
                assertEquals(t1[r][c], t2[r][c], 0f)
                assertTrue("Threshold must be > 0f", t1[r][c] > 0f)
                assertTrue("Threshold must be < 1f", t1[r][c] < 1f)
                unique.add(t1[r][c])
            }
        }
        assertEquals(100, unique.size)
    }

    @Test
    fun refreshIntervals_haveValidContinuousLoopTimings() {
        for (pace in RefreshInterval.entries) {
            assertTrue("flipIntervalMs must be positive", pace.flipIntervalMs > 0)
            assertTrue("transitionFrames must be positive", pace.transitionFrames > 0)
            assertTrue("cycle matches the displayed pace", kotlin.math.abs(pace.flipIntervalMs * pace.transitionFrames - pace.shortLabel.removeSuffix("s").toInt() * 1000) < 20)
            assertTrue("batch rotation minutes >= 15", pace.minutes >= 15L)
        }
        assertEquals(RefreshInterval.BALANCED, WidgetConfig(widgetId = 1).interval)
    }
}
