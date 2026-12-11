package com.example.morphy.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.theme.ScoreBorder
import com.example.morphy.ui.theme.ScoreCrimson
import com.example.morphy.ui.theme.ScoreInk
import com.example.morphy.ui.theme.ScoreLime
import com.example.morphy.ui.theme.ScoreMuted
import com.example.morphy.ui.theme.ScoreSurface
import com.example.morphy.ui.theme.ScoreWhite

@Composable
fun AlbumConfigSection(
    config: WidgetConfig,
    onOpenAlbumPicker: () -> Unit,
    onPhotosChanged: (uris: List<String>, albumName: String) -> Unit,
    onCaptionChanged: (String) -> Unit,
    onShowExifDateChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val persisted = uris.map { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                uri.toString()
            }
            val merged = (config.photoUris + persisted).distinct()
            onPhotosChanged(merged, "")
        }
    }

    ScoreCard(
        modifier = modifier,
        backgroundColor = ScoreSurface
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ALBUM & PHOTOS",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = ScoreInk
                    )
                    Text(
                        text = when {
                            config.albumName.isNotBlank() && config.photoUris.isNotEmpty() ->
                                "${config.albumName} • ${config.photoUris.size} photos"
                            config.photoUris.isNotEmpty() ->
                                "${config.photoUris.size} custom photo(s) queued"
                            else ->
                                "3 built-in sample scenes active — or pick an album"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ScoreMuted
                    )
                }

                if (config.photoUris.isNotEmpty()) {
                    ScoreLimeBadge(text = "${config.photoUris.size}")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ScoreInk)
                        .clickable(onClick = onOpenAlbumPicker),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = ScoreWhite,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "SELECT ALBUM",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            color = ScoreWhite
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ScoreWhite)
                        .border(1.dp, ScoreBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            tint = ScoreInk,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "PICK PHOTOS",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ScoreInk
                        )
                    }
                }
            }

            if (config.photoUris.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    itemsIndexed(
                        items = config.photoUris.take(30),
                        key = { index, uri -> "${index}_$uri" }
                    ) { index, uriString ->
                        PhotoThumbnailTile(
                            uriString = uriString,
                            index = index,
                            total = config.photoUris.size,
                            onMoveLeft = {
                                if (index > 0) {
                                    val mutable = config.photoUris.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index - 1, item)
                                    onPhotosChanged(mutable, config.albumName)
                                }
                            },
                            onMoveRight = {
                                if (index < config.photoUris.lastIndex) {
                                    val mutable = config.photoUris.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index + 1, item)
                                    onPhotosChanged(mutable, config.albumName)
                                }
                            },
                            onRemove = {
                                val mutable = config.photoUris.toMutableList()
                                mutable.removeAt(index)
                                val nextAlbum = if (mutable.isEmpty()) "" else config.albumName
                                onPhotosChanged(mutable, nextAlbum)
                            }
                        )
                    }
                }
                if (config.photoUris.size > 30) {
                    Text(
                        text = "Showing first 30 of ${config.photoUris.size} album photos",
                        style = MaterialTheme.typography.bodySmall,
                        color = ScoreMuted
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ScoreWhite)
                        .border(1.dp, ScoreBorder, RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenAlbumPicker),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = ScoreInk
                        )
                        Text(
                            text = "Tap Select Album to load an entire gallery folder",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = ScoreMuted
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = ScoreBorder)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ScoreSectionLabel(
                    text = if (config.frameStyle == FrameStyle.POLAROID) {
                        "Polaroid Caption"
                    } else {
                        "Polaroid Caption (Polaroid Frame)"
                    }
                )
                OutlinedTextField(
                    value = config.captionText,
                    onValueChange = { if (it.length <= 42) onCaptionChanged(it) },
                    placeholder = {
                        Text(
                            text = "Enter caption (e.g., Golden Hour)",
                            color = ScoreMuted
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ScoreWhite,
                        unfocusedContainerColor = ScoreWhite,
                        focusedBorderColor = ScoreInk,
                        unfocusedBorderColor = ScoreBorder,
                        focusedTextColor = ScoreInk,
                        unfocusedTextColor = ScoreInk,
                        cursorColor = ScoreInk
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EXIF Capture Date",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = ScoreInk
                    )
                    Text(
                        text = "Shows photo date inside Polaroid border",
                        style = MaterialTheme.typography.bodySmall,
                        color = ScoreMuted
                    )
                }
                Switch(
                    checked = config.showExifDate,
                    onCheckedChange = onShowExifDateChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ScoreInk,
                        checkedTrackColor = ScoreLime,
                        uncheckedThumbColor = ScoreWhite,
                        uncheckedTrackColor = Color(0xFFD0D0D6),
                        uncheckedBorderColor = ScoreBorder
                    )
                )
            }
        }
    }
}

@Composable
private fun PhotoThumbnailTile(
    uriString: String,
    index: Int,
    total: Int,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onRemove: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 96.dp, height = 108.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ScoreWhite)
            .border(1.dp, ScoreBorder, RoundedCornerShape(16.dp))
    ) {
        AsyncImage(
            model = Uri.parse(uriString),
            contentDescription = "Selected photo ${index + 1}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(ScoreWhite.copy(alpha = 0.94f))
                .border(1.dp, ScoreBorder, CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove photo",
                tint = ScoreCrimson,
                modifier = Modifier.size(13.dp)
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(ScoreInk.copy(alpha = 0.78f)),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onMoveLeft,
                enabled = index > 0,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "Move earlier",
                    tint = if (index > 0) ScoreWhite else ScoreWhite.copy(alpha = 0.30f),
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = String.format("%02d", index + 1),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = ScoreWhite
            )
            IconButton(
                onClick = onMoveRight,
                enabled = index < total - 1,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Move later",
                    tint = if (index < total - 1) ScoreWhite else ScoreWhite.copy(alpha = 0.30f),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
