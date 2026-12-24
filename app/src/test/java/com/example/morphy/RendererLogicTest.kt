package com.example.morphy

import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.RotationInterval
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.render.FrameRenderer
import com.example.morphy.ui.moved
import com.example.morphy.ui.surpriseLook
import com.example.morphy.widget.WidgetBudget
import com.example.morphy.widget.WidgetUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RendererLogicTest {

    @Test
    fun rotationIntervals_respectWorkManagerMinimum() {
        assertTrue(RotationInterval.entries.all { it.minutes >= 15L })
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
            val before = WidgetConfig(widgetId = 1, effect = TransitionEffect.FLIP)
            val edit = surpriseLook(before)
            val after = edit(before)
            assertEquals("Shown and saved looks must match", after, edit(before))
            assertNotEquals(before.effect, after.effect)
            assertTrue(after.isAnimated)
        }
    }

    @Test
    fun widgetBudget_staysWithinWhatAndroidAccepts() {
        val phone = WidgetBudget.bytes(1080, 2340)
        for ((w, h) in listOf(200 to 200, 500 to 550, 1000 to 1000, 1080 to 2000, 3000 to 400)) {
            for (spare in 0..1) {
                val batch = WidgetBudget.plan(w, h, available = 500, maxPhotos = 8, budget = phone, spare = spare)
                val used = batch.width.toLong() * batch.height * 4 * (batch.count + spare)
                assertTrue("$w x $h uses $used of $phone", used <= phone)
                assertTrue(batch.count in 4..8)
            }
        }
    }

    @Test
    fun widgetBudget_keepsTypicalWidgetsAtFullResolution() {
        val phone = WidgetBudget.bytes(1080, 2340)
        val small = WidgetBudget.plan(500, 550, available = 500, maxPhotos = 8, budget = phone)
        assertEquals(500 to 550, small.width to small.height)
        val still = WidgetBudget.plan(1000, 1000, available = 1, maxPhotos = 8, budget = phone)
        assertEquals(1000 to 1000, still.width to still.height)
        val large = WidgetBudget.plan(1000, 1000, available = 500, maxPhotos = 8, budget = phone)
        assertTrue("was ${large.width}", large.width >= 750)
    }

    @Test
    fun loopOrder_playsTheRequestedChangeFirst() {
        assertEquals(listOf(3, 4, 5, 6), WidgetUpdater.loopOrder(start = 4, from = 3, size = 100, count = 4))
        assertEquals(listOf(3, 2, 4, 5), WidgetUpdater.loopOrder(start = 2, from = 3, size = 100, count = 4))
        assertEquals(listOf(99, 0, 1, 2), WidgetUpdater.loopOrder(start = 0, from = 99, size = 100, count = 4))
        assertEquals(listOf(1, 0), WidgetUpdater.loopOrder(start = 0, from = 1, size = 2, count = 2))
        assertEquals(listOf(7, 8, 9), WidgetUpdater.loopOrder(start = 7, from = null, size = 10, count = 3))
    }
}
