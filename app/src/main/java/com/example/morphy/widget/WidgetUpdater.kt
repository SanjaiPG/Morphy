package com.example.morphy.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.morphy.R
import com.example.morphy.data.ImageProcessor
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.RotationInterval
import com.example.morphy.domain.model.WidgetConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Draws widgets. An animated widget is sent a handful of full-resolution photos once; the launcher
 * then animates between them by itself, with no further work from this app.
 */
object WidgetUpdater {
    private const val STAMPS = "widget_stamps"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val locks = ConcurrentHashMap<Int, Mutex>()

    fun stepSoon(context: Context, widgetId: Int, forward: Boolean) {
        val app = context.applicationContext
        scope.launch { step(app, widgetId, forward) }
    }

    /** Redraws a widget and brings its automatic photo changes in line with its settings. */
    suspend fun apply(context: Context, widgetId: Int) = locked(widgetId) {
        val config = configFor(context, widgetId)
        schedule(context, config)
        draw(context, config)
    }

    /**
     * Android repeats its update broadcast for many reasons, starting and finishing background work
     * among them. Redrawing for each is what made widgets blink, so only real changes get through.
     */
    suspend fun applyIfStale(context: Context, widgetId: Int) {
        if (stamps(context).getString("$widgetId", null) != stampFor(context, widgetId)) apply(context, widgetId)
    }

    /** [shown] is the photo that was tapped; an animated widget moves on without telling this app. */
    suspend fun step(context: Context, widgetId: Int, forward: Boolean, shown: Int? = null) = locked(widgetId) {
        val config = configFor(context, widgetId)
        val size = config.displayPhotos().size
        if (size < 2) return@locked
        val from = Math.floorMod(shown ?: config.currentIndex, size)
        advance(context, config.copy(currentIndex = from), if (forward) 1 else -1, from)
    }

    /** The timed change: the next still, or the next part of the album for an animated loop. */
    suspend fun rotate(context: Context, widgetId: Int) = locked(widgetId) {
        val config = configFor(context, widgetId)
        val photos = config.displayPhotos()
        if (!config.isAnimated) {
            if (photos.size > 1) advance(context, config, 1)
            return@locked
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || photos.isEmpty()) return@locked
        val batch = batchFor(context, config, photos.size)
        if (batch.count < photos.size) advance(context, config, batch.count)
    }

    fun forget(context: Context, widgetId: Int) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(widgetId))
        stamps(context).edit { remove("$widgetId").remove("alt$widgetId") }
    }

    private suspend fun advance(context: Context, config: WidgetConfig, by: Int, from: Int? = null) {
        val index = Math.floorMod(config.currentIndex + by, config.displayPhotos().size)
        WidgetPreferencesRepository.getInstance(context).updateCurrentIndex(config.widgetId, index)
        draw(context, config.copy(currentIndex = index), from)
    }

    /** Animated widgets play the change from photo [from] when it is given. */
    private suspend fun draw(context: Context, config: WidgetConfig, from: Int? = null) {
        val id = config.widgetId
        val stamp = stampFor(context, id)
        val photos = config.displayPhotos()
        val views = when {
            photos.isEmpty() -> RemoteViews(context.packageName, R.layout.widget_empty).apply {
                setTextViewText(R.id.empty_text, context.getString(R.string.widget_no_photos))
            }
            config.isAnimated && photos.size > 1 -> animated(context, config, photos, from)
            else -> still(context, config, photos)
        }
        MorphyWidgetProvider.bindTapZones(context, id, views)
        AppWidgetManager.getInstance(context).updateAppWidget(id, views)
        stamps(context).edit { putString("$id", stamp) }
    }

    private suspend fun still(context: Context, config: WidgetConfig, photos: List<String>): RemoteViews {
        val batch = batchFor(context, config, available = 1)
        val photo = load(context, config, photos[Math.floorMod(config.currentIndex, photos.size)], batch)
        return RemoteViews(context.packageName, R.layout.widget_static).apply {
            setImageViewBitmap(R.id.static_image, photo)
        }
    }

    private suspend fun animated(
        context: Context,
        config: WidgetConfig,
        photos: List<String>,
        from: Int?
    ): RemoteViews = coroutineScope {
        val motion = Motion.of(config.effect)
        val batch = batchFor(context, config, photos.size)
        // Reusing a layout would swap photos inside running views, which shows as a flash.
        val alternate = !stamps(context).getBoolean("alt${config.widgetId}", false)
        stamps(context).edit { putBoolean("alt${config.widgetId}", alternate) }
        val views = RemoteViews(context.packageName, if (alternate) motion.alternateLayout else motion.widgetLayout)
        val flipper = flipperId(config.interval)
        RefreshInterval.entries.forEach { pace ->
            val id = flipperId(pace)
            views.setViewVisibility(id, if (id == flipper) View.VISIBLE else View.GONE)
        }

        val order = loopOrder(Math.floorMod(config.currentIndex, photos.size), from, photos.size, batch.count)
        val loadable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) order else order.take(1)
        val loaded = loadable.map { async { load(context, config, photos[it], batch) } }.awaitAll()
        if (motion.inPieces) {
            views.setImageViewBitmap(R.id.base_photo, loaded.first())
            views.setViewVisibility(R.id.base_photo, View.VISIBLE)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Sent inside the update itself, so the launcher never has to wait for a photo.
            val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
            order.forEachIndexed { i, index ->
                val item = item(context, motion, loaded[i])
                item.setOnClickFillInIntent(R.id.item_prev, MorphyWidgetProvider.photoTap(index, forward = false))
                item.setOnClickFillInIntent(R.id.item_next, MorphyWidgetProvider.photoTap(index, forward = true))
                items.addItem(index.toLong(), item)
            }
            views.setRemoteAdapter(flipper, items.build())
            views.setPendingIntentTemplate(flipper, MorphyWidgetProvider.photoTapTemplate(context, config.widgetId))
            // These lie on top and would catch the taps meant for the photo.
            views.setViewVisibility(R.id.zone_prev, View.INVISIBLE)
            views.setViewVisibility(R.id.zone_next, View.INVISIBLE)
            if (from != null) views.setDisplayedChild(flipper, 1)
        } else {
            val intent = Intent(context, AlbumPhotoService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, config.widgetId)
                // Distinct per update; otherwise the launcher would keep the previous photos.
                .setData(Uri.parse("morphy://album/${config.widgetId}/${System.nanoTime()}"))
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(flipper, intent)
        }
        views
    }

    /** The photos of one loop, led by [from] so that the first change is the one the user asked for. */
    internal fun loopOrder(start: Int, from: Int?, size: Int, count: Int): List<Int> =
        (listOfNotNull(from) + List(size.coerceAtMost(count + 1)) { (start + it) % size }).distinct().take(count)

    fun item(context: Context, motion: Motion, photo: Bitmap) =
        RemoteViews(context.packageName, motion.itemLayout).apply {
            motion.cut(photo).forEachIndexed { i, piece -> setImageViewBitmap(Motion.PIECE_IDS[i], piece) }
        }

    suspend fun load(context: Context, config: WidgetConfig, uri: String, batch: PhotoBatch): Bitmap =
        ImageProcessor(context).loadAndFramePhoto(uri, batch.width, batch.height, config.frameStyle, config.photoFilter)

    fun batchFor(context: Context, config: WidgetConfig, available: Int): PhotoBatch {
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(config.widgetId)
        val (width, height) = ImageProcessor(context).widgetSize(options)
        val screen = context.resources.displayMetrics
        val inPieces = config.isAnimated && Motion.of(config.effect).inPieces
        return WidgetBudget.plan(
            width, height, available,
            maxPhotos = if (inPieces) 5 else 8,
            budget = WidgetBudget.bytes(screen.widthPixels, screen.heightPixels),
            spare = if (inPieces) 1 else 0
        )
    }

    private suspend fun configFor(context: Context, widgetId: Int): WidgetConfig {
        val repo = WidgetPreferencesRepository.getInstance(context)
        return repo.getWidgetConfig(widgetId)
            ?: repo.getStudioConfig().copy(widgetId = widgetId, currentIndex = 0).also { repo.saveWidgetConfig(it) }
    }

    private fun flipperId(pace: RefreshInterval) = when (pace) {
        RefreshInterval.FAST -> R.id.flipper_quick
        RefreshInterval.BALANCED -> R.id.flipper_steady
        RefreshInterval.RELAXED -> R.id.flipper_slow
    }

    private suspend fun locked(widgetId: Int, block: suspend () -> Unit) =
        locks.getOrPut(widgetId) { Mutex() }.withLock { block() }

    private fun stamps(context: Context) = context.getSharedPreferences(STAMPS, Context.MODE_PRIVATE)

    /** Changes when a drawn widget no longer matches its size, or was lost to a restart or app update. */
    private fun stampFor(context: Context, widgetId: Int): String {
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        val size = ImageProcessor(context).widgetSize(options)
        val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        return "$size/$boot/$installed"
    }

    private fun workName(widgetId: Int) = "morphy_periodic_$widgetId"

    private fun schedule(context: Context, config: WidgetConfig) {
        val work = WorkManager.getInstance(context)
        if (config.displayPhotos().size < 2) {
            work.cancelUniqueWork(workName(config.widgetId))
            return
        }
        val minutes = if (config.isAnimated) RotationInterval.QUARTER_HOUR.minutes else config.rotation.minutes
        val request = PeriodicWorkRequestBuilder<TransitionBurstWorker>(minutes, TimeUnit.MINUTES)
            .setInitialDelay(minutes, TimeUnit.MINUTES)
            .setInputData(Data.Builder().putInt(TransitionBurstWorker.KEY_WIDGET_ID, config.widgetId).build())
            .build()
        work.enqueueUniquePeriodicWork(workName(config.widgetId), ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
