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
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import androidx.exifinterface.media.ExifInterface
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.render.FrameRenderer
import com.example.morphy.render.drawPhoto
import com.example.morphy.render.photoPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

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

    /** The photo cropped to [width] x [height] with its filter applied, ready for a transition to use. */
    suspend fun loadPhoto(
        uriString: String,
        width: Int,
        height: Int,
        photoFilter: PhotoFilter
    ): Bitmap = withContext(Dispatchers.IO) {
        val source = loadSourceBitmap(uriString, width, height)
        if (photoFilter == PhotoFilter.ORIGINAL && source.width == width && source.height == height) {
            source.prepareToDraw()
            return@withContext source
        }
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = colorMatrixFor(photoFilter)?.let { ColorMatrixColorFilter(it) }
        }
        val scale = max(width / source.width.toFloat(), height / source.height.toFloat())
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate((width - source.width * scale) * 0.5f, (height - source.height * scale) * 0.5f)
        }
        Canvas(output).drawBitmap(source, matrix, paint)
        // Uploads ahead of the first draw, so swapping photos does not stall a frame.
        output.prepareToDraw()
        output
    }

    /** A finished still: photo, filter and frame. */
    suspend fun loadAndFramePhoto(
        uriString: String,
        targetWidth: Int,
        targetHeight: Int,
        frameStyle: FrameStyle,
        photoFilter: PhotoFilter
    ): Bitmap {
        val window = FrameRenderer.windowFor(frameStyle, targetWidth, targetHeight)
        val photo = loadPhoto(uriString, window.width, window.height, photoFilter)
        return withContext(Dispatchers.Default) { framePhoto(photo, targetWidth, targetHeight, frameStyle) }
    }

    fun framePhoto(photo: Bitmap, width: Int, height: Int, frameStyle: FrameStyle): Bitmap {
        if (frameStyle == FrameStyle.FULL_BLEED) return photo
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        FrameRenderer(frameStyle).draw(Canvas(output), width, height) { canvas, w, h ->
            canvas.drawPhoto(photo, w, h, photoPaint())
        }
        return output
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
            // Kept out of the shared cache so large frames do not push out the thumbnails.
            .memoryCachePolicy(coil.request.CachePolicy.DISABLED)
            .allowHardware(false)
            .build()

        val result = runCatching { imageLoader.execute(request) }.getOrNull()
        val drawableBitmap = (result as? SuccessResult)?.drawable as? BitmapDrawable
        if (drawableBitmap?.bitmap != null) {
            return drawableBitmap.bitmap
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
        /** Shared with the studio's filter thumbnails, so they always match the result. */
        fun colorMatrixFor(photoFilter: PhotoFilter): ColorMatrix? = when (photoFilter) {
            PhotoFilter.ORIGINAL -> null

            PhotoFilter.VIVID -> ColorMatrix().apply {
                setSaturation(1.35f)
                postConcat(contrast(1.08f))
            }

            PhotoFilter.FILM_CONTRAST -> ColorMatrix(
                floatArrayOf(
                    1.22f, 0.04f, -0.02f, 0f, -14f,
                    0.02f, 1.16f, 0.02f, 0f, -10f,
                    -0.02f, 0.04f, 1.18f, 0f, -6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            PhotoFilter.FADED -> ColorMatrix().apply {
                setSaturation(0.72f)
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.82f, 0f, 0f, 0f, 36f,
                            0f, 0.82f, 0f, 0f, 33f,
                            0f, 0f, 0.80f, 0f, 38f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }

            PhotoFilter.COOL -> ColorMatrix(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, 0f,
                    0f, 1.00f, 0f, 0f, 2f,
                    0f, 0f, 1.14f, 0f, 8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            PhotoFilter.VINTAGE_SEPIA -> ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            PhotoFilter.MONOCHROME_BW -> ColorMatrix().apply {
                setSaturation(0f)
                postConcat(contrast(1.15f))
            }
        }

        private fun contrast(amount: Float): ColorMatrix {
            val shift = (1f - amount) * 127.5f
            return ColorMatrix(
                floatArrayOf(
                    amount, 0f, 0f, 0f, shift,
                    0f, amount, 0f, 0f, shift,
                    0f, 0f, amount, 0f, shift,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }

        private const val DEFAULT_WIDGET_SIZE = 540
        private const val MIN_WIDGET_SIZE = 320
        private const val MAX_WIDGET_SIZE = 720

        private const val DEFAULT_FLIPPER_SIZE = 380
        private const val MIN_FLIPPER_SIZE = 280
        private const val MAX_FLIPPER_SIZE = 420
    }
}
