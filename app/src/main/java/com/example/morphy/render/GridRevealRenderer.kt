package com.example.morphy.render

import android.graphics.Bitmap
import android.graphics.Canvas
import kotlin.math.roundToInt
import kotlin.random.Random

/** Tiles of the next photo spread outward from a few random starting points, each fading in. */
class GridRevealRenderer(
    private val rows: Int = 10,
    private val cols: Int = 10,
    seed: Long = 42L
) : TransitionRenderer {

    private val thresholds: Array<FloatArray> = buildClusterThresholds(rows, cols, seed)
    private val paint = photoPaint()
    // Tiles meet on whole pixels, so antialiasing would only draw faint seams between them.
    private val fill = PhotoFill().apply { paint.isAntiAlias = false }

    override fun renderFrame(canvas: Canvas, photoA: Bitmap, photoB: Bitmap, progress: Float, width: Int, height: Int) {
        if (progress >= 1f) {
            canvas.drawPhoto(photoB, width, height, paint)
            return
        }
        canvas.drawPhoto(photoA, width, height, paint)
        if (progress <= 0f) return

        val tilePaint = fill.use(photoB, width, height)
        for (r in 0 until rows) {
            val top = (r * height / rows.toFloat()).roundToInt().toFloat()
            val bottom = ((r + 1) * height / rows.toFloat()).roundToInt().toFloat()
            for (c in 0 until cols) {
                val settled = settle(progress, thresholds[r][c], TILE_SPAN)
                if (settled <= 0f) continue
                val left = (c * width / cols.toFloat()).roundToInt().toFloat()
                val right = ((c + 1) * width / cols.toFloat()).roundToInt().toFloat()
                val inset = (right - left) * 0.18f * (1f - settled)
                tilePaint.alpha = (settled * 255).toInt()
                canvas.drawRect(left + inset, top + inset, right - inset, bottom - inset, tilePaint)
            }
        }
        tilePaint.alpha = 255
    }

    companion object {
        private const val TILE_SPAN = 0.16f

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
