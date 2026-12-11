package com.example.morphy.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.morphy.data.ImageProcessor
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.render.TransitionRendererFactory
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class TransitionBurstWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val widgetId = inputData.getInt(KEY_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return Result.failure()
        }

        val direction = inputData.getInt(KEY_DIRECTION, WidgetScheduler.DIRECTION_NEXT)
        val staticOnly = inputData.getBoolean(KEY_STATIC_ONLY, false)

        val repo = WidgetPreferencesRepository.getInstance(applicationContext)
        val config = repo.getWidgetConfig(widgetId) ?: run {
            val studio = repo.getStudioConfig()
            val fallback = studio.copy(widgetId = widgetId, currentIndex = 0)
            repo.saveWidgetConfig(fallback)
            fallback
        }

        val uris = config.photoUris.ifEmpty { WidgetConfig.SAMPLE_URIS }
        val count = uris.size
        val currentIdx = ((config.currentIndex % count) + count) % count
        val targetIdx = if (count == 1 || staticOnly || direction == WidgetScheduler.DIRECTION_NONE) {
            currentIdx
        } else {
            ((currentIdx + direction) % count + count) % count
        }

        val appWidgetManager = AppWidgetManager.getInstance(applicationContext)
        val widgetOptions = appWidgetManager.getAppWidgetOptions(widgetId)
        val processor = ImageProcessor(applicationContext)

        val authority = "${applicationContext.packageName}.fileprovider"
        val launcherPackages = resolveLauncherPackages()
        val burstId = UUID.randomUUID().toString().replace("-", "").take(10)

        val staticDir = File(applicationContext.filesDir, MorphyWidgetProvider.STATIC_DIR_NAME).apply {
            mkdirs()
        }
        val burstDir = File(applicationContext.cacheDir, MorphyWidgetProvider.BURST_DIR_NAME).apply {
            mkdirs()
        }

        // Single-photo or forced static refresh path
        if (count == 1 || staticOnly) {
            val (targetW, targetH) = processor.resolveWidgetDimensions(widgetOptions)
            val bitmap = processor.loadAndFramePhoto(
                uriString = uris[targetIdx],
                targetWidth = targetW,
                targetHeight = targetH,
                frameStyle = config.frameStyle,
                photoFilter = config.photoFilter,
                captionText = config.captionText,
                showExifDate = config.showExifDate
            )
            try {
                val staticFile = File(staticDir, "static_${widgetId}_${burstId}.webp")
                saveWebP(bitmap, staticFile, QUALITY)
                val staticUri = FileProvider.getUriForFile(applicationContext, authority, staticFile)
                grantLauncherReadPermission(launcherPackages, staticUri)

                val staticViews = MorphyWidgetProvider.buildStaticRemoteViews(
                    context = applicationContext,
                    widgetId = widgetId,
                    imageUri = staticUri
                )
                appWidgetManager.updateAppWidget(widgetId, staticViews)
                repo.updateCurrentIndex(widgetId, targetIdx)
                cleanupOldStaticFiles(staticDir, widgetId, keepFileName = staticFile.name)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            return Result.success()
        }

        // Multi-photo continuous ViewFlipper loop pipeline
        val (rawFlipW, rawFlipH) = processor.resolveFlipperDimensions(widgetOptions)
        val flipW = rawFlipW.coerceAtMost(320)
        val flipH = rawFlipH.coerceAtMost(320)
        val loopCount = count.coerceAtMost(WidgetConfig.MAX_FLIPPER_LOOP_PHOTOS)
        val loopIndices = buildList(loopCount) {
            when (direction) {
                WidgetScheduler.DIRECTION_PREV -> {
                    add(currentIdx)
                    add(targetIdx)
                    if (loopCount == 3) {
                        val third = (0 until count).firstOrNull { it != currentIdx && it != targetIdx }
                            ?: ((targetIdx - 1 + count) % count)
                        add(third)
                    }
                }
                else -> {
                    for (offset in 0 until loopCount) {
                        add((currentIdx + offset) % count)
                    }
                }
            }
        }

        val bitmaps = HashMap<Int, Bitmap>(loopIndices.size)
        val restingUris = HashMap<Int, Uri>(loopIndices.size)
        val frameBitmap = Bitmap.createBitmap(flipW, flipH, Bitmap.Config.ARGB_8888)

        try {
            for (idx in loopIndices) {
                if (!bitmaps.containsKey(idx)) {
                    bitmaps[idx] = processor.loadAndFramePhoto(
                        uriString = uris[idx],
                        targetWidth = flipW,
                        targetHeight = flipH,
                        frameStyle = config.frameStyle,
                        photoFilter = config.photoFilter,
                        captionText = config.captionText,
                        showExifDate = config.showExifDate
                    )
                }
            }

            val transitionFrames = config.interval.transitionFrames
            val holdFrames = config.interval.holdFrames
            val frameCanvas = Canvas(frameBitmap)
            val density = applicationContext.resources.displayMetrics.density
            val baseSeed = System.nanoTime()
            var fileCounter = 0

            val frameUris = ArrayList<Uri>(loopIndices.size * (transitionFrames + holdFrames))

            for (step in loopIndices.indices) {
                val idxA = loopIndices[step]
                val idxB = loopIndices[(step + 1) % loopIndices.size]
                val photoA = bitmaps.getValue(idxA)
                val photoB = bitmaps.getValue(idxB)

                val renderer = TransitionRendererFactory.create(
                    effect = config.effect,
                    density = density,
                    seed = baseSeed + step * 97L
                )

                // Eased intermediate morph frames for smooth acceleration & deceleration
                for (i in 1..transitionFrames) {
                    val linear = i.toFloat() / (transitionFrames + 1).toFloat()
                    val progress = easeInOutCubic(linear)
                    frameBitmap.eraseColor(0)
                    renderer.renderFrame(frameCanvas, photoA, photoB, progress)

                    val frameFile = File(burstDir, "b_${widgetId}_${burstId}_${fileCounter++}.webp")
                    saveWebP(frameBitmap, frameFile, QUALITY)
                    val uri = FileProvider.getUriForFile(applicationContext, authority, frameFile)
                    grantLauncherReadPermission(launcherPackages, uri)
                    frameUris.add(uri)
                }

                // Resting photoB URI reused for all hold copies of photoB
                val restingUri = restingUris.getOrPut(idxB) {
                    val holdFile = File(burstDir, "b_${widgetId}_${burstId}_hold_${idxB}.webp")
                    saveWebP(photoB, holdFile, QUALITY)
                    FileProvider.getUriForFile(applicationContext, authority, holdFile).also { uri ->
                        grantLauncherReadPermission(launcherPackages, uri)
                    }
                }
                repeat(holdFrames) {
                    frameUris.add(restingUri)
                }
            }

            val flipperViews = MorphyWidgetProvider.buildFlipperRemoteViews(
                context = applicationContext,
                widgetId = widgetId,
                frameUris = frameUris,
                flipIntervalMs = config.interval.flipIntervalMs
            )
            appWidgetManager.updateAppWidget(widgetId, flipperViews)
            repo.updateCurrentIndex(widgetId, targetIdx)

            delay(400L)
            cleanupOldBurstFiles(burstDir, widgetId, keepPrefix = "b_${widgetId}_${burstId}_")
        } finally {
            bitmaps.values.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            if (!frameBitmap.isRecycled) frameBitmap.recycle()
        }

        return Result.success()
    }

    private fun easeInOutCubic(t: Float): Float {
        return if (t < 0.5f) {
            4f * t * t * t
        } else {
            val f = -2f * t + 2f
            1f - (f * f * f) / 2f
        }
    }

    private fun saveWebP(bitmap: Bitmap, outFile: File, quality: Int) {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(format, quality, fos)
        }
    }

    private fun resolveLauncherPackages(): Set<String> {
        val packages = LinkedHashSet<String>()
        val pm = applicationContext.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

        val resolvedDefault = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        resolvedDefault?.activityInfo?.packageName?.let { packages.add(it) }

        val allHomeApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }
        allHomeApps.mapNotNull { it.activityInfo?.packageName }.forEach { packages.add(it) }

        packages.add("com.android.systemui")
        packages.remove("android")
        return packages
    }

    private fun grantLauncherReadPermission(launcherPackages: Set<String>, uri: Uri) {
        for (pkg in launcherPackages) {
            runCatching {
                applicationContext.grantUriPermission(
                    pkg,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    private fun cleanupOldStaticFiles(staticDir: File, widgetId: Int, keepFileName: String) {
        val prefix = "static_${widgetId}_"
        staticDir.listFiles { file ->
            file.name.startsWith(prefix) && file.name != keepFileName
        }?.forEach { it.delete() }
    }

    private fun cleanupOldBurstFiles(burstDir: File, widgetId: Int, keepPrefix: String?) {
        val widgetPrefix = "b_${widgetId}_"
        burstDir.listFiles { file ->
            file.name.startsWith(widgetPrefix) &&
                (keepPrefix == null || !file.name.startsWith(keepPrefix))
        }?.forEach { it.delete() }
    }

    companion object {
        const val KEY_WIDGET_ID = "widget_id"
        const val KEY_DIRECTION = "direction"
        const val KEY_STATIC_ONLY = "static_only"

        private const val QUALITY = 80
    }
}
