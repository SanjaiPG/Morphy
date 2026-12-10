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
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.WidgetConfig
import com.example.morphy.ui.theme.AppleMusicPink
import com.example.morphy.ui.theme.AppleMusicRed
import com.example.morphy.ui.theme.ElevatedCardBgHigh
import com.example.morphy.ui.theme.HairlineBorder
import com.example.morphy.ui.theme.HairlineDivider
import com.example.morphy.ui.theme.LabelSecondary

@Composable
fun AlbumConfigSection(
    config: WidgetConfig,
    onPhotosChanged: (List<String>) -> Unit,
    onCaptionChanged: (String) -> Unit,
    onShowExifDateChanged: (Boolean) -> Unit,
    onIntervalChanged: (RefreshInterval) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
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
            onPhotosChanged(merged)
        }
    }

    AppleMusicCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Photo Queue",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (config.photoUris.isEmpty()) {
                            "3 built-in sample scenes active"
                        } else {
                            "${config.photoUris.size} photo(s) queued"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = LabelSecondary
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(listOf(AppleMusicRed, AppleMusicPink))
                        )
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Add Photos",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }

            if (config.photoUris.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    itemsIndexed(
                        items = config.photoUris,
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
                                    onPhotosChanged(mutable)
                                }
                            },
                            onMoveRight = {
                                if (index < config.photoUris.lastIndex) {
                                    val mutable = config.photoUris.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index + 1, item)
                                    onPhotosChanged(mutable)
                                }
                            },
                            onRemove = {
                                val mutable = config.photoUris.toMutableList()
                                mutable.removeAt(index)
                                onPhotosChanged(mutable)
                            }
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ElevatedCardBgHigh.copy(alpha = 0.7f))
                        .border(
                            width = 0.8.dp,
                            color = HairlineBorder,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = AppleMusicRed
                        )
                        Text(
                            text = "Tap to pick photos from your gallery",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = HairlineDivider)

            // Polaroid Caption input
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppleMusicSectionLabel(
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
                            text = "e.g., Golden Hour",
                            color = LabelSecondary
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ElevatedCardBgHigh,
                        unfocusedContainerColor = ElevatedCardBgHigh,
                        focusedBorderColor = AppleMusicRed,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = AppleMusicRed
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
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    Text(
                        text = "Shows photo date inside Polaroid border",
                        style = MaterialTheme.typography.bodySmall,
                        color = LabelSecondary
                    )
                }
                Switch(
                    checked = config.showExifDate,
                    onCheckedChange = onShowExifDateChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = AppleMusicRed,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = ElevatedCardBgHigh,
                        uncheckedBorderColor = HairlineBorder
                    )
                )
            }

            HorizontalDivider(thickness = 0.6.dp, color = HairlineDivider)

            // Continuous Home Screen Loop Pace
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppleMusicPillSelector(
                    label = "Continuous Loop Pace",
                    items = RefreshInterval.entries,
                    selected = config.interval,
                    itemLabel = { it.displayName },
                    onSelect = onIntervalChanged
                )
                Text(
                    text = "Continuously morphs between your photos every few seconds on the home screen",
                    style = MaterialTheme.typography.bodySmall,
                    color = LabelSecondary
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
            .background(ElevatedCardBgHigh)
            .border(0.8.dp, HairlineBorder, RoundedCornerShape(16.dp))
    ) {
        AsyncImage(
            model = Uri.parse(uriString),
            contentDescription = "Selected photo ${index + 1}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Remove button (top-right)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove photo",
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
        }

        // Reorder bar (bottom)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.62f)),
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
                    tint = if (index > 0) Color.White else Color.White.copy(alpha = 0.28f),
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = String.format("%02d", index + 1),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            IconButton(
                onClick = onMoveRight,
                enabled = index < total - 1,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Move later",
                    tint = if (index < total - 1) Color.White else Color.White.copy(alpha = 0.28f),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
