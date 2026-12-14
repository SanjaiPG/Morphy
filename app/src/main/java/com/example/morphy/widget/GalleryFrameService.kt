package com.example.morphy.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.PowerManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.morphy.R
import com.example.morphy.data.ImageProcessor
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.render.TransitionRendererFactory
import kotlinx.coroutines.runBlocking

class GalleryFrameService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return FrameFactory(intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1),
            intent.getIntExtra(EXTRA_START_INDEX, 0))
    }

    private inner class FrameFactory(private val widgetId: Int, private val startIndex: Int) : RemoteViewsFactory {
        private var config = WidgetConfig(widgetId)
        private var photos: List<String> = emptyList()
        private var width = 160
        private var height = 160
        private val cache = LinkedHashMap<Int, Bitmap>(4, .75f, true)
        private val frames = LinkedHashMap<Int, Bitmap>(32, .75f, true)
        private val powerManager = getSystemService(PowerManager::class.java)
        @Volatile private var active = true
        @Volatile private var generation = 0
        @Volatile private var requestedThrough = 0
        private var nextToPrepare = 0
        private var prefetchThread: Thread? = null
        private var lastVisibleFrame: Bitmap? = null
        private val processor = ImageProcessor(applicationContext)

        override fun onCreate() = onDataSetChanged()

        override fun onDataSetChanged() {
            synchronized(this) {
                cache.values.forEach(Bitmap::recycle)
                cache.clear()
                frames.clear()
                lastVisibleFrame = null
                generation++
                active = true
                nextToPrepare = 0
                requestedThrough = 45
                config = runBlocking { WidgetPreferencesRepository.getInstance(applicationContext).getWidgetConfig(widgetId) }
                    ?: WidgetConfig(widgetId)
                photos = config.orderedPhotos().ifEmpty {
                    if (config.bucketId == null) WidgetConfig.SAMPLE_URIS else emptyList()
                }
                val options = AppWidgetManager.getInstance(applicationContext).getAppWidgetOptions(widgetId)
                val dimensions = processor.resolveFlipperDimensions(options)
                val display = resources.displayMetrics
                val scale = minOf(1f, 160f / dimensions.first, 160f / dimensions.second, display.widthPixels.toFloat() / dimensions.first,
                    display.heightPixels.toFloat() / dimensions.second)
                width = (dimensions.first * scale).toInt().coerceAtLeast(1)
                height = (dimensions.second * scale).toInt().coerceAtLeast(1)
            }
            val currentGeneration = generation
            prefetchThread = Thread {
                while (active && generation == currentGeneration) {
                    if (powerManager.isInteractive && nextToPrepare <= requestedThrough && nextToPrepare < count) {
                        synchronized(this) {
                            if (active && generation == currentGeneration && !frames.containsKey(nextToPrepare)) {
                                try {
                                    render(nextToPrepare)
                                } catch (error: RuntimeException) {
                                    android.util.Log.w("MorphyWidget", "Frame preparation failed", error)
                                }
                            }
                            nextToPrepare++
                        }
                    } else {
                        try { Thread.sleep(40) } catch (_: InterruptedException) { break }
                    }
                }
            }.apply { isDaemon = true; start() }
        }

        override fun getCount(): Int = photos.size * config.interval.transitionFrames

        override fun getViewAt(position: Int): RemoteViews? = synchronized(this) {
            if (photos.isEmpty() || position !in 0 until count) return@synchronized null
            requestedThrough = minOf(count - 1, position + 45)
            val frame = try {
                frames[position] ?: render(position)
            } catch (error: RuntimeException) {
                android.util.Log.w("MorphyWidget", "Frame loading failed", error)
                return@synchronized getLoadingView()
            }
            lastVisibleFrame = frame
            RemoteViews(packageName, R.layout.widget_frame_item).apply {
                setImageViewBitmap(R.id.frame_image, frame)
            }
        }

        private fun render(position: Int): Bitmap {
            val steps = config.interval.transitionFrames
            val photoOffset = position / steps
            val step = position % steps
            val sourceIndex = Math.floorMod(startIndex + photoOffset, photos.size)
            val source = photo(sourceIndex)
            val frame = if (step == 0) source else {
                val next = photo((sourceIndex + 1) % photos.size)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                    val renderer = TransitionRendererFactory.create(config.effect,
                        resources.displayMetrics.density, sourceIndex.toLong())
                    renderer.renderFrame(Canvas(bitmap), source, next, step.toFloat() / steps)
                }
            }
            frames[position] = frame
            if (frames.size > 50) frames.remove(frames.keys.first())
            return frame
        }

        private fun photo(index: Int): Bitmap {
            cache[index]?.let { return it }
            val bitmap = runBlocking {
                processor.loadAndFramePhoto(photos[index], width, height,
                    config.frameStyle, config.photoFilter)
            }
            cache[index] = bitmap
            if (cache.size > 3) {
                val oldest = cache.entries.iterator()
                oldest.next()
                oldest.remove()
                // Keep the last few decoded photos for adjacent transition frames.
            }
            return bitmap
        }

        override fun getLoadingView(): RemoteViews = synchronized(this) {
            RemoteViews(packageName, R.layout.widget_frame_item).apply {
                val previous = lastVisibleFrame
                if (previous != null) setImageViewBitmap(R.id.frame_image, previous)
                else setImageViewResource(R.id.frame_image, R.drawable.widget_placeholder)
            }
        }
        override fun getViewTypeCount(): Int = 1
        override fun getItemId(position: Int): Long = position.toLong()
        override fun hasStableIds(): Boolean = true
        override fun onDestroy() {
            active = false
            generation++
            synchronized(this) {
                cache.values.forEach(Bitmap::recycle)
                cache.clear()
            }
        }
    }

    companion object {
        const val EXTRA_START_INDEX = "start_index"
    }
}
