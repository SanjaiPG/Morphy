package com.example.morphy

import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.RotationInterval
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.render.FrameRenderer
import com.example.morphy.render.GridRevealRenderer
import com.example.morphy.render.MotionTimeline
import com.example.morphy.render.settle
import com.example.morphy.ui.components.moved
import com.example.morphy.ui.surpriseLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    fun refreshIntervals_matchTheirLabels() {
        for (pace in RefreshInterval.entries) {
            assertEquals(pace.shortLabel.removeSuffix("s").toInt() * 1000, pace.cycleMs)
        }
    }

    @Test
    fun rotationIntervals_respectWorkManagerMinimum() {
        assertTrue(RotationInterval.entries.all { it.minutes >= 15L })
    }

    @Test
    fun timeline_holdsThenMovesForwardToTheEnd() {
        assertEquals(0f, MotionTimeline.progressAt(0f), 0f)
        assertEquals(0f, MotionTimeline.progressAt(MotionTimeline.HOLD_FRACTION), 0f)
        assertEquals(1f, MotionTimeline.progressAt(1f), 1e-4f)
        val samples = (0..100).map { MotionTimeline.progressAt(it / 100f) }
        assertEquals(samples.sorted(), samples)
    }

    @Test
    fun settle_everyPieceStartsUnplacedAndFinishesPlaced() {
        for (threshold in listOf(0.01f, 0.5f, 0.99f, 1f)) {
            assertEquals(0f, settle(0f, threshold, 0.14f), 0f)
            assertEquals(1f, settle(1f, threshold, 0.14f), 1e-4f)
        }
    }

    @Test
    fun frames_keepPhotoInsideWidget() {
        for (style in FrameStyle.entries) {
            for ((w, h) in listOf(400 to 400, 700 to 200, 200 to 700, 1 to 1)) {
                val window = FrameRenderer.windowFor(style, w, h)
                assertTrue("$style $w x $h", window.width >= 1 && window.height >= 1)
                assertTrue("$style $w x $h", window.left + window.width <= w && window.top + window.height <= h)
            }
        }
        val circle = FrameRenderer.windowFor(FrameStyle.CIRCLE, 700, 200)
        assertEquals(circle.width, circle.height)
    }

    @Test
    fun displayPhotos_fallsBackToSamplesOnlyWithoutAnAlbum() {
        assertEquals(WidgetConfig.SAMPLE_URIS, WidgetConfig(widgetId = 1).displayPhotos())
        assertTrue(WidgetConfig(widgetId = 1, bucketId = 7L).displayPhotos().isEmpty())
        val photos = (1..20).map { "content://$it" }
        val shuffled = WidgetConfig(widgetId = 1, photoUris = photos, shufflePhotos = true)
        assertEquals(photos.toSet(), shuffled.displayPhotos().toSet())
        assertEquals(shuffled.displayPhotos(), shuffled.displayPhotos())
    }

    @Test
    fun moved_swapsNeighbours() {
        assertEquals(listOf("b", "a", "c"), listOf("a", "b", "c").moved(1, -1))
        assertEquals(listOf("a", "c", "b"), listOf("a", "b", "c").moved(1, 1))
    }

    @Test
    fun surpriseLook_alwaysChangesToAnAnimatedEffect() {
        repeat(50) {
            val before = WidgetConfig(widgetId = 1, effect = TransitionEffect.IRIS)
            val edit = surpriseLook(before)
            val after = edit(before)
            assertEquals("Shown and saved looks must match", after, edit(before))
            assertNotEquals(before.effect, after.effect)
            assertTrue(after.isAnimated)
        }
    }
}
