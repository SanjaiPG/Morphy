package com.example.morphy.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.withSave
import com.example.morphy.domain.model.TransitionEffect

interface TransitionRenderer {
    /** Draws the moment [progress] (0 = only [photoA], 1 = only [photoB]) into a [width] x [height] area at the origin. */
    fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float, width: Int, height: Int)
}

object TransitionRendererFactory {
    fun create(
        effect: TransitionEffect,
        seed: Long = 42L
    ): TransitionRenderer = when (effect) {
        TransitionEffect.PHOTO -> StillRenderer()
        TransitionEffect.DISSOLVE -> DissolveRenderer()
        TransitionEffect.GRID_REVEAL -> GridRevealRenderer(seed = seed)
        TransitionEffect.JIGSAW_DUOTONE -> JigsawDuotoneRenderer(seed = seed)
        TransitionEffect.NESTED_ZOOM_BLUR -> NestedZoomBlurRenderer()
        TransitionEffect.IRIS -> IrisRenderer()
        TransitionEffect.BLINDS -> BlindsRenderer()
    }

    /** Whether the effect looks different per seed; the others can keep one renderer throughout. */
    fun usesSeed(effect: TransitionEffect): Boolean =
        effect == TransitionEffect.GRID_REVEAL || effect == TransitionEffect.JIGSAW_DUOTONE
}

internal fun photoPaint() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

internal fun Canvas.drawPhoto(bitmap: Bitmap, width: Int, height: Int, paint: Paint) {
    if (bitmap.width == width && bitmap.height == height) {
        drawBitmap(bitmap, 0f, 0f, paint)
    } else {
        withSave {
            scale(
                width.toFloat() / bitmap.width.coerceAtLeast(1),
                height.toFloat() / bitmap.height.coerceAtLeast(1)
            )
            drawBitmap(bitmap, 0f, 0f, paint)
        }
    }
}

/**
 * Lets shapes be filled with a photo directly. Filling a shape is far cheaper on the GPU than
 * clipping to it and drawing the whole photo again for every piece.
 */
internal class PhotoFill {
    val paint = photoPaint()
    private val matrix = Matrix()
    private var bitmap: Bitmap? = null
    private var width = 0
    private var height = 0

    fun use(photo: Bitmap, width: Int, height: Int): Paint {
        if (bitmap !== photo || this.width != width || this.height != height) {
            matrix.setScale(
                width.toFloat() / photo.width.coerceAtLeast(1),
                height.toFloat() / photo.height.coerceAtLeast(1)
            )
            paint.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(matrix)
            }
            bitmap = photo
            this.width = width
            this.height = height
        }
        return paint
    }
}

/** How far a piece that starts at [threshold] has settled, when every piece takes [span] of the transition. */
internal fun settle(progress: Float, threshold: Float, span: Float): Float =
    ((progress - threshold * (1f - span)) / span).coerceIn(0f, 1f)
