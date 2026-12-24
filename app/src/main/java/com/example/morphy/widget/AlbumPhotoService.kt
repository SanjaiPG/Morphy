package com.example.morphy.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.morphy.R
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import kotlinx.coroutines.runBlocking
import kotlin.math.max

/** Supplies photos one at a time before Android 12, which cannot carry a list inside a widget update. */
class AlbumPhotoService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        PhotoFactory(intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID))

    private inner class PhotoFactory(private val widgetId: Int) : RemoteViewsFactory {
        private var config = WidgetConfig(widgetId)
        private var photos: List<String> = emptyList()
        private var size = PhotoBatch(1, 1, 1)

        override fun onCreate() = Unit

        override fun onDataSetChanged() {
            config = runBlocking {
                WidgetPreferencesRepository.getInstance(applicationContext).getWidgetConfig(widgetId)
            } ?: WidgetConfig(widgetId)
            photos = config.displayPhotos()
            val full = WidgetUpdater.batchFor(applicationContext, config, available = 1)
            // These launchers buffer 2 MB, which has to hold the photo on show and the next one.
            val scale = minOf(1f, LEGACY_MAX_SIDE / max(full.width, full.height))
            size = PhotoBatch(1, (full.width * scale).toInt().coerceAtLeast(1), (full.height * scale).toInt().coerceAtLeast(1))
        }

        override fun getCount(): Int = photos.size

        override fun getViewAt(position: Int): RemoteViews? {
            if (position !in photos.indices) return null
            val index = Math.floorMod(config.currentIndex + position, photos.size)
            val photo = runBlocking { WidgetUpdater.load(applicationContext, config, photos[index], size) }
            return WidgetUpdater.item(applicationContext, Motion.of(config.effect), photo)
        }

        // Empty on purpose: a placeholder picture here would blink between photos.
        override fun getLoadingView() = RemoteViews(packageName, R.layout.item_glide)
        override fun getViewTypeCount(): Int = 2
        override fun getItemId(position: Int): Long = position.toLong()
        override fun hasStableIds(): Boolean = true
        override fun onDestroy() = Unit
    }

    private companion object {
        const val LEGACY_MAX_SIDE = 440f
    }
}
