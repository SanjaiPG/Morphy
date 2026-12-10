package com.example.morphy.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import com.example.morphy.R
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.WidgetConfigActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

class MorphyWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == ACTION_NEXT_PHOTO || action == ACTION_PREV_PHOTO) {
            val widgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val direction = if (action == ACTION_NEXT_PHOTO) {
                    WidgetScheduler.DIRECTION_NEXT
                } else {
                    WidgetScheduler.DIRECTION_PREV
                }
                WidgetScheduler.triggerTransitionNow(
                    context = context,
                    widgetId = widgetId,
                    direction = direction,
                    staticOnly = false
                )
            }
        } else if (action == ACTION_WIDGET_PINNED) {
            val widgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val pendingResult = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = WidgetPreferencesRepository.getInstance(appContext)
                        val config = repo.getWidgetConfig(widgetId) ?: run {
                            val studio = repo.getStudioConfig()
                            val newConfig = studio.copy(widgetId = widgetId, currentIndex = 0)
                            repo.saveWidgetConfig(newConfig)
                            newConfig
                        }
                        val photoCount = config.photoUris.ifEmpty { WidgetConfig.SAMPLE_URIS }.size
                        WidgetScheduler.schedulePeriodic(appContext, widgetId, config.interval, photoCount)
                        WidgetScheduler.triggerTransitionNow(
                            context = appContext,
                            widgetId = widgetId,
                            direction = WidgetScheduler.DIRECTION_NONE,
                            staticOnly = false
                        )
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            // Ensure a valid RemoteViews & tap zones are registered immediately
            val initialViews = buildStaticRemoteViews(context, widgetId, imageUri = null)
            appWidgetManager.updateAppWidget(widgetId, initialViews)

            WidgetScheduler.triggerTransitionNow(
                context = context,
                widgetId = widgetId,
                direction = WidgetScheduler.DIRECTION_NONE,
                staticOnly = false
            )
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        WidgetScheduler.triggerTransitionNow(
            context = context,
            widgetId = appWidgetId,
            direction = WidgetScheduler.DIRECTION_NONE,
            staticOnly = false
        )
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = WidgetPreferencesRepository.getInstance(appContext)
                val staticDir = File(appContext.filesDir, STATIC_DIR_NAME)
                val burstDir = File(appContext.cacheDir, BURST_DIR_NAME)
                for (widgetId in appWidgetIds) {
                    WidgetScheduler.cancelWidgetWork(appContext, widgetId)
                    repo.deleteWidgetConfig(widgetId)
                    if (staticDir.exists()) {
                        staticDir.listFiles { file ->
                            file.name.startsWith("static_${widgetId}_")
                        }?.forEach { it.delete() }
                    }
                    if (burstDir.exists()) {
                        burstDir.listFiles { file ->
                            file.name.startsWith("b_${widgetId}_")
                        }?.forEach { it.delete() }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_NEXT_PHOTO = "com.example.morphy.ACTION_NEXT_PHOTO"
        const val ACTION_PREV_PHOTO = "com.example.morphy.ACTION_PREV_PHOTO"
        const val ACTION_WIDGET_PINNED = "com.example.morphy.ACTION_WIDGET_PINNED"
        const val STATIC_DIR_NAME = "widget_static"
        const val BURST_DIR_NAME = "widget_burst"

        fun buildStaticRemoteViews(
            context: Context,
            widgetId: Int,
            imageUri: Uri?
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_static)
            if (imageUri != null) {
                views.setImageViewUri(R.id.static_image, imageUri)
            } else {
                views.setImageViewResource(R.id.static_image, R.drawable.widget_placeholder)
            }
            bindTapZones(context, widgetId, views)
            return views
        }

        fun buildFlipperRemoteViews(
            context: Context,
            widgetId: Int,
            frameUris: List<Uri>,
            flipIntervalMs: Int
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_flipper)
            views.removeAllViews(R.id.transition_flipper)
            views.setInt(R.id.transition_flipper, "setFlipInterval", flipIntervalMs)
            for (uri in frameUris) {
                val itemView = RemoteViews(context.packageName, R.layout.widget_frame_item)
                itemView.setImageViewUri(R.id.frame_image, uri)
                views.addView(R.id.transition_flipper, itemView)
            }
            bindTapZones(context, widgetId, views)
            return views
        }

        private fun bindTapZones(context: Context, widgetId: Int, views: RemoteViews) {
            val prevIntent = Intent(context, MorphyWidgetProvider::class.java).apply {
                action = ACTION_PREV_PHOTO
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            }
            val prevPendingIntent = PendingIntent.getBroadcast(
                context,
                widgetId * 10 + 1,
                prevIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.zone_prev, prevPendingIntent)

            val configIntent = Intent(context, WidgetConfigActivity::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val configPendingIntent = PendingIntent.getActivity(
                context,
                widgetId * 10 + 2,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.zone_config, configPendingIntent)

            val nextIntent = Intent(context, MorphyWidgetProvider::class.java).apply {
                action = ACTION_NEXT_PHOTO
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            }
            val nextPendingIntent = PendingIntent.getBroadcast(
                context,
                widgetId * 10 + 3,
                nextIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.zone_next, nextPendingIntent)
        }
    }
}
