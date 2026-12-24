package com.example.morphy.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.withSave
import com.example.morphy.domain.model.FrameStyle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal fun photoPaint() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

internal fun Canvas.drawPhoto(bitmap: Bitmap, width: Int, height: Int, paint: Paint) {
    withSave {
        scale(width / bitmap.width.toFloat(), height / bitmap.height.toFloat())
        drawBitmap(bitmap, 0f, 0f, paint)
    }
}

/** Where the photo sits inside a framed widget, in pixels. */
data class PhotoWindow(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * Draws the frame around a photo.
 */
class FrameRenderer(private val style: FrameStyle) {

    private val clipPath = Path()
    private val clipRect = RectF()
    private var clipWindow: PhotoWindow? = null

    private val hairline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        color = 0x2EFFFFFF
    }
    private val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFDFCFA.toInt() }

    fun draw(canvas: Canvas, width: Int, height: Int, content: (Canvas, Int, Int) -> Unit) {
        val window = windowFor(style, width, height)
        if (style == FrameStyle.FULL_BLEED) {
            content(canvas, window.width, window.height)
            return
        }
        if (style == FrameStyle.PRINT) {
            val radius = min(width, height) * 0.035f
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paper)
        }
        ensureClip(window)
        canvas.withSave {
            translate(window.left.toFloat(), window.top.toFloat())
            clipPath(clipPath)
            content(this, window.width, window.height)
        }
        if (style == FrameStyle.ROUNDED_SQUIRCLE) {
            val stroke = max(2f, min(width, height) * 0.008f)
            val radius = cornerRadius(window) - stroke / 2f
            hairline.strokeWidth = stroke
            canvas.drawRoundRect(
                stroke / 2f, stroke / 2f, width - stroke / 2f, height - stroke / 2f,
                radius, radius, hairline
            )
        }
    }

    private fun ensureClip(window: PhotoWindow) {
        if (clipWindow == window) return
        clipWindow = window
        clipPath.reset()
        clipRect.set(0f, 0f, window.width.toFloat(), window.height.toFloat())
        val radius = cornerRadius(window)
        clipPath.addRoundRect(clipRect, radius, radius, Path.Direction.CW)
    }

    private fun cornerRadius(window: PhotoWindow): Float {
        val side = min(window.width, window.height).toFloat()
        return when (style) {
            FrameStyle.FULL_BLEED -> 0f
            FrameStyle.ROUNDED_SQUIRCLE -> side * 0.14f
            FrameStyle.CIRCLE -> side / 2f
            FrameStyle.PRINT -> side * 0.012f
        }
    }

    companion object {
        fun windowFor(style: FrameStyle, width: Int, height: Int): PhotoWindow = when (style) {
            FrameStyle.FULL_BLEED, FrameStyle.ROUNDED_SQUIRCLE -> PhotoWindow(0, 0, width, height)

            FrameStyle.CIRCLE -> {
                val side = min(width, height)
                PhotoWindow((width - side) / 2, (height - side) / 2, side, side)
            }

            FrameStyle.PRINT -> {
                // An instant-print border: even on three sides, deeper along the bottom.
                val side = min(width, height)
                val edge = (side * 0.055f).roundToInt()
                val foot = (side * 0.17f).roundToInt()
                PhotoWindow(
                    edge, edge,
                    (width - edge * 2).coerceAtLeast(1),
                    (height - edge - foot).coerceAtLeast(1)
                )
            }
        }
    }
}
