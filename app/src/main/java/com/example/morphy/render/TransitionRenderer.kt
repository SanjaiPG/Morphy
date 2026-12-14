package com.example.morphy.render

import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.morphy.domain.model.TransitionEffect

interface TransitionRenderer {
    fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float)
}

object TransitionRendererFactory {
    fun create(
        effect: TransitionEffect,
        density: Float = 2.5f,
        seed: Long = 42L
    ): TransitionRenderer {
        return when (effect) {
            TransitionEffect.PHOTO -> object : TransitionRenderer {
                private val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                override fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float) {
                    val bounds = android.graphics.Rect(0, 0, canvas.width, canvas.height)
                    canvas.drawBitmap(photoA, null, bounds, paint)
                }
            }
            TransitionEffect.GRID_REVEAL -> GridRevealRenderer(
                rows = 10,
                cols = 10,
                density = density,
                seed = seed
            )

            TransitionEffect.NESTED_ZOOM_BLUR -> NestedZoomBlurRenderer()

            TransitionEffect.JIGSAW_DUOTONE -> JigsawDuotoneRenderer(
                rows = 6,
                cols = 6,
                density = density,
                seed = seed
            )
        }
    }
}
