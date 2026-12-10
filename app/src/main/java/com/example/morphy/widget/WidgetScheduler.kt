package com.example.morphy.widget

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.WidgetConfig
import java.util.concurrent.TimeUnit

object WidgetScheduler {

    const val DIRECTION_PREV = -1
    const val DIRECTION_NONE = 0
    const val DIRECTION_NEXT = 1

    private fun periodicWorkName(widgetId: Int) = "morphy_periodic_$widgetId"
    private fun burstWorkName(widgetId: Int) = "morphy_burst_$widgetId"

    fun schedulePeriodic(
        context: Context,
        widgetId: Int,
        interval: RefreshInterval,
        photoCount: Int = WidgetConfig.SAMPLE_URIS.size
    ) {
        val wm = WorkManager.getInstance(context.applicationContext)
        // ViewFlipper already cycles continuously on-screen for <= 3 photos.
        // For larger albums (> 3 photos), rotate the active 3-photo window periodically.
        if (photoCount <= WidgetConfig.MAX_FLIPPER_LOOP_PHOTOS) {
            wm.cancelUniqueWork(periodicWorkName(widgetId))
            return
        }

        val inputData = Data.Builder()
            .putInt(TransitionBurstWorker.KEY_WIDGET_ID, widgetId)
            .putInt(TransitionBurstWorker.KEY_DIRECTION, DIRECTION_NEXT)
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
