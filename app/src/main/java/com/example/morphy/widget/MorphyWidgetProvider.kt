package com.example.morphy.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.RemoteViews
import com.example.morphy.R
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.ui.WidgetConfigActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MorphyWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        when (intent.action) {
            ACTION_NEXT_PHOTO -> finishLater(context) { WidgetUpdater.step(it, widgetId, forward = true) }
            ACTION_PREV_PHOTO -> finishLater(context) { WidgetUpdater.step(it, widgetId, forward = false) }
            ACTION_PHOTO_TAPPED -> {
                val shown = intent.getIntExtra(EXTRA_SHOWN, -1).takeIf { it >= 0 }
                val forward = intent.getBooleanExtra(EXTRA_FORWARD, true)
                finishLater(context) { WidgetUpdater.step(it, widgetId, forward, shown) }
            }
            ACTION_WIDGET_PINNED -> finishLater(context) { WidgetUpdater.apply(it, widgetId) }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        finishLater(context) { app -> appWidgetIds.forEach { WidgetUpdater.applyIfStale(app, it) } }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        // Many launchers send this every time the home screen opens, usually with the same size.
        finishLater(context) { WidgetUpdater.applyIfStale(it, appWidgetId) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        finishLater(context) { app ->
            appWidgetIds.forEach {
                WidgetUpdater.forget(app, it)
                WidgetPreferencesRepository.getInstance(app).deleteWidgetConfig(it)
            }
        }
    }

    private fun finishLater(context: Context, work: suspend (Context) -> Unit) {
        // Null when this receiver is handed a second job for the same broadcast.
        val pending: PendingResult? = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                work(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A widget that misses one update is better than the whole app crashing.
                Log.w("MorphyWidget", "Widget update failed", e)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        const val ACTION_NEXT_PHOTO = "com.example.morphy.ACTION_NEXT_PHOTO"
        const val ACTION_PREV_PHOTO = "com.example.morphy.ACTION_PREV_PHOTO"
        const val ACTION_WIDGET_PINNED = "com.example.morphy.ACTION_WIDGET_PINNED"

        private const val ACTION_PHOTO_TAPPED = "com.example.morphy.ACTION_PHOTO_TAPPED"
        private const val EXTRA_SHOWN = "shown"
        private const val EXTRA_FORWARD = "forward"

        /** Shared by every photo of an animated widget; [photoTap] adds which photo and which way. */
        fun photoTapTemplate(context: Context, widgetId: Int): PendingIntent = PendingIntent.getBroadcast(
            context,
            widgetId * 10 + 4,
            Intent(context, MorphyWidgetProvider::class.java)
                .setAction(ACTION_PHOTO_TAPPED)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
            // Mutable because the launcher fills in the tapped photo.
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        fun photoTap(shown: Int, forward: Boolean): Intent =
            Intent().putExtra(EXTRA_SHOWN, shown).putExtra(EXTRA_FORWARD, forward)

        /** The edges change the photo and the middle opens the editor. */
        fun bindTapZones(context: Context, widgetId: Int, views: RemoteViews) {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            fun broadcast(action: String, code: Int) = PendingIntent.getBroadcast(
                context,
                widgetId * 10 + code,
                Intent(context, MorphyWidgetProvider::class.java)
                    .setAction(action)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
                flags
            )
            views.setOnClickPendingIntent(R.id.zone_prev, broadcast(ACTION_PREV_PHOTO, 1))
            views.setOnClickPendingIntent(R.id.zone_next, broadcast(ACTION_NEXT_PHOTO, 3))
            views.setOnClickPendingIntent(
                R.id.zone_config,
                PendingIntent.getActivity(
                    context,
                    widgetId * 10 + 2,
                    WidgetConfigActivity.intent(context, widgetId)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    flags
                )
            )
        }
    }
}
