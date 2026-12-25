package com.example.morphy.ui.components

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterViewFlipper
import android.widget.BaseAdapter
import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import com.example.morphy.R
import com.example.morphy.data.ImageProcessor
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.widget.Motion
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

private data class Look(val filter: PhotoFilter, val frame: FrameStyle, val width: Int, val height: Int)

/** Everything the flipper on screen was built from; a new one replaces it only once its photo is ready. */
private class Scene(val motion: Motion, first: Bitmap) {
    val photos = AlternatingPhotos(motion, first)
    var flipper: AdapterViewFlipper? = null
}

/** Endless two-item adapter: the photo on show and the one about to replace it. */
private class AlternatingPhotos(private val motion: Motion, first: Bitmap) : BaseAdapter() {
    private val slots = arrayOf(first, first)
    private var shownYet = false

    fun prepare(position: Int, photo: Bitmap) {
        slots[position] = photo
    }

    override fun getCount() = 2
    override fun getItem(position: Int) = slots[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val item = LayoutInflater.from(parent.context).inflate(motion.itemLayout, parent, false)
        // Only a change of photo should assemble itself, not the photo already on show.
        if (!shownYet) {
            item.findViewById<ViewGroup>(R.id.pieces)?.layoutAnimation = null
            item.findViewById<ViewGroup>(R.id.cover_layer)?.layoutAnimation = null
        }
        shownYet = true
        motion.images(slots[position]).forEach { (id, image) ->
            item.findViewById<ImageView>(id).setImageBitmap(image)
        }
        return item
    }
}

/**
 * Plays the widget's real animation resources in the same kind of view the launcher uses. Tapping
 * goes to the next photo, and picking another effect demonstrates it straight away.
 */
@Composable
fun MotionPreview(
    config: WidgetConfig,
    photos: List<String>,
    width: Int,
    height: Int,
    onPhotoShown: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val processor = remember(context) { ImageProcessor(context) }
    val look = Look(config.photoFilter, config.frameStyle, width, height)
    val taps = remember { Channel<Unit>(Channel.CONFLATED) }
    var index by remember(photos) { mutableIntStateOf(0) }
    var scene by remember { mutableStateOf<Scene?>(null) }
    var demonstrated by remember { mutableStateOf<TransitionEffect?>(null) }
    val hold by rememberUpdatedState(config.interval.holdMs)
    val report by rememberUpdatedState(onPhotoShown)

    LaunchedEffect(photos, look, config.effect) {
        suspend fun load(at: Int) = processor.loadAndFramePhoto(
            photos[at % photos.size], look.width, look.height, look.frame, look.filter
        )

        val built = Scene(Motion.of(config.effect), load(index))
        scene = built
        report(photos[index % photos.size])
        if (photos.size == 1) return@LaunchedEffect

        var slot = 0
        var wait = if (demonstrated == config.effect) hold else DEMO_DELAY_MS
        demonstrated = config.effect
        while (true) {
            val next = async { load(index + 1) }
            withTimeoutOrNull(wait) { taps.receive() }
            wait = hold
            slot = 1 - slot
            built.photos.prepare(slot, next.await())
            // Suspends while the app is in the background, so nothing plays unseen.
            withFrameNanos { }
            built.flipper?.showNext()
            index = (index + 1) % photos.size
            report(photos[index])
        }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        val current = scene
        if (current == null) {
            MorphLoader("Loading photos")
        } else {
            key(current) {
                AndroidView(
                    factory = { viewContext ->
                        // Android only loops this view when it is built with attributes, even empty ones.
                        AdapterViewFlipper(viewContext, null).apply {
                            // Set first, so the opening photo gets the flipper's own quick fade.
                            adapter = current.photos
                            setInAnimation(viewContext, Motion.ENTER)
                            setOutAnimation(viewContext, Motion.EXIT)
                            current.flipper = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = "Widget preview, ${config.effect.displayName}" }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = photos.size > 1,
                    onClickLabel = "Show next photo"
                ) { taps.trySend(Unit) }
        )
    }
}

private const val DEMO_DELAY_MS = 450L
