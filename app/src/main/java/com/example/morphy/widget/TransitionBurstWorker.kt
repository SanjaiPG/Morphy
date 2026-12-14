package com.example.morphy.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.morphy.data.ImageProcessor
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig

class TransitionBurstWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val direction = inputData.getInt(KEY_DIRECTION, WidgetScheduler.DIRECTION_NEXT)
        if (direction == WidgetScheduler.DIRECTION_BATCH &&
            !applicationContext.getSystemService(PowerManager::class.java).isInteractive) {
            return Result.success()
        }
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
            fallback
        }

        val uris = config.orderedPhotos().ifEmpty { WidgetConfig.SAMPLE_URIS }
        if (config.bucketId != null && config.photoUris.isEmpty()) {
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

        val plain = config.effect == com.example.morphy.domain.model.TransitionEffect.PHOTO
        val views = if (plain || staticOnly || count == 1) {
            val (width, height) = processor.resolveWidgetDimensions(widgetOptions)
            val bitmap = processor.loadAndFramePhoto(uris[targetIdx], width, height,
                config.frameStyle, config.photoFilter)
            MorphyWidgetProvider.buildStaticRemoteViews(applicationContext, widgetId, bitmap)
        } else {
            MorphyWidgetProvider.buildStreamingRemoteViews(applicationContext, widgetId,
                targetIdx, config.interval)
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
