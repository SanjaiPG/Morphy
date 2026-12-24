package com.example.morphy.render

import kotlin.math.PI
import kotlin.math.cos

/**
 * Maps a position within a photo cycle to transition progress. The studio preview and the widget
 * share it, so what is previewed is what lands on the home screen.
 */
object MotionTimeline {
    /** Share of each cycle that rests on the photo before it starts to change. */
    const val HOLD_FRACTION = 0.34f

    fun progressAt(cycleFraction: Float): Float {
        val moving = ((cycleFraction - HOLD_FRACTION) / (1f - HOLD_FRACTION)).coerceIn(0f, 1f)
        return (0.5f - 0.5f * cos(moving * PI).toFloat()).coerceIn(0f, 1f)
    }
}
