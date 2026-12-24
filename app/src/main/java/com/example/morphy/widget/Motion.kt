package com.example.morphy.widget

import android.graphics.Bitmap
import androidx.annotation.AnimatorRes
import androidx.annotation.LayoutRes
import com.example.morphy.R
import com.example.morphy.domain.model.TransitionEffect

/**
 * The resources behind an effect. The launcher and the in-app preview load the same ones, so the
 * preview cannot drift from the real widget.
 */
class Motion(
    @param:LayoutRes val widgetLayout: Int,
    @param:LayoutRes val alternateLayout: Int,
    @param:LayoutRes val itemLayout: Int,
    @param:AnimatorRes val enter: Int,
    @param:AnimatorRes val exit: Int,
    val columns: Int = 1,
    val rows: Int = 1
) {
    val inPieces: Boolean get() = columns * rows > 1

    /** Cuts a photo into the pieces [itemLayout] expects, in the order of [PIECE_IDS]. */
    fun cut(photo: Bitmap): List<Bitmap> {
        if (!inPieces) return listOf(photo)
        return List(columns * rows) { i ->
            val column = i % columns
            val row = i / columns
            val left = column * photo.width / columns
            val top = row * photo.height / rows
            Bitmap.createBitmap(
                photo, left, top,
                ((column + 1) * photo.width / columns - left).coerceAtLeast(1),
                ((row + 1) * photo.height / rows - top).coerceAtLeast(1)
            )
        }
    }

    companion object {
        val PIECE_IDS = intArrayOf(
            R.id.piece_0, R.id.piece_1, R.id.piece_2, R.id.piece_3,
            R.id.piece_4, R.id.piece_5, R.id.piece_6, R.id.piece_7,
            R.id.piece_8, R.id.piece_9, R.id.piece_10, R.id.piece_11,
            R.id.piece_12, R.id.piece_13, R.id.piece_14, R.id.piece_15
        )

        private fun whole(layout: Int, alternate: Int, enter: Int, exit: Int) =
            Motion(layout, alternate, R.layout.item_whole, enter, exit)

        private fun pieces(layout: Int, alternate: Int, item: Int, columns: Int, rows: Int) =
            Motion(layout, alternate, item, R.animator.pieces_in, R.animator.pieces_out, columns, rows)

        fun of(effect: TransitionEffect): Motion = when (effect) {
            // Stills only animate in the preview, where a hard cut would look like a glitch.
            TransitionEffect.PHOTO,
            TransitionEffect.DISSOLVE ->
                whole(R.layout.widget_dissolve, R.layout.widget_dissolve_alt, R.animator.dissolve_in, R.animator.dissolve_out)
            TransitionEffect.GRID_REVEAL -> pieces(R.layout.widget_tiles, R.layout.widget_tiles_alt, R.layout.item_tiles, 4, 4)
            TransitionEffect.BLINDS -> pieces(R.layout.widget_blinds, R.layout.widget_blinds_alt, R.layout.item_blinds, 6, 1)
            TransitionEffect.RAIN -> pieces(R.layout.widget_rain, R.layout.widget_rain_alt, R.layout.item_rain, 6, 1)
            TransitionEffect.SWARM -> pieces(R.layout.widget_swarm, R.layout.widget_swarm_alt, R.layout.item_swarm, 4, 4)
            TransitionEffect.FLIP -> whole(R.layout.widget_flip, R.layout.widget_flip_alt, R.animator.flip_in, R.animator.flip_out)
            TransitionEffect.FALL -> whole(R.layout.widget_fall, R.layout.widget_fall_alt, R.animator.fall_in, R.animator.fall_out)
            TransitionEffect.WHIRL -> whole(R.layout.widget_whirl, R.layout.widget_whirl_alt, R.animator.whirl_in, R.animator.whirl_out)
            TransitionEffect.JELLY -> whole(R.layout.widget_jelly, R.layout.widget_jelly_alt, R.animator.jelly_in, R.animator.jelly_out)
            TransitionEffect.GLITCH -> whole(R.layout.widget_glitch, R.layout.widget_glitch_alt, R.animator.glitch_in, R.animator.glitch_out)
            TransitionEffect.TV -> whole(R.layout.widget_tv, R.layout.widget_tv_alt, R.animator.tv_in, R.animator.tv_out)
        }
    }
}
