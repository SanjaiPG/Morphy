package com.example.morphy.data

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import androidx.core.graphics.withSave
import androidx.exifinterface.media.ExifInterface
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

class ImageProcessor(context: Context) {

    private val appContext = context.applicationContext
    private val imageLoader = appContext.imageLoader

    fun resolveWidgetDimensions(options: Bundle?): Pair<Int, Int> {
        return resolveConstrainedDimensions(options, MIN_WIDGET_SIZE, MAX_WIDGET_SIZE, DEFAULT_WIDGET_SIZE)
    }

    fun resolveFlipperDimensions(options: Bundle?): Pair<Int, Int> {
        return resolveConstrainedDimensions(options, MIN_FLIPPER_SIZE, MAX_FLIPPER_SIZE, DEFAULT_FLIPPER_SIZE)
    }

    private fun resolveConstrainedDimensions(
        options: Bundle?,
        minSize: Int,
        maxSize: Int,
        defaultSize: Int
    ): Pair<Int, Int> {
        if (options == null) return defaultSize to defaultSize
        val density = appContext.resources.displayMetrics.density
        val landscape = appContext.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val widthOption = if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
        val heightOption = if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
        val maxWidthDp = options.getInt(widthOption, 0)
        val maxHeightDp = options.getInt(heightOption, 0)
        if (maxWidthDp <= 0 || maxHeightDp <= 0) {
            return defaultSize to defaultSize
        }
        val rawWidthPx = (maxWidthDp * density).toInt()
        val rawHeightPx = (maxHeightDp * density).toInt()
        val maxDim = max(rawWidthPx, rawHeightPx).coerceIn(minSize, maxSize)
        val scale = maxDim.toFloat() / max(rawWidthPx, rawHeightPx).coerceAtLeast(1)
        val targetW = (rawWidthPx * scale).toInt().coerceIn(1, maxSize)
        val targetH = (rawHeightPx * scale).toInt().coerceIn(1, maxSize)
        return targetW to targetH
    }

    suspend fun loadAndFramePhoto(
        uriString: String,
        targetWidth: Int,
        targetHeight: Int,
        frameStyle: FrameStyle,
        photoFilter: PhotoFilter
    ): Bitmap = withContext(Dispatchers.IO) {
        val rawBitmap = loadSourceBitmap(uriString, targetWidth, targetHeight)
        val framed = applyFrameAndFilter(
            source = rawBitmap,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            frameStyle = frameStyle,
            photoFilter = photoFilter
        )
        if (rawBitmap !== framed && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }
        framed
    }

    private suspend fun loadSourceBitmap(
        uriString: String,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap {
        if (uriString.startsWith("sample://")) {
            return generateSamplePhoto(uriString, targetWidth, targetHeight)
        }

        val uri = Uri.parse(uriString)
        val request = ImageRequest.Builder(appContext)
            .data(uri)
            .size(targetWidth, targetHeight)
            .scale(Scale.FILL)
            .diskCachePolicy(coil.request.CachePolicy.DISABLED)
            .allowHardware(false)
            .build()

        val result = runCatching { imageLoader.execute(request) }.getOrNull()
        val drawableBitmap = (result as? SuccessResult)?.drawable as? BitmapDrawable
        if (drawableBitmap?.bitmap != null) {
            val bmp = drawableBitmap.bitmap
            return bmp.copy(Bitmap.Config.ARGB_8888, false)
        }

        // Fallback via ContentResolver + BitmapFactory with EXIF orientation
        return decodeViaContentResolver(uri, targetWidth, targetHeight)
            ?: generateSamplePhoto("sample://aurora", targetWidth, targetHeight)
    }

    private fun decodeViaContentResolver(
        uri: Uri,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var inSampleSize = 1
            while (
                boundsOpts.outWidth / (inSampleSize * 2) >= targetWidth &&
                boundsOpts.outHeight / (inSampleSize * 2) >= targetHeight
            ) {
                inSampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val rotationDegrees = readExifRotation(uri)
            if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                val rotated = Bitmap.createBitmap(
                    decoded,
                    0,
                    0,
                    decoded.width,
                    decoded.height,
                    matrix,
                    true
                )
                if (rotated !== decoded) decoded.recycle()
                rotated
            } else {
                decoded
            }
        }.getOrNull()
    }

    private fun readExifRotation(uri: Uri): Float {
        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
    }

    private fun applyFrameAndFilter(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        frameStyle: FrameStyle,
        photoFilter: PhotoFilter
    ): Bitmap {
        val output = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val filterPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = createColorFilter(photoFilter)
        }

        when (frameStyle) {
            FrameStyle.FULL_BLEED -> {
                drawCenterCroppedBitmap(
                    canvas = canvas,
                    source = source,
                    destRect = RectF(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat()),
                    paint = filterPaint
                )
            }

            FrameStyle.ROUNDED_SQUIRCLE -> {
                val destRect = RectF(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat())
                val radius = min(targetWidth, targetHeight) * 0.14f
                val clipPath = Path().apply {
                    addRoundRect(destRect, radius, radius, Path.Direction.CW)
                }
                canvas.withSave {
                    clipPath(clipPath)
                    drawCenterCroppedBitmap(
                        canvas = this,
                        source = source,
                        destRect = destRect,
                        paint = filterPaint
                    )
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, min(targetWidth, targetHeight) * 0.008f)
                    color = Color.argb(46, 255, 255, 255)
                }
                canvas.drawRoundRect(
                    RectF(
                        borderPaint.strokeWidth * 0.5f,
                        borderPaint.strokeWidth * 0.5f,
                        targetWidth - borderPaint.strokeWidth * 0.5f,
                        targetHeight - borderPaint.strokeWidth * 0.5f
                    ),
                    radius,
                    radius,
                    borderPaint
                )
            }

        }
        return output
    }

    private fun drawCenterCroppedBitmap(
        canvas: Canvas,
        source: Bitmap,
        destRect: RectF,
        paint: Paint
    ) {
        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)
        val dstW = destRect.width().coerceAtLeast(1f)
        val dstH = destRect.height().coerceAtLeast(1f)

        val scale = max(dstW / srcW, dstH / srcH)
        val dx = destRect.left + (dstW - srcW * scale) * 0.5f
        val dy = destRect.top + (dstH - srcH * scale) * 0.5f

        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        canvas.withSave {
            clipRect(destRect)
            drawBitmap(source, matrix, paint)
        }
    }

    private fun createColorFilter(photoFilter: PhotoFilter): ColorMatrixColorFilter? {
        return when (photoFilter) {
            PhotoFilter.ORIGINAL -> null

            PhotoFilter.MONOCHROME_BW -> {
                val cm = ColorMatrix().apply { setSaturation(0f) }
                val contrast = ColorMatrix(
                    floatArrayOf(
                        1.15f, 0f, 0f, 0f, -16f,
                        0f, 1.15f, 0f, 0f, -16f,
                        0f, 0f, 1.15f, 0f, -16f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(contrast)
                ColorMatrixColorFilter(cm)
            }

            PhotoFilter.VINTAGE_SEPIA -> {
                val cm = ColorMatrix(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                ColorMatrixColorFilter(cm)
            }

            PhotoFilter.FILM_CONTRAST -> {
                val cm = ColorMatrix(
                    floatArrayOf(
                        1.22f, 0.04f, -0.02f, 0f, -14f,
                        0.02f, 1.16f, 0.02f, 0f, -10f,
                        -0.02f, 0.04f, 1.18f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                ColorMatrixColorFilter(cm)
            }
        }
    }

    private fun generateSamplePhoto(uriString: String, width: Int, height: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val w = width.toFloat()
        val h = height.toFloat()

        when (uriString) {
            "sample://sunset" -> {
                val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h,
                        intArrayOf(
                            Color.rgb(34, 24, 68),
                            Color.rgb(176, 68, 92),
                            Color.rgb(245, 162, 74)
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, sky)

                val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.62f, h * 0.44f, w * 0.32f,
                        intArrayOf(
                            Color.argb(240, 255, 240, 180),
                            Color.argb(110, 255, 175, 95),
                            Color.argb(0, 255, 120, 80)
                        ),
                        floatArrayOf(0f, 0.4f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(w * 0.62f, h * 0.44f, w * 0.32f, sun)

                val ridge1 = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, h * 0.66f)
                    lineTo(w * 0.28f, h * 0.54f)
                    lineTo(w * 0.58f, h * 0.69f)
                    lineTo(w * 0.85f, h * 0.57f)
                    lineTo(w, h * 0.64f)
                    lineTo(w, h)
                    close()
                }
                canvas.drawPath(ridge1, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(52, 26, 48)
                })
            }

            "sample://alpine" -> {
                val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(
                            Color.rgb(22, 54, 72),
                            Color.rgb(74, 134, 152),
                            Color.rgb(212, 228, 224)
                        ),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, sky)

                val peak = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, h * 0.68f)
                    lineTo(w * 0.35f, h * 0.34f)
                    lineTo(w * 0.62f, h * 0.56f)
                    lineTo(w * 0.82f, h * 0.40f)
                    lineTo(w, h * 0.62f)
                    lineTo(w, h)
                    close()
                }
                canvas.drawPath(peak, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(34, 58, 74)
                })

                val foreground = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, h * 0.78f)
                    cubicTo(w * 0.3f, h * 0.70f, w * 0.65f, h * 0.85f, w, h * 0.74f)
                    lineTo(w, h)
                    close()
                }
                canvas.drawPath(foreground, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(18, 36, 44)
                })
            }

            else -> {
                // sample://aurora
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, w * 0.4f, h,
                        intArrayOf(
                            Color.rgb(10, 22, 46),
                            Color.rgb(22, 68, 92),
                            Color.rgb(18, 36, 56)
                        ),
                        floatArrayOf(0f, 0.52f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, bg)

                val ribbon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.48f, h * 0.38f, w * 0.55f,
                        intArrayOf(
                            Color.argb(210, 88, 244, 198),
                            Color.argb(120, 72, 168, 240),
                            Color.argb(0, 24, 54, 96)
                        ),
                        floatArrayOf(0f, 0.48f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(w * 0.48f, h * 0.38f, w * 0.55f, ribbon)

                val hills = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, h * 0.72f)
                    cubicTo(w * 0.32f, h * 0.58f, w * 0.68f, h * 0.78f, w, h * 0.65f)
                    lineTo(w, h)
                    close()
                }
                canvas.drawPath(hills, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(11, 20, 32)
                })
            }
        }
        return bmp
    }

    companion object {
        const val DEFAULT_WIDGET_SIZE = 540
        private const val MIN_WIDGET_SIZE = 320
        private const val MAX_WIDGET_SIZE = 720

        private const val DEFAULT_FLIPPER_SIZE = 380
        private const val MIN_FLIPPER_SIZE = 280
        private const val MAX_FLIPPER_SIZE = 420
    }
}
