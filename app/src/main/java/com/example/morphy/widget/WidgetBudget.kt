package com.example.morphy.widget

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** How many photos a widget update carries, and at what size. */
data class PhotoBatch(val count: Int, val width: Int, val height: Int)

/**
 * Android rejects an update whose bitmaps exceed 1.5 screens of memory. This spends most of that
 * on sharpness first, then on more photos per loop.
 */
object WidgetBudget {
    private const val SAFE_SHARE = 0.8f
    private const val MAX_SIDE = 1080
    private const val MIN_PHOTOS = 4

    fun bytes(screenWidth: Int, screenHeight: Int): Long =
        (screenWidth.toLong() * screenHeight * 4 * 1.5 * SAFE_SHARE).toLong()

    /**
     * [spare] photos are sent on top of the loop itself, such as the backing of piece effects.
     * [photoCost] is the memory each photo of the loop takes, relative to its own size.
     */
    fun plan(
        width: Int,
        height: Int,
        available: Int,
        maxPhotos: Int,
        budget: Long,
        spare: Int = 0,
        photoCost: Float = 1f
    ): PhotoBatch {
        val cap = min(1f, MAX_SIDE / max(width, height).toFloat())
        var w = (width * cap).toInt().coerceAtLeast(1)
        var h = (height * cap).toInt().coerceAtLeast(1)
        val wanted = min(available, maxPhotos)
        val least = min(wanted, MIN_PHOTOS)
        val size = w.toLong() * h * 4
        val affordable = ((budget / size.toFloat() - spare) / photoCost).toInt()
        if (affordable >= least) return PhotoBatch(min(wanted, affordable), w, h)

        val shrink = sqrt(budget / (size * (least * photoCost + spare)))
        w = (w * shrink).toInt().coerceAtLeast(1)
        h = (h * shrink).toInt().coerceAtLeast(1)
        return PhotoBatch(least, w, h)
    }
}
