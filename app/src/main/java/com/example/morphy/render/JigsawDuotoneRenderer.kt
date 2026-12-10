package com.example.morphy.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import androidx.core.graphics.withSave
import kotlin.math.min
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

    private val lut = IntArray(256)
    private var srcPixels: IntArray? = null
    private var dstPixels: IntArray? = null
    private var duotoneBitmap: Bitmap? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MATTE_BOARD_COLOR
        style = Paint.Style.FILL
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fadeAPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        style = Paint.Style.FILL
    }
    private val pieceEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x30FFFFFF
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
        val fadeA = (1f - (p / 0.18f)).coerceIn(0f, 1f)
        if (fadeA > 0.01f) {
            fadeAPaint.alpha = (fadeA * 255).toInt()
            drawScaledBitmap(canvas, photoA, w, h, fadeAPaint)
        }

        val paths = ensurePiecePaths(width, height)
        val mappedPhotoB = buildDuotoneBitmapIfNeeded(photoB, p)

        val shadowRadius = (min(w, h) * 0.012f).coerceAtLeast(3f)
        val shadowOffset = (min(w, h) * 0.006f).coerceAtLeast(2f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P || !canvas.isHardwareAccelerated) {
            shadowPaint.color = 0x3A000000
            shadowPaint.setShadowLayer(shadowRadius, 0f, shadowOffset, 0x55000000)
        } else {
            shadowPaint.clearShadowLayer()
            shadowPaint.color = 0x26000000
        }

        val edgeFade = if (p >= 0.92f) ((1f - p) / 0.08f).coerceIn(0f, 1f) else 1f
        pieceEdgePaint.alpha = (edgeFade * 0x36).toInt()

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (thresholds[r][c] <= p) {
                    val piecePath = paths[r][c]

                    if (edgeFade > 0.02f) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P || !canvas.isHardwareAccelerated) {
                            canvas.drawPath(piecePath, shadowPaint)
                        } else {
                            canvas.withSave {
                                translate(0f, shadowOffset)
                                drawPath(piecePath, shadowPaint)
                            }
                        }
                    }

                    canvas.withSave {
                        clipPath(piecePath)
                        drawScaledBitmap(this, mappedPhotoB, w, h, bitmapPaint)
                    }

                    if (pieceEdgePaint.alpha > 2) {
                        canvas.drawPath(piecePath, pieceEdgePaint)
                    }
                }
            }
        }
    }

    private fun buildDuotoneBitmapIfNeeded(source: Bitmap, progress: Float): Bitmap {
        // Return crisp natural photo for progress >= 0.92f
        if (progress >= 0.92f) return source

        val w = source.width
        val h = source.height
        val count = w * h
        if (count <= 0) return source

        val src = srcPixels?.takeIf { it.size == count } ?: IntArray(count).also { srcPixels = it }
        val dst = dstPixels?.takeIf { it.size == count } ?: IntArray(count).also { dstPixels = it }
        val outBmp = duotoneBitmap?.takeIf { !it.isRecycled && it.width == w && it.height == h }
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { duotoneBitmap = it }

        source.getPixels(src, 0, w, 0, 0, w, h)

        val (shadowColor, highlightColor, duotoneMix) = computePaletteAndMix(progress)
        updateLut(shadowColor, highlightColor)

        val mixInt = (duotoneMix * 256f).toInt().coerceIn(0, 256)
        val invMixInt = 256 - mixInt

        for (i in 0 until count) {
            val px = src[i]
            val a = (px ushr 24) and 0xFF
            if (a == 0) {
                dst[i] = 0
                continue
            }
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF

            val lum = ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255)
            val duo = lut[lum]

            if (mixInt >= 256) {
                dst[i] = (a shl 24) or (duo and 0x00FFFFFF)
            } else {
                val dr = (duo ushr 16) and 0xFF
                val dg = (duo ushr 8) and 0xFF
                val db = duo and 0xFF
                val outR = (r * invMixInt + dr * mixInt) shr 8
                val outG = (g * invMixInt + dg * mixInt) shr 8
                val outB = (b * invMixInt + db * mixInt) shr 8
                dst[i] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }

        outBmp.setPixels(dst, 0, w, 0, 0, w, h)
        return outBmp
    }

    private fun computePaletteAndMix(progress: Float): Triple<Int, Int, Float> {
        // Deep Indigo -> Electric Yellow -> Magenta/Coral -> Natural Photo (>= 0.92f)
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

    private fun updateLut(shadowColor: Int, highlightColor: Int) {
        val sr = Color.red(shadowColor)
        val sg = Color.green(shadowColor)
        val sb = Color.blue(shadowColor)

        val hr = Color.red(highlightColor)
        val hg = Color.green(highlightColor)
        val hb = Color.blue(highlightColor)

        for (i in 0 until 256) {
            val r = sr + ((hr - sr) * i) / 255
            val g = sg + ((hg - sg) * i) / 255
            val b = sb + ((hb - sb) * i) / 255
            lut[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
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
                    // Top edge: left -> right (outward normal is -Y; hEdgeDirs[r][c] == +1 means downward into row r)
                    appendJigsawEdge(
                        path = this,
                        x0 = left,
                        y0 = top,
                        x1 = right,
                        y1 = top,
                        dir = hEdgeDirs[r][c],
                        tabDepth = tabDepth
                    )
                    // Right edge: top -> bottom (right-hand normal is -X; vEdgeDirs[r][c+1] == +1 means rightward)
                    appendJigsawEdge(
                        path = this,
                        x0 = right,
                        y0 = top,
                        x1 = right,
                        y1 = bottom,
                        dir = vEdgeDirs[r][c + 1],
                        tabDepth = tabDepth
                    )
                    // Bottom edge: right -> left (right-hand normal is -Y; hEdgeDirs[r+1][c] == +1 means downward)
                    appendJigsawEdge(
                        path = this,
                        x0 = right,
                        y0 = bottom,
                        x1 = left,
                        y1 = bottom,
                        dir = hEdgeDirs[r + 1][c],
                        tabDepth = tabDepth
                    )
                    // Left edge: bottom -> top (right-hand normal is +X; vEdgeDirs[r][c] == +1 means rightward)
                    appendJigsawEdge(
                        path = this,
                        x0 = left,
                        y0 = bottom,
                        x1 = left,
                        y1 = top,
                        dir = vEdgeDirs[r][c],
                        tabDepth = tabDepth
                    )
                    close()
                }
            }
        }
        cachedWidth = width
        cachedHeight = height
        piecePaths = paths
        return paths
    }

    /**
     * Traces a symmetric jigsaw edge from (x0, y0) to (x1, y1).
     * For horizontal edges (dy == 0), positive `dir` bulges downward (+Y).
     * For vertical edges (dx == 0), positive `dir` bulges rightward (+X).
     * Because control points are symmetric around u = 0.5, tracing the reversed edge
     * (x1, y1) -> (x0, y0) with the exact same `dir` produces the identical curve in world space.
     */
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
        // World-space normal independent of traversal direction:
        // Horizontal edge -> +Y normal; Vertical edge -> +X normal.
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
