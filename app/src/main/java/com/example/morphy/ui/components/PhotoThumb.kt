package com.example.morphy.ui.components

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.example.morphy.data.ImageProcessor
import com.example.morphy.domain.model.PhotoFilter

private const val SAMPLE_THUMB_PX = 200

/** A small cropped photo; [filter] is applied while drawing, so previews of it cost no extra decode. */
@Composable
fun PhotoThumb(
    uri: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    filter: PhotoFilter = PhotoFilter.ORIGINAL
) {
    val colorFilter = remember(filter) {
        ImageProcessor.colorMatrixFor(filter)?.let { ColorFilter.colorMatrix(ColorMatrix(it.array)) }
    }
    val placeholder = modifier.background(MaterialTheme.colorScheme.surfaceVariant)
    if (uri.startsWith("sample://")) {
        val context = LocalContext.current
        val image by produceState<ImageBitmap?>(null, uri) {
            value = ImageProcessor(context)
                .loadPhoto(uri, SAMPLE_THUMB_PX, SAMPLE_THUMB_PX, PhotoFilter.ORIGINAL)
                .asImageBitmap()
        }
        val ready = image
        if (ready == null) {
            Box(placeholder)
        } else {
            Image(ready, contentDescription, modifier, contentScale = ContentScale.Crop, colorFilter = colorFilter)
        }
    } else {
        AsyncImage(
            model = remember(uri) { Uri.parse(uri) },
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            modifier = placeholder
        )
    }
}
