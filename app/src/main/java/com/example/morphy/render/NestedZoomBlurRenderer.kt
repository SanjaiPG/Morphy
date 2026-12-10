package com.example.morphy.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

class NestedZoomBlurRenderer : TransitionRenderer {

    private var scratchBitmap: Bitmap? = null
    private var scratchCanvas: Canvas? = null

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val insetPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x99FFFFFF.toInt()
    }
    private val matrixB = Matrix()
    private val matrixA = Matrix()
    private val insetRect = RectF()
    private val insetPath = Path()

    private val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fallbackPassPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fallbackMatrix = Matrix()

    private val agslHelper: AgslRadialBlurHelper? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AgslRadialBlurHelper()
        } else {
            null
        }

    override fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        val width = canvas.width
        val height = canvas.height
        if (width <= 0 || height <= 0) return

        val w = width.toFloat()
        val h = height.toFloat()

        if (p <= 0f) {
            drawScaledToCanvas(canvas, photoA, w, h, bitmapPaint)
            return
        }
        if (p >= 1f) {
            drawScaledToCanvas(canvas, photoB, w, h, bitmapPaint)
            return
        }

        val t = steepSCurve(p)
        val cx = w * 0.52f
        val cy = h * 0.48f
        val blurStrength = sin(p * PI).toFloat().coerceIn(0f, 1f)

        val scratch = ensureScratchBitmap(width, height)
        val sCanvas = scratchCanvas!!
        scratch.eraseColor(0)

        // 1. Draw photoB scaling from 3.2f -> 1.0f centered on (cx, cy)
        val scaleB = 3.2f + (1.0f - 3.2f) * t
        val baseScaleBx = w / photoB.width.coerceAtLeast(1)
        val baseScaleBy = h / photoB.height.coerceAtLeast(1)
        matrixB.reset()
        matrixB.setScale(baseScaleBx, baseScaleBy)
        matrixB.postScale(scaleB, scaleB, cx, cy)
        sCanvas.drawBitmap(photoB, matrixB, bitmapPaint)

        // 2. Draw photoA scaling from 1.0f -> 0.12f and translating its center into (cx, cy)
        val scaleA = 1.0f + (0.12f - 1.0f) * t
        val centerAX = w * 0.5f + (cx - w * 0.5f) * t
        val centerAY = h * 0.5f + (cy - h * 0.5f) * t
        val alphaA = (1f - ((t - 0.72f) / 0.28f).coerceIn(0f, 1f))
        if (alphaA > 0.01f) {
            val halfW = (w * scaleA) * 0.5f
            val halfH = (h * scaleA) * 0.5f
            insetRect.set(
                centerAX - halfW,
                centerAY - halfH,
                centerAX + halfW,
                centerAY + halfH
            )
            val cornerRadius = min(insetRect.width(), insetRect.height()) * 0.14f * t
            insetPath.reset()
            insetPath.addRoundRect(insetRect, cornerRadius, cornerRadius, Path.Direction.CW)

            val baseScaleAx = w / photoA.width.coerceAtLeast(1)
            val baseScaleAy = h / photoA.height.coerceAtLeast(1)
            matrixA.reset()
            matrixA.setScale(baseScaleAx, baseScaleAy)
            matrixA.postTranslate(-w * 0.5f, -h * 0.5f)
            matrixA.postScale(scaleA, scaleA)
            matrixA.postTranslate(centerAX, centerAY)

            insetPaint.alpha = (alphaA * 255).toInt().coerceIn(0, 255)
            sCanvas.withSave {
                clipPath(insetPath)
                drawBitmap(photoA, matrixA, insetPaint)
            }

            borderPaint.strokeWidth = (min(w, h) * 0.008f).coerceAtLeast(1.5f)
            borderPaint.alpha = (alphaA * 180f * sin(t * PI).toFloat()).toInt().coerceIn(0, 255)
            if (borderPaint.alpha > 2) {
                sCanvas.drawRoundRect(insetRect, cornerRadius, cornerRadius, borderPaint)
            }
        }

        // 3. Apply radial motion blur centered on (cx, cy)
        if (blurStrength < 0.02f) {
            canvas.drawBitmap(scratch, 0f, 0f, bitmapPaint)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            canvas.isHardwareAccelerated &&
            agslHelper != null
        ) {
            agslHelper.applyRadialBlur(
                canvas = canvas,
                source = scratch,
                centerX = cx,
                centerY = cy,
                blurStrength = blurStrength,
                paint = blurPaint
            )
        } else {
            drawMultiPassRadialBlur(
                canvas = canvas,
                source = scratch,
                centerX = cx,
                centerY = cy,
                blurStrength = blurStrength
            )
        }
    }

    private fun drawMultiPassRadialBlur(
        canvas: Canvas,
        source: Bitmap,
        centerX: Float,
        centerY: Float,
        blurStrength: Float
    ) {
        fallbackPassPaint.alpha = 255
        canvas.drawBitmap(source, 0f, 0f, fallbackPassPaint)

        val passes = 8
        val maxZoomDelta = 0.16f * blurStrength
        for (i in 1..passes) {
            val fraction = i.toFloat() / passes
            val scale = 1f + maxZoomDelta * fraction
            fallbackMatrix.reset()
            fallbackMatrix.setScale(scale, scale, centerX, centerY)
            fallbackPassPaint.alpha = ((1f - fraction) * 72f * blurStrength).toInt().coerceIn(0, 120)
            if (fallbackPassPaint.alpha > 0) {
                canvas.drawBitmap(source, fallbackMatrix, fallbackPassPaint)
            }
        }
    }

    private fun drawScaledToCanvas(
        canvas: Canvas,
        bitmap: Bitmap,
        w: Float,
        h: Float,
        paint: Paint
    ) {
        if (bitmap.width.toFloat() == w && bitmap.height.toFloat() == h) {
            canvas.drawBitmap(bitmap, 0f, 0f, paint)
        } else {
            canvas.withSave {
                scale(w / bitmap.width.coerceAtLeast(1), h / bitmap.height.coerceAtLeast(1))
                drawBitmap(bitmap, 0f, 0f, paint)
            }
        }
    }

    private fun ensureScratchBitmap(width: Int, height: Int): Bitmap {
        val current = scratchBitmap
        if (current != null && !current.isRecycled &&
            current.width == width && current.height == height
        ) {
            return current
        }
        current?.recycle()
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            scratchBitmap = it
            scratchCanvas = Canvas(it)
        }
    }

    private fun steepSCurve(p: Float): Float {
        val k = 10f
        fun logistic(x: Float): Float = 1f / (1f + exp(-k * (x - 0.5f)))
        val minVal = logistic(0f)
        val maxVal = logistic(1f)
        return ((logistic(p) - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private class AgslRadialBlurHelper {
        private val shader = RuntimeShader(RADIAL_BLUR_AGSL)
        private var cachedBitmap: Bitmap? = null
        private var cachedBitmapShader: BitmapShader? = null

        fun applyRadialBlur(
            canvas: Canvas,
            source: Bitmap,
            centerX: Float,
            centerY: Float,
            blurStrength: Float,
            paint: Paint
        ) {
            val inputShader = if (cachedBitmap === source && cachedBitmapShader != null) {
                cachedBitmapShader!!
            } else {
                BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                    cachedBitmap = source
                    cachedBitmapShader = it
                }
            }
            shader.setInputShader("uInput", inputShader)
            shader.setFloatUniform("uCenter", centerX, centerY)
            shader.setFloatUniform("uBlurStrength", blurStrength)
            paint.shader = shader
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
            paint.shader = null
        }

        companion object {
            private const val RADIAL_BLUR_AGSL = """
                uniform shader uInput;
                uniform float2 uCenter;
                uniform float uBlurStrength;

                half4 main(float2 fragCoord) {
                    float2 dir = fragCoord - uCenter;
                    half4 acc = half4(0.0);
                    const int TAPS = 14;
                    for (int i = 0; i < TAPS; i++) {
                        float frac = float(i) / float(TAPS - 1);
                        float scale = 1.0 - uBlurStrength * 0.16 * frac;
                        float2 sampleCoord = uCenter + dir * scale;
                        acc += uInput.eval(sampleCoord);
                    }
                    return acc / float(TAPS);
                }
            """
        }
    }
}
