package com.example.morphy.widget

import android.graphics.Bitmap
import androidx.annotation.LayoutRes
import com.example.morphy.R
import com.example.morphy.domain.model.TransitionEffect
import kotlin.math.roundToInt

/**
 * The resources behind an effect. The launcher and the in-app preview load the same ones, so the
 * preview cannot drift from the real widget.
 */
class Motion(
    @param:LayoutRes val widgetLayout: Int,
    @param:LayoutRes val alternateLayout: Int,
    @param:LayoutRes val itemLayout: Int,
    private val columns: Int = 1,
    private val rows: Int = 1
) {
    val inPieces: Boolean get() = columns * rows > 1

    /** Bitmap memory one photo takes, relative to the photo itself. */
    val photoCost: Float get() = if (inPieces) 1f + PIECE_SCALE * PIECE_SCALE else 1f

    /**
     * The bitmap for every image view in [itemLayout]. Pieces are only seen while moving, so they
     * are half size; the whole photo that then covers them is sharp and has no joins.
     */
    fun images(photo: Bitmap): List<Pair<Int, Bitmap>> {
        if (!inPieces) return listOf(R.id.piece_0 to photo)
        // Equal pieces, because the layout gives them all equal room.
        val width = (photo.width * PIECE_SCALE / columns).roundToInt().coerceAtLeast(1)
        val height = (photo.height * PIECE_SCALE / rows).roundToInt().coerceAtLeast(1)
        // One pixel shared with the next piece, or rounding in the launcher opens gaps between them.
        val lapX = if (columns > 1) 1 else 0
        val lapY = if (rows > 1) 1 else 0
        val small = Bitmap.createScaledBitmap(photo, width * columns + lapX, height * rows + lapY, true)
        return List(columns * rows) { i ->
            PIECE_IDS[i] to Bitmap.createBitmap(
                small, i % columns * width, i / columns * height, width + lapX, height + lapY
            )
        } + (R.id.cover to photo)
    }

    companion object {
        private const val PIECE_SCALE = 0.5f

        private val PIECE_IDS = intArrayOf(
            R.id.piece_0, R.id.piece_1, R.id.piece_2, R.id.piece_3,
            R.id.piece_4, R.id.piece_5, R.id.piece_6, R.id.piece_7,
            R.id.piece_8, R.id.piece_9, R.id.piece_10, R.id.piece_11,
            R.id.piece_12, R.id.piece_13, R.id.piece_14, R.id.piece_15
        )

        /**
         * Items animate themselves in through layoutAnimation. The flipper's own animators only keep
         * the previous photo in place meanwhile, because launchers drop them when a widget is rebuilt.
         */
        val ENTER = R.animator.pieces_in
        val EXIT = R.animator.pieces_out

        fun of(effect: TransitionEffect): Motion = when (effect) {
            // Stills only animate in the preview, where a hard cut would look like a glitch.
            TransitionEffect.PHOTO,
            TransitionEffect.DISSOLVE ->
                Motion(R.layout.widget_dissolve, R.layout.widget_dissolve_alt, R.layout.item_dissolve)
            TransitionEffect.GRID_REVEAL ->
                Motion(R.layout.widget_tiles, R.layout.widget_tiles_alt, R.layout.item_tiles, 4, 4)
            TransitionEffect.BLINDS ->
                Motion(R.layout.widget_blinds, R.layout.widget_blinds_alt, R.layout.item_blinds, 6, 1)
            TransitionEffect.DRIFT ->
                Motion(R.layout.widget_drift, R.layout.widget_drift_alt, R.layout.item_drift)
            TransitionEffect.BREATHE ->
                Motion(R.layout.widget_breathe, R.layout.widget_breathe_alt, R.layout.item_breathe)
            TransitionEffect.VEIL ->
                Motion(R.layout.widget_veil, R.layout.widget_veil_alt, R.layout.item_veil, 6, 1)
            TransitionEffect.TIDE ->
                Motion(R.layout.widget_tide, R.layout.widget_tide_alt, R.layout.item_tide, 1, 6)
            TransitionEffect.PATCHWORK ->
                Motion(R.layout.widget_patchwork, R.layout.widget_patchwork_alt, R.layout.item_patchwork, 4, 4)
            TransitionEffect.GLIDE ->
                Motion(R.layout.widget_glide, R.layout.widget_glide_alt, R.layout.item_glide)
        }
    }
}
