package com.example.morphy.widget

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.morphy.domain.model.RotationInterval
import com.example.morphy.domain.model.WidgetConfig
import java.util.concurrent.TimeUnit

object WidgetScheduler {

    const val DIRECTION_PREV = -1
    const val DIRECTION_NONE = 0
    const val DIRECTION_BATCH = 3
    const val DIRECTION_NEXT = 1

    private fun periodicWorkName(widgetId: Int) = "morphy_periodic_$widgetId"
    private fun burstWorkName(widgetId: Int) = "morphy_burst_$widgetId"

    /** Redraws a widget whose settings changed and brings its automatic rotation in line with them. */
    fun apply(context: Context, config: WidgetConfig) {
        triggerTransitionNow(context, config.widgetId, DIRECTION_NONE)
        // Animated widgets loop by themselves; only stills need waking up to change.
        val photoCount = if (config.isAnimated) 1 else config.displayPhotos().size
        schedulePeriodic(context, config.widgetId, config.rotation, photoCount)
    }

    private fun schedulePeriodic(
        context: Context,
        widgetId: Int,
        interval: RotationInterval,
        photoCount: Int
    ) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (photoCount < 2) {
            wm.cancelUniqueWork(periodicWorkName(widgetId))
            return
        }

        val inputData = Data.Builder()
            .putInt(TransitionBurstWorker.KEY_WIDGET_ID, widgetId)
            .putInt(TransitionBurstWorker.KEY_DIRECTION, DIRECTION_BATCH)
            .putBoolean(TransitionBurstWorker.KEY_STATIC_ONLY, false)
            .build()

        val request = PeriodicWorkRequestBuilder<TransitionBurstWorker>(
            interval.minutes,
            TimeUnit.MINUTES
        )
            .setInitialDelay(interval.minutes, TimeUnit.MINUTES)
            .setInputData(inputData)
            .addTag(widgetTag(widgetId))
            .build()

        wm.enqueueUniquePeriodicWork(
            periodicWorkName(widgetId),
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerTransitionNow(
        context: Context,
        widgetId: Int,
        direction: Int = DIRECTION_NEXT,
        staticOnly: Boolean = false
    ) {
        val inputData = Data.Builder()
            .putInt(TransitionBurstWorker.KEY_WIDGET_ID, widgetId)
            .putInt(TransitionBurstWorker.KEY_DIRECTION, direction)
            .putBoolean(TransitionBurstWorker.KEY_STATIC_ONLY, staticOnly)
            .build()

        val request = OneTimeWorkRequestBuilder<TransitionBurstWorker>()
            .setInputData(inputData)
            .addTag(widgetTag(widgetId))
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            burstWorkName(widgetId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelWidgetWork(context: Context, widgetId: Int) {
        val wm = WorkManager.getInstance(context.applicationContext)
        wm.cancelUniqueWork(periodicWorkName(widgetId))
        wm.cancelUniqueWork(burstWorkName(widgetId))
    }

    private fun widgetTag(widgetId: Int) = "morphy_widget_$widgetId"
}
