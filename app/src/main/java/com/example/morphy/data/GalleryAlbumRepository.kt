package com.example.morphy.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.morphy.domain.model.GalleryAlbum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object GalleryAlbumRepository {

    private const val MAX_PHOTOS_PER_ALBUM = 120
    private const val ALL_PHOTOS_BUCKET_ID = -9999L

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

    suspend fun loadAlbums(context: Context): List<GalleryAlbum> = withContext(Dispatchers.IO) {
        if (!hasGalleryReadAccess(context)) return@withContext emptyList()

        val resolver = context.applicationContext.contentResolver
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media.DATE_ADDED} DESC"

        val bucketNames = LinkedHashMap<Long, String>()
        val bucketUris = LinkedHashMap<Long, MutableList<String>>()
        val bucketCounts = LinkedHashMap<Long, Int>()
        val allPhotos = ArrayList<String>(MAX_PHOTOS_PER_ALBUM)
        var totalPhotoCount = 0

        runCatching {
            resolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val bucketId = cursor.getLong(bucketIdCol)
                    val bucketName = cursor.getString(bucketNameCol)?.takeIf { it.isNotBlank() } ?: "Gallery"
                    val uri = ContentUris.withAppendedId(collection, id).toString()

                    totalPhotoCount++
                    if (allPhotos.size < MAX_PHOTOS_PER_ALBUM) {
                        allPhotos.add(uri)
                    }

                    bucketNames.putIfAbsent(bucketId, bucketName)
                    bucketCounts[bucketId] = (bucketCounts[bucketId] ?: 0) + 1
                    val list = bucketUris.getOrPut(bucketId) { ArrayList() }
                    if (list.size < MAX_PHOTOS_PER_ALBUM) {
                        list.add(uri)
                    }
                }
            }
        }

        val albums = bucketNames.entries.mapNotNull { (bucketId, name) ->
            val uris = bucketUris[bucketId] ?: return@mapNotNull null
            if (uris.isEmpty()) return@mapNotNull null
            GalleryAlbum(
                bucketId = bucketId,
                name = name,
                coverUri = uris.first(),
                photoUris = uris,
                photoCount = bucketCounts[bucketId] ?: uris.size
            )
        }.sortedByDescending { it.photoCount }

        if (albums.size > 1 && allPhotos.isNotEmpty()) {
            listOf(
                GalleryAlbum(
                    bucketId = ALL_PHOTOS_BUCKET_ID,
                    name = "All Photos",
                    coverUri = allPhotos.first(),
                    photoUris = allPhotos,
                    photoCount = totalPhotoCount
                )
            ) + albums
        } else {
            albums
        }
    }
}
