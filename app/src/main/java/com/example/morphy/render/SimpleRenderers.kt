package com.example.morphy.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

internal class StillRenderer : TransitionRenderer {
    private val paint = photoPaint()

    override fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float, width: Int, height: Int) {
        canvas.drawPhoto(photoA, width, height, paint)
    }
}

internal class DissolveRenderer : TransitionRenderer {
    private val paint = photoPaint()

    override fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float, width: Int, height: Int) {
        paint.alpha = 255
        if (progress < 1f) canvas.drawPhoto(photoA, width, height, paint)
        paint.alpha = (progress.coerceIn(0f, 1f) * 255).toInt()
        if (paint.alpha > 0) canvas.drawPhoto(photoB, width, height, paint)
    }
}

internal class IrisRenderer : TransitionRenderer {
    private val paint = photoPaint()
    private val fill = PhotoFill()
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFFFFFFF.toInt()
    }

    override fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float, width: Int, height: Int) {
        if (progress >= 1f) {
            canvas.drawPhoto(photoB, width, height, paint)
            return
        }
        canvas.drawPhoto(photoA, width, height, paint)
        if (progress <= 0f) return

        val cx = width / 2f
        val cy = height / 2f
        val radius = hypot(cx, cy) * progress
        canvas.drawCircle(cx, cy, radius, fill.use(photoB, width, height))
        ring.strokeWidth = min(width, height) * 0.007f
        ring.alpha = (sin(progress * PI) * 190).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, radius, ring)
    }
}

internal class BlindsRenderer(private val slats: Int = 8) : TransitionRenderer {
    private val paint = photoPaint()
    private val fill = PhotoFill()
    private val revealed = Path()

    override fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float, width: Int, height: Int) {
        if (progress >= 1f) {
            canvas.drawPhoto(photoB, width, height, paint)
            return
        }
        canvas.drawPhoto(photoA, width, height, paint)
        if (progress <= 0f) return

        revealed.reset()
        val slatWidth = width.toFloat() / slats
        for (i in 0 until slats) {
            val open = settle(progress, i.toFloat() / (slats - 1), span = 0.5f)
            if (open <= 0f) continue
            val left = i * slatWidth
            revealed.addRect(left, 0f, left + slatWidth * open, height.toFloat(), Path.Direction.CW)
        }
        canvas.drawPath(revealed, fill.use(photoB, width, height))
    }
}
