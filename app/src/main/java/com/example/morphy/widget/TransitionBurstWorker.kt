package com.example.morphy.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.morphy.data.ImageProcessor
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.RotationInterval

class TransitionBurstWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val direction = inputData.getInt(KEY_DIRECTION, WidgetScheduler.DIRECTION_NEXT)
        val widgetId = inputData.getInt(KEY_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return Result.failure()
        }

        val staticOnly = inputData.getBoolean(KEY_STATIC_ONLY, false)

        val repo = WidgetPreferencesRepository.getInstance(applicationContext)
        val config = repo.getWidgetConfig(widgetId) ?: run {
            val studio = repo.getStudioConfig()
            val fallback = studio.copy(widgetId = widgetId, currentIndex = 0)
            repo.saveWidgetConfig(fallback)
            WidgetScheduler.apply(applicationContext, fallback)
            return Result.success()
        }

        // Skipping an unseen change saves power, but a rare one has to happen whenever it comes due.
        if (direction == WidgetScheduler.DIRECTION_BATCH &&
            config.rotation == RotationInterval.QUARTER_HOUR &&
            !applicationContext.getSystemService(PowerManager::class.java).isInteractive
        ) {
            return Result.success()
        }

        val uris = config.displayPhotos()
        if (uris.isEmpty()) {
            val manager = AppWidgetManager.getInstance(applicationContext)
            manager.updateAppWidget(widgetId, MorphyWidgetProvider.buildStaticRemoteViews(applicationContext, widgetId, null))
            return Result.success()
        }
        val count = uris.size
        val currentIdx = ((config.currentIndex % count) + count) % count
        val targetIdx = if (count == 1 || staticOnly || direction == WidgetScheduler.DIRECTION_NONE) {
            currentIdx
        } else {
            val advance = if (direction == WidgetScheduler.DIRECTION_BATCH) {
                1
            } else direction
            Math.floorMod(currentIdx + advance, count)
        }

        val appWidgetManager = AppWidgetManager.getInstance(applicationContext)
        val widgetOptions = appWidgetManager.getAppWidgetOptions(widgetId)
        val processor = ImageProcessor(applicationContext)

        val views = if (!config.isAnimated || staticOnly || count == 1) {
            val (width, height) = processor.resolveWidgetDimensions(widgetOptions)
            val bitmap = processor.loadAndFramePhoto(uris[targetIdx], width, height,
                config.frameStyle, config.photoFilter)
            MorphyWidgetProvider.buildStaticRemoteViews(applicationContext, widgetId, bitmap)
        } else {
            MorphyWidgetProvider.buildStreamingRemoteViews(applicationContext, widgetId, targetIdx)
        }

        appWidgetManager.updateAppWidget(widgetId, views)
        MorphyWidgetProvider.clearLegacyFrames(applicationContext, widgetId)
        repo.updateCurrentIndex(widgetId, targetIdx)
        return Result.success()
    }

    companion object {
        const val KEY_WIDGET_ID = "widget_id"
        const val KEY_DIRECTION = "direction"
        const val KEY_STATIC_ONLY = "static_only"

    }
}
