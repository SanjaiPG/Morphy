package com.example.morphy.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class GridRevealRenderer(
    private val rows: Int = 10,
    private val cols: Int = 10,
    private val density: Float = 2.5f,
    seed: Long = 42L
) : TransitionRenderer {

    private val thresholds: Array<FloatArray> = buildClusterThresholds(rows, cols, seed)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val gridLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x26FFFFFF
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
    }
    private val revealPath = Path()

    override fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        if (width <= 0f || height <= 0f) return

        if (p <= 0f) {
            drawFullBitmap(canvas, photoA, width, height)
            return
        }
        if (p >= 1f) {
            drawFullBitmap(canvas, photoB, width, height)
            return
        }

        // Base layer: photoA
        drawFullBitmap(canvas, photoA, width, height)

        // Build unified clip path for all revealed cells
        revealPath.reset()
        val cellW = width / cols
        val cellH = height / rows
        for (r in 0 until rows) {
            val top = r * cellH
            val bottom = if (r == rows - 1) height else (r + 1) * cellH
            for (c in 0 until cols) {
                if (thresholds[r][c] <= p) {
                    val left = c * cellW
                    val right = if (c == cols - 1) width else (c + 1) * cellW
                    revealPath.addRect(left, top, right, bottom, Path.Direction.CW)
                }
            }
        }

        if (!revealPath.isEmpty) {
            canvas.withSave {
                clipPath(revealPath)
                drawFullBitmap(this, photoB, width, height)
            }
        }

        // Smoothly fade translucent grid lines in and out across the transition
        val lineAlpha = (sin(p * PI).toFloat() * 0x36).toInt().coerceIn(0, 0x36)
        if (lineAlpha > 1) {
            gridLinePaint.alpha = lineAlpha
            for (c in 1 until cols) {
                val x = c * cellW
                canvas.drawLine(x, 0f, x, height, gridLinePaint)
            }
            for (r in 1 until rows) {
                val y = r * cellH
                canvas.drawLine(0f, y, width, y, gridLinePaint)
            }
        }
    }

    private fun drawFullBitmap(canvas: Canvas, bitmap: Bitmap, width: Float, height: Float) {
        if (bitmap.width.toFloat() == width && bitmap.height.toFloat() == height) {
            canvas.drawBitmap(bitmap, 0f, 0f, bitmapPaint)
        } else {
            val sx = width / bitmap.width.coerceAtLeast(1)
            val sy = height / bitmap.height.coerceAtLeast(1)
            canvas.withSave {
                scale(sx, sy)
                drawBitmap(bitmap, 0f, 0f, bitmapPaint)
            }
        }
    }

    companion object {
        internal fun buildClusterThresholds(
            rows: Int,
            cols: Int,
            seed: Long,
            seedCount: Int = 3
        ): Array<FloatArray> {
            val total = rows * cols
            val rng = Random(seed)
            val visited = Array(rows) { BooleanArray(cols) }
            val frontier = ArrayList<Pair<Int, Int>>(total)
            val order = ArrayList<Pair<Int, Int>>(total)

            val actualSeeds = seedCount.coerceAtMost(total)
            var placed = 0
            while (placed < actualSeeds) {
                val r = rng.nextInt(rows)
                val c = rng.nextInt(cols)
                if (!visited[r][c]) {
                    visited[r][c] = true
                    frontier.add(r to c)
                    placed++
                }
            }

            val dirs = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
            while (frontier.isNotEmpty()) {
                val pickIdx = rng.nextInt(frontier.size)
                val lastIdx = frontier.lastIndex
                val cell = frontier[pickIdx]
                frontier[pickIdx] = frontier[lastIdx]
                frontier.removeAt(lastIdx)
                order.add(cell)

                val (r, c) = cell
                for ((dr, dc) in dirs) {
                    val nr = r + dr
                    val nc = c + dc
                    if (nr in 0 until rows && nc in 0 until cols && !visited[nr][nc]) {
                        visited[nr][nc] = true
                        frontier.add(nr to nc)
                    }
                }
            }

            val result = Array(rows) { FloatArray(cols) }
            val denom = (total + 1).toFloat()
            order.forEachIndexed { index, (r, c) ->
                result[r][c] = (index + 1).toFloat() / denom
            }
            return result
        }
    }
}
