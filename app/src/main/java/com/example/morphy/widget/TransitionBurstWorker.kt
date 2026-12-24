package com.example.morphy.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.RotationInterval

/** Moves a widget on through its album. The name is kept because work scheduled by older versions refers to it. */
class TransitionBurstWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val widgetId = inputData.getInt(KEY_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val config = WidgetPreferencesRepository.getInstance(applicationContext).getWidgetConfig(widgetId)
            ?: return Result.success()
        // Skipping an unseen change saves power, but a rare one has to happen whenever it comes due.
        val frequent = config.isAnimated || config.rotation == RotationInterval.QUARTER_HOUR
        if (frequent && !applicationContext.getSystemService(PowerManager::class.java).isInteractive) {
            return Result.success()
        }
        WidgetUpdater.rotate(applicationContext, widgetId)
        return Result.success()
    }

    companion object {
        const val KEY_WIDGET_ID = "widget_id"
    }
}
