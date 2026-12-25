package com.example.morphy

import com.example.morphy.data.WidgetConfigCodec
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.RotationInterval
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetConfigCodecTest {

    private val chosenPhotos = WidgetConfig(
        widgetId = 12,
        photoUris = listOf("content://a/1", "content://a/2"),
        albumName = "Trip \"2026\" \u2600",
        currentIndex = 1,
        shufflePhotos = true,
        effect = TransitionEffect.TIDE,
        frameStyle = FrameStyle.PRINT,
        photoFilter = PhotoFilter.COOL,
        interval = RefreshInterval.RELAXED,
        rotation = RotationInterval.DAILY
    )

    @Test
    fun chosenPhotos_surviveSaving() {
        assertEquals(chosenPhotos, WidgetConfigCodec.decode(WidgetConfigCodec.encode(chosenPhotos), 12))
    }

    @Test
    fun everyEffect_survivesSaving() {
        for (effect in TransitionEffect.entries) {
            val config = chosenPhotos.copy(effect = effect)
            assertEquals(config, WidgetConfigCodec.decode(WidgetConfigCodec.encode(config), 12))
        }
    }

    @Test
    fun album_keepsItsIdButNotItsPhotos() {
        val album = chosenPhotos.copy(bucketId = -123_456_789_012L)
        val restored = WidgetConfigCodec.decode(WidgetConfigCodec.encode(album), 12)
        assertEquals(album.copy(photoUris = emptyList()), restored)
    }

    @Test
    fun removedEffect_becomesDissolve() {
        val old = """{"widgetId":3,"effect":"JIGSAW","photoUris":["content://a/1"]}"""
        val restored = WidgetConfigCodec.decode(old, 3)
        assertEquals(TransitionEffect.DISSOLVE, restored?.effect)
        assertEquals(listOf("content://a/1"), restored?.photoUris)
    }

    @Test
    fun missingValues_useDefaults() {
        val expected = WidgetConfig(widgetId = 9, effect = TransitionEffect.DISSOLVE)
        assertEquals(expected, WidgetConfigCodec.decode("{}", 9))
    }

    @Test
    fun damagedText_isIgnored() {
        assertNull(WidgetConfigCodec.decode("not json", 1))
        assertNull(WidgetConfigCodec.decode("", 1))
    }
}
