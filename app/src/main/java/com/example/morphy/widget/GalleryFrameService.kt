package com.example.morphy.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Log
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.morphy.R
import com.example.morphy.data.ImageProcessor
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.render.FrameRenderer
import com.example.morphy.render.MotionTimeline
import com.example.morphy.render.TransitionRenderer
import com.example.morphy.render.TransitionRendererFactory
import kotlinx.coroutines.runBlocking
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Feeds an animated widget: each adapter item is one frame of the looping album. */
class GalleryFrameService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = FrameFactory(
        intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1),
        intent.getIntExtra(EXTRA_START_INDEX, 0)
    )

    private inner class FrameFactory(
        private val widgetId: Int,
        private val startIndex: Int
    ) : RemoteViewsFactory {
        private val processor = ImageProcessor(applicationContext)

        /** Guards everything used to draw. Fair, so prefetching cannot starve the launcher. */
        private val drawing = ReentrantLock(true)
        private var config = WidgetConfig(widgetId)
        private var photos: List<String> = emptyList()
        private var width = 1
        private var height = 1
        private var frame = FrameRenderer(config.frameStyle)
        private var renderer: TransitionRenderer? = null
        private var rendererIndex = -1
        private val photoCache = LinkedHashMap<Int, Bitmap>(4, .75f, true)
        private val stillCache = LinkedHashMap<Int, Bitmap>(4, .75f, true)

        /** Guards the finished frames and the prefetch position. */
        private val frames = LinkedHashMap<Int, Bitmap>(64, .75f, true)
        private var lastRequested = 0
        private var lastShown: Bitmap? = null
        private var prefetcher: Thread? = null

        @Volatile
        private var itemCount = 0

        override fun onCreate() = Unit // onDataSetChanged always follows and does the loading.

        override fun onDataSetChanged() {
            stopPrefetching()
            drawing.withLock {
                config = runBlocking {
                    WidgetPreferencesRepository.getInstance(applicationContext).getWidgetConfig(widgetId)
                } ?: WidgetConfig(widgetId)
                photos = config.displayPhotos()
                itemCount = photos.size * config.interval.transitionFrames
                frame = FrameRenderer(config.frameStyle)
                renderer = null
                photoCache.clear()
                stillCache.clear()

                val options = AppWidgetManager.getInstance(applicationContext).getAppWidgetOptions(widgetId)
                val (fullWidth, fullHeight) = processor.resolveFlipperDimensions(options)
                val longest = if (isOpaque) MAX_OPAQUE_FRAME_PX else MAX_FRAME_PX
                val scale = minOf(1f, longest / fullWidth, longest / fullHeight)
                width = (fullWidth * scale).toInt().coerceAtLeast(1)
                height = (fullHeight * scale).toInt().coerceAtLeast(1)
            }
            synchronized(frames) {
                frames.clear()
                lastRequested = 0
                lastShown = null
            }
            if (itemCount > 0) startPrefetching()
        }

        /** A photo that fills the widget needs no transparency, so its frames can be larger for the same memory. */
        private val isOpaque: Boolean get() = config.frameStyle == FrameStyle.FULL_BLEED

        private fun startPrefetching() {
            prefetcher = Thread({
                try {
                    while (true) prepare(awaitMissingFrame())
                } catch (_: InterruptedException) {
                    // Data changed or the widget went away.
                }
            }, "morphy-frames-$widgetId").apply {
                isDaemon = true
                start()
            }
        }

        private fun stopPrefetching() {
            prefetcher?.interrupt()
            prefetcher = null
        }

        /** Sleeps until the launcher has moved on far enough to need another frame. */
        private fun awaitMissingFrame(): Int = synchronized(frames) {
            while (true) {
                val ahead = minOf(LOOKAHEAD, itemCount)
                for (offset in 0 until ahead) {
                    val position = (lastRequested + offset) % itemCount
                    if (!frames.containsKey(position)) return@synchronized position
                }
                (frames as Object).wait()
            }
            @Suppress("UNREACHABLE_CODE")
            0
        }

        private fun prepare(position: Int): Bitmap {
            drawing.lockInterruptibly()
            try {
                synchronized(frames) { frames[position] }?.let { return it }
                val bitmap = try {
                    render(position)
                } catch (error: RuntimeException) {
                    Log.w(TAG, "Frame $position failed", error)
                    // Repeating the last good frame hides the gap; a blank one would flash.
                    synchronized(frames) { lastShown } ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                }
                synchronized(frames) {
                    frames[position] = bitmap
                    while (frames.size > MAX_FRAMES) frames.remove(frames.keys.first())
                }
                return bitmap
            } finally {
                drawing.unlock()
            }
        }

        override fun getCount(): Int = itemCount

        override fun getViewAt(position: Int): RemoteViews? {
            if (position !in 0 until itemCount) return null
            val ready = synchronized(frames) {
                lastRequested = position
                (frames as Object).notifyAll()
                frames[position]
            }
            val bitmap = ready ?: try {
                prepare(position)
            } catch (_: InterruptedException) {
                return loadingView
            }
            synchronized(frames) { lastShown = bitmap }
            return frameView(bitmap)
        }

        private fun render(position: Int): Bitmap {
            val steps = config.interval.transitionFrames
            val index = Math.floorMod(startIndex + position / steps, photos.size)
            val progress = MotionTimeline.progressAt((position % steps).toFloat() / steps)
            if (progress <= 0f) return still(index)

            val from = photo(index)
            val to = photo((index + 1) % photos.size)
            val transition = rendererFor(index)
            return draw { canvas, w, h -> transition.renderFrame(canvas, from, to, progress, w, h) }
        }

        /** Every frame of a photo's hold is the same picture, so it is drawn only once. */
        private fun still(index: Int): Bitmap = stillCache.getOrPutBounded(index) {
            val photo = photo(index)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            draw { canvas, _, _ -> canvas.drawBitmap(photo, 0f, 0f, paint) }
        }

        private fun draw(content: (Canvas, Int, Int) -> Unit): Bitmap {
            val format = if (isOpaque) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            return Bitmap.createBitmap(width, height, format).also {
                frame.draw(Canvas(it), width, height, content)
            }
        }

        private fun rendererFor(index: Int): TransitionRenderer {
            renderer?.let { current ->
                if (rendererIndex == index || !TransitionRendererFactory.usesSeed(config.effect)) return current
            }
            return TransitionRendererFactory.create(config.effect, seed = index.toLong()).also {
                renderer = it
                rendererIndex = index
            }
        }

        private fun photo(index: Int): Bitmap = photoCache.getOrPutBounded(index) {
            val window = FrameRenderer.windowFor(config.frameStyle, width, height)
            runBlocking { processor.loadPhoto(photos[index], window.width, window.height, config.photoFilter) }
        }

        private fun LinkedHashMap<Int, Bitmap>.getOrPutBounded(key: Int, create: () -> Bitmap): Bitmap {
            this[key]?.let { return it }
            val value = create()
            this[key] = value
            // Dropped rather than recycled: the launcher may still be receiving one of these.
            while (size > 3) remove(keys.first())
            return value
        }

        private fun frameView(bitmap: Bitmap) = RemoteViews(packageName, R.layout.widget_frame_item).apply {
            setImageViewBitmap(R.id.frame_image, bitmap)
        }

        override fun getLoadingView(): RemoteViews =
            synchronized(frames) { lastShown }?.let(::frameView)
                ?: RemoteViews(packageName, R.layout.widget_frame_item).apply {
                    setImageViewResource(R.id.frame_image, R.drawable.widget_placeholder)
                }

        override fun getViewTypeCount(): Int = 1
        override fun getItemId(position: Int): Long = position.toLong()
        override fun hasStableIds(): Boolean = true

        override fun onDestroy() {
            stopPrefetching()
            synchronized(frames) {
                frames.clear()
                lastShown = null
            }
        }
    }

    companion object {
        const val EXTRA_START_INDEX = "start_index"
        private const val TAG = "MorphyWidget"

        // The launcher keeps at most 2 MB of frames per widget. These sizes leave it about twenty
        // to buffer; larger ones are evicted before they are shown and the widget stutters.
        private const val MAX_FRAME_PX = 160f
        private const val MAX_OPAQUE_FRAME_PX = 224f
        private const val LOOKAHEAD = 45
        private const val MAX_FRAMES = 60
    }
}
