package com.example.morphy.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * The current photo shrinks into the middle of the next one while a radial blur streaks past.
 * On screen everything is composited by the GPU; nothing is rasterised on the UI thread.
 */
class NestedZoomBlurRenderer : TransitionRenderer {

    private val stillPaint = photoPaint()
    private val outerPaint = photoPaint()
    private val insetPaint = photoPaint()
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFFFFFFF.toInt()
    }
    private val outerMatrix = Matrix()
    private val insetMatrix = Matrix()
    private val insetRect = RectF()
    private val insetPath = Path()

    private var gpuBlur: Any? = null

    override fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float, width: Int, height: Int) {
        val p = progress.coerceIn(0f, 1f)
        if (width <= 0 || height <= 0) return
        if (p <= 0f) {
            canvas.drawPhoto(photoA, width, height, stillPaint)
            return
        }
        if (p >= 1f) {
            canvas.drawPhoto(photoB, width, height, stillPaint)
            return
        }

        val t = steepSCurve(p)
        val cx = width * 0.52f
        val cy = height * 0.48f
        val blur = sin(p * PI).toFloat().coerceIn(0f, 1f)
        prepareScene(photoA, photoB, width.toFloat(), height.toFloat(), cx, cy, t)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
            val helper = gpuBlur as? GpuRadialBlur ?: GpuRadialBlur().also { gpuBlur = it }
            helper.draw(canvas, width, height, cx, cy, blur) { drawScene(it, photoA, photoB, 1f) }
            return
        }

        canvas.withSave {
            clipRect(0, 0, width, height)
            drawScene(this, photoA, photoB, 1f)
            for (i in 1..FALLBACK_PASSES) {
                val fraction = i.toFloat() / FALLBACK_PASSES
                val alpha = (1f - fraction) * 0.28f * blur
                if (alpha <= 0.01f) continue
                val zoom = 1f + 0.16f * blur * fraction
                withSave {
                    scale(zoom, zoom, cx, cy)
                    drawScene(this, photoA, photoB, alpha)
                }
            }
        }
    }

    private fun prepareScene(photoA: Bitmap, photoB: Bitmap, w: Float, h: Float, cx: Float, cy: Float, t: Float) {
        val outerScale = 3.2f - 2.2f * t
        outerMatrix.setScale(w / photoB.width.coerceAtLeast(1), h / photoB.height.coerceAtLeast(1))
        outerMatrix.postScale(outerScale, outerScale, cx, cy)

        val insetScale = 1f - 0.88f * t
        val centerX = w * 0.5f + (cx - w * 0.5f) * t
        val centerY = h * 0.5f + (cy - h * 0.5f) * t
        val halfW = w * insetScale * 0.5f
        val halfH = h * insetScale * 0.5f
        insetRect.set(centerX - halfW, centerY - halfH, centerX + halfW, centerY + halfH)
        val corner = cornerFor(t)
        insetPath.reset()
        insetPath.addRoundRect(insetRect, corner, corner, Path.Direction.CW)

        insetMatrix.setScale(w / photoA.width.coerceAtLeast(1), h / photoA.height.coerceAtLeast(1))
        insetMatrix.postTranslate(-w * 0.5f, -h * 0.5f)
        insetMatrix.postScale(insetScale, insetScale)
        insetMatrix.postTranslate(centerX, centerY)

        insetAlpha = 1f - ((t - 0.72f) / 0.28f).coerceIn(0f, 1f)
        insetCorner = corner
        borderAlpha = insetAlpha * 0.7f * sin(t * PI).toFloat()
        borderPaint.strokeWidth = (min(w, h) * 0.008f).coerceAtLeast(1.5f)
    }

    private var insetAlpha = 1f
    private var insetCorner = 0f
    private var borderAlpha = 0f

    private fun cornerFor(t: Float) = min(insetRect.width(), insetRect.height()) * 0.14f * t

    private fun drawScene(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, alpha: Float) {
        outerPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        canvas.drawBitmap(photoB, outerMatrix, outerPaint)
        if (insetAlpha <= 0.01f) return
        insetPaint.alpha = (insetAlpha * alpha * 255).toInt().coerceIn(0, 255)
        canvas.withSave {
            clipPath(insetPath)
            drawBitmap(photoA, insetMatrix, insetPaint)
        }
        borderPaint.alpha = (borderAlpha * alpha * 255).toInt().coerceIn(0, 255)
        if (borderPaint.alpha > 2) {
            canvas.drawRoundRect(insetRect, insetCorner, insetCorner, borderPaint)
        }
    }

    private fun steepSCurve(p: Float): Float {
        fun logistic(x: Float): Float = 1f / (1f + exp(-10f * (x - 0.5f)))
        val low = logistic(0f)
        return ((logistic(p) - low) / (logistic(1f) - low)).coerceIn(0f, 1f)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private class GpuRadialBlur {
        private val shader = RuntimeShader(RADIAL_BLUR_AGSL)
        private val node = RenderNode("morphy_zoom")

        fun draw(canvas: Canvas, width: Int, height: Int, cx: Float, cy: Float, strength: Float, scene: (Canvas) -> Unit) {
            node.setPosition(0, 0, width, height)
            val recording = node.beginRecording(width, height)
            try {
                scene(recording)
            } finally {
                node.endRecording()
            }
            shader.setFloatUniform("uCenter", cx, cy)
            shader.setFloatUniform("uBlurStrength", strength)
            node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "uInput"))
            canvas.drawRenderNode(node)
        }
    }

    private companion object {
        const val FALLBACK_PASSES = 6

        const val RADIAL_BLUR_AGSL = """
            uniform shader uInput;
            uniform float2 uCenter;
            uniform float uBlurStrength;

            half4 main(float2 fragCoord) {
                float2 dir = fragCoord - uCenter;
                half4 acc = half4(0.0);
                const int TAPS = 14;
                for (int i = 0; i < TAPS; i++) {
                    float frac = float(i) / float(TAPS - 1);
                    acc += uInput.eval(uCenter + dir * (1.0 - uBlurStrength * 0.16 * frac));
                }
                return acc / float(TAPS);
            }
        """
    }
}
