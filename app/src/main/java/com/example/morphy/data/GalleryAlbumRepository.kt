package com.example.morphy.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.morphy.domain.model.GalleryAlbum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

object GalleryAlbumRepository {

    private const val ALL_PHOTOS_BUCKET_ID = -9999L

    private val _changes = MutableStateFlow(0)

    /** Bumps whenever the gallery, or our access to it, may have changed. */
    val changes: StateFlow<Int> = _changes

    /** Album contents keyed by bucket; a big album takes long enough to query that repeats are felt. */
    private val photoCache = ConcurrentHashMap<Long, List<String>>()
    private var observing = false

    /** Call when photo access may have changed; MediaStore does not notify for that. */
    fun invalidate() {
        photoCache.clear()
        _changes.update { it + 1 }
    }

    @Synchronized
    private fun ensureObserving(context: Context) {
        if (observing) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = invalidate()
        }
        observing = runCatching {
            context.applicationContext.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer
            )
        }.isSuccess
    }

    fun requiredMediaPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES
            )

            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
        }
    }

    fun hasGalleryReadAccess(context: Context): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val full = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
                val partial = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED
                full || partial
            }

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
            }

            else -> {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    suspend fun albumPhotos(context: Context, bucketId: Long): List<String> = withContext(Dispatchers.IO) {
        ensureObserving(context)
        photoCache[bucketId]?.let { return@withContext it }
        val versionAtStart = _changes.value
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val all = bucketId == ALL_PHOTOS_BUCKET_ID
        try {
            context.contentResolver.query(
                collection, arrayOf(MediaStore.Images.Media._ID),
                if (all) null else "${MediaStore.Images.Media.BUCKET_ID} = ?",
                if (all) null else arrayOf(bucketId.toString()),
                "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media._ID} DESC"
            )?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(ContentUris.withAppendedId(collection, cursor.getLong(0)).toString())
                }
            }.orEmpty().also { photos ->
                // Empty may only mean "no access yet", and a change mid-query makes this list stale.
                if (observing && photos.isNotEmpty() && versionAtStart == _changes.value) {
                    photoCache[bucketId] = photos
                }
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    suspend fun loadAlbums(context: Context): List<GalleryAlbum> = withContext(Dispatchers.IO) {
        if (!hasGalleryReadAccess(context)) return@withContext emptyList()

        val resolver = context.applicationContext.contentResolver
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media._ID} DESC"

        val albums = LinkedHashMap<Long, GalleryAlbum>()
        var firstCover: String? = null
        var total = 0
        try {
            resolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val bucket = cursor.getLong(1)
                    val album = albums[bucket]
                    if (album == null) {
                        val cover = ContentUris.withAppendedId(collection, cursor.getLong(0)).toString()
                        val name = cursor.getString(2)?.takeIf(String::isNotBlank) ?: "Gallery"
                        albums[bucket] = GalleryAlbum(bucket, name, cover, 1)
                        if (firstCover == null) firstCover = cover
                    } else {
                        albums[bucket] = album.copy(photoCount = album.photoCount + 1)
                    }
                    total++
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }

        buildList {
            if (albums.size > 1) firstCover?.let { add(GalleryAlbum(ALL_PHOTOS_BUCKET_ID, "All photos", it, total)) }
            addAll(albums.values.sortedByDescending { it.photoCount })
        }
    }
}
