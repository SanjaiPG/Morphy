package com.example.morphy.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class JigsawDuotoneRenderer(
    private val rows: Int = 6,
    private val cols: Int = 6,
    private val density: Float = 2.5f,
    private val seed: Long = 42L
) : TransitionRenderer {

    private val thresholds: Array<FloatArray> =
        GridRevealRenderer.buildClusterThresholds(rows, cols, seed, seedCount = 3)
    private val hEdgeDirs: Array<IntArray>
    private val vEdgeDirs: Array<IntArray>

    private var cachedWidth = -1
    private var cachedHeight = -1
    private var piecePaths: Array<Array<Path>>? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MATTE_BOARD_COLOR
        style = Paint.Style.FILL
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val duotonePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fadeAPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x22000000
        style = Paint.Style.FILL
    }
    private val pieceEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x36FFFFFF
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }

    init {
        val rng = Random(seed xor 0x5A5A5A5AL)
        hEdgeDirs = Array(rows + 1) { r ->
            IntArray(cols) {
                if (r == 0 || r == rows) 0 else if (rng.nextBoolean()) 1 else -1
            }
        }
        vEdgeDirs = Array(rows) {
            IntArray(cols + 1) { c ->
                if (c == 0 || c == cols) 0 else if (rng.nextBoolean()) 1 else -1
            }
        }
    }

    override fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        val width = canvas.width
        val height = canvas.height
        if (width <= 0 || height <= 0) return

        val w = width.toFloat()
        val h = height.toFloat()

        if (p <= 0f) {
            drawScaledBitmap(canvas, photoA, w, h, bitmapPaint)
            return
        }
        if (p >= 1f) {
            drawScaledBitmap(canvas, photoB, w, h, bitmapPaint)
            return
        }

        // Matte warm off-white board background
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Smoothly fade out photoA during early assembly so frame 0 transitions seamlessly
        val fadeA = (1f - (p / 0.22f)).coerceIn(0f, 1f)
        if (fadeA > 0.01f) {
            fadeAPaint.alpha = (fadeA * 255).toInt()
            drawScaledBitmap(canvas, photoA, w, h, fadeAPaint)
        }

        val paths = ensurePiecePaths(width, height)
        duotonePaint.colorFilter = buildDuotoneColorFilter(p)

        val shadowOffset = (min(w, h) * 0.005f).coerceAtLeast(1.5f)
        val edgeFade = if (p >= 0.90f) ((1f - p) / 0.10f).coerceIn(0f, 1f) else 1f
        val shadowAlpha = (edgeFade * 0x26 * sin(p * PI).toFloat().coerceAtLeast(0.25f)).toInt().coerceIn(0, 0x28)
        shadowPaint.alpha = shadowAlpha
        pieceEdgePaint.alpha = (edgeFade * 0x38).toInt()

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (thresholds[r][c] <= p) {
                    val piecePath = paths[r][c]

                    if (shadowAlpha > 2) {
                        canvas.withSave {
                            translate(0f, shadowOffset)
                            drawPath(piecePath, shadowPaint)
                        }
                    }

                    canvas.withSave {
                        clipPath(piecePath)
                        drawScaledBitmap(this, photoB, w, h, duotonePaint)
                    }

                    if (pieceEdgePaint.alpha > 2) {
                        canvas.drawPath(piecePath, pieceEdgePaint)
                    }
                }
            }
        }
    }

    /**
     * Evaluates the duotone palette shift directly on the GPU via ColorMatrixColorFilter
     * (zero CPU pixel loops or per-frame bitmap uploads).
     */
    private fun buildDuotoneColorFilter(progress: Float): ColorMatrixColorFilter? {
        if (progress >= 0.92f) return null
        val (shadowColor, highlightColor, mix) = computePaletteAndMix(progress)
        if (mix <= 0.01f) return null

        val sr = Color.red(shadowColor).toFloat()
        val sg = Color.green(shadowColor).toFloat()
        val sb = Color.blue(shadowColor).toFloat()

        val dr = (Color.red(highlightColor) - sr) / 255f
        val dg = (Color.green(highlightColor) - sg) / 255f
        val db = (Color.blue(highlightColor) - sb) / 255f

        val lr = 0.299f
        val lg = 0.587f
        val lb = 0.114f
        val inv = 1f - mix

        val matrix = ColorMatrix(
            floatArrayOf(
                inv + mix * dr * lr, mix * dr * lg, mix * dr * lb, 0f, mix * sr,
                mix * dg * lr, inv + mix * dg * lg, mix * dg * lb, 0f, mix * sg,
                mix * db * lr, mix * db * lg, inv + mix * db * lb, 0f, mix * sb,
                0f, 0f, 0f, 1f, 0f
            )
        )
        return ColorMatrixColorFilter(matrix)
    }

    private fun computePaletteAndMix(progress: Float): Triple<Int, Int, Float> {
        val indigoShadow = 0xFF1A1446.toInt()
        val yellowHighlight = 0xFFFDE047.toInt()

        val plumShadow = 0xFF3B0764.toInt()
        val coralHighlight = 0xFFFB7185.toInt()

        val violetShadow = 0xFF4C0519.toInt()
        val amberHighlight = 0xFFFDBA74.toInt()

        return when {
            progress < 0.38f -> {
                val t = (progress / 0.38f).coerceIn(0f, 1f)
                Triple(
                    lerpColor(indigoShadow, plumShadow, t),
                    lerpColor(yellowHighlight, coralHighlight, t),
                    1.0f
                )
            }

            progress < 0.68f -> {
                val t = ((progress - 0.38f) / 0.30f).coerceIn(0f, 1f)
                Triple(
                    lerpColor(plumShadow, violetShadow, t),
                    lerpColor(coralHighlight, amberHighlight, t),
                    1.0f
                )
            }

            else -> {
                val mix = (1f - ((progress - 0.68f) / 0.24f)).coerceIn(0f, 1f)
                Triple(violetShadow, amberHighlight, mix)
            }
        }
    }

    private fun lerpColor(c0: Int, c1: Int, t: Float): Int {
        val r = (Color.red(c0) + (Color.red(c1) - Color.red(c0)) * t).toInt().coerceIn(0, 255)
        val g = (Color.green(c0) + (Color.green(c1) - Color.green(c0)) * t).toInt().coerceIn(0, 255)
        val b = (Color.blue(c0) + (Color.blue(c1) - Color.blue(c0)) * t).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun ensurePiecePaths(width: Int, height: Int): Array<Array<Path>> {
        val existing = piecePaths
        if (existing != null && cachedWidth == width && cachedHeight == height) {
            return existing
        }

        val w = width.toFloat()
        val h = height.toFloat()
        val cellW = w / cols
        val cellH = h / rows
        val tabDepth = min(cellW, cellH) * 0.24f

        val paths = Array(rows) { r ->
            val top = r * cellH
            val bottom = if (r == rows - 1) h else (r + 1) * cellH
            Array(cols) { c ->
                val left = c * cellW
                val right = if (c == cols - 1) w else (c + 1) * cellW
                Path().apply {
                    moveTo(left, top)
                    appendJigsawEdge(this, left, top, right, top, hEdgeDirs[r][c], tabDepth)
                    appendJigsawEdge(this, right, top, right, bottom, vEdgeDirs[r][c + 1], tabDepth)
                    appendJigsawEdge(this, right, bottom, left, bottom, hEdgeDirs[r + 1][c], tabDepth)
                    appendJigsawEdge(this, left, bottom, left, top, vEdgeDirs[r][c], tabDepth)
                    close()
                }
            }
        }
        cachedWidth = width
        cachedHeight = height
        piecePaths = paths
        return paths
    }

    private fun appendJigsawEdge(
        path: Path,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        dir: Int,
        tabDepth: Float
    ) {
        if (dir == 0) {
            path.lineTo(x1, y1)
            return
        }

        val dx = x1 - x0
        val dy = y1 - y0
        val nx = if (kotlin.math.abs(dx) < 0.001f) dir.toFloat() else 0f
        val ny = if (kotlin.math.abs(dy) < 0.001f) dir.toFloat() else 0f

        fun px(u: Float, v: Float): Float = x0 + dx * u + nx * (tabDepth * v)
        fun py(u: Float, v: Float): Float = y0 + dy * u + ny * (tabDepth * v)

        path.lineTo(px(0.34f, 0f), py(0.34f, 0f))
        path.cubicTo(
            px(0.39f, 0f), py(0.39f, 0f),
            px(0.37f, -0.22f), py(0.37f, -0.22f),
            px(0.41f, 0.42f), py(0.41f, 0.42f)
        )
        path.cubicTo(
            px(0.35f, 1.0f), py(0.35f, 1.0f),
            px(0.65f, 1.0f), py(0.65f, 1.0f),
            px(0.59f, 0.42f), py(0.59f, 0.42f)
        )
        path.cubicTo(
            px(0.63f, -0.22f), py(0.63f, -0.22f),
            px(0.61f, 0f), py(0.61f, 0f),
            px(0.66f, 0f), py(0.66f, 0f)
        )
        path.lineTo(x1, y1)
    }

    private fun drawScaledBitmap(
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

    companion object {
        private const val MATTE_BOARD_COLOR = 0xFFF4F3EE.toInt()
    }
}
