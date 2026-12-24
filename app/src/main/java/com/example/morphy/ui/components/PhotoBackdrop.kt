package com.example.morphy.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.morphy.data.ImageProcessor
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.ui.theme.Ink

/** Fills the screen with the current photo, reduced to a wash of its colours. */
@Composable
fun PhotoBackdrop(uri: String?, filter: PhotoFilter, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // A few pixels are plenty for a wash, and make both the decode and the blur nearly free.
    val wash by produceState<ImageBitmap?>(null, uri, filter) {
        if (uri != null) value = ImageProcessor(context).loadPhoto(uri, 18, 32, filter).asImageBitmap()
    }
    Box(modifier.fillMaxSize().background(Ink)) {
        Crossfade(wash, animationSpec = tween(900), label = "backdrop") { image ->
            if (image != null) {
                Image(
                    BitmapPainter(image, filterQuality = FilterQuality.High),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(48.dp)
                )
            }
        }
        // Keeps white text readable over even the brightest photo.
        Box(Modifier.fillMaxSize().background(Ink.copy(alpha = 0.62f)))
    }
}
