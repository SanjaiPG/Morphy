package com.example.morphy.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.morphy.data.GalleryAlbumRepository
import com.example.morphy.domain.model.GalleryAlbum
import com.example.morphy.ui.theme.ScoreBorder
import com.example.morphy.ui.theme.ScoreInk
import com.example.morphy.ui.theme.ScoreLime
import com.example.morphy.ui.theme.ScoreMuted
import com.example.morphy.ui.theme.ScoreSurface
import com.example.morphy.ui.theme.ScoreWhite
import kotlinx.coroutines.launch

@Composable
fun ScoreCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = ScoreSurface,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundColor)
            .border(width = 1.dp, color = ScoreBorder, shape = shape)
            .padding(16.dp),
        content = content
    )
}

@Composable
fun ScoreSectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = ScoreMuted,
        fontWeight = FontWeight.Bold,
        modifier = modifier
    )
}

@Composable
fun ScoreLimeBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ScoreLime)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Black,
            color = ScoreInk
        )
    }
}

@Composable
fun <T> ScorePillSelector(
    label: String,
    items: List<T>,
    selected: T,
    itemLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ScoreSectionLabel(text = label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items.forEach { item ->
                val isSelected = item == selected
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) ScoreInk else ScoreWhite,
                    animationSpec = tween(180),
                    label = "scorePillBg"
                )
                val borderColor by animateColorAsState(
                    targetValue = if (isSelected) ScoreInk else ScoreBorder,
                    animationSpec = tween(180),
                    label = "scorePillBorder"
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) ScoreWhite else ScoreInk,
                    animationSpec = tween(180),
                    label = "scorePillText"
                )

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(bgColor)
                        .border(width = 1.dp, color = borderColor, shape = CircleShape)
                        .clickable { onSelect(item) }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = itemLabel(item),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
fun ScoreCategoryAlbumCard(
    album: GalleryAlbum,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ScoreSurface)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) ScoreInk else ScoreBorder,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = album.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = ScoreInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${album.photoCount} photos",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ScoreMuted
                )
                if (isSelected) {
                    ScoreLimeBadge(text = "Active")
                }
            }
        }

        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ScoreWhite)
                .border(1.dp, ScoreBorder, RoundedCornerShape(16.dp))
        ) {
            AsyncImage(
                model = Uri.parse(album.coverUri),
                contentDescription = album.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected album",
                    tint = ScoreLime,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(ScoreInk)
                )
            }
        }
    }
}

data class ScoreNavTab(
    val label: String,
    val icon: ImageVector
)

@Composable
fun ScoreFloatingNavBar(
    tabs: List<ScoreNavTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .shadow(elevation = 14.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(ScoreInk)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) ScoreWhite else Color.Transparent)
                        .clickable { onSelect(index) }
                        .padding(
                            horizontal = if (selected) 16.dp else 14.dp,
                            vertical = 10.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) ScoreInk else ScoreWhite,
                        modifier = Modifier.size(20.dp)
                    )
                    if (selected) {
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = tab.label.uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            color = ScoreInk
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GalleryAlbumBrowserContent(
    selectedAlbumName: String,
    onAlbumSelected: (GalleryAlbum) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasAccess by remember { mutableStateOf(GalleryAlbumRepository.hasGalleryReadAccess(context)) }
    var albums by remember { mutableStateOf<List<GalleryAlbum>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    fun refreshAlbums() {
        scope.launch {
            isLoading = true
            hasAccess = GalleryAlbumRepository.hasGalleryReadAccess(context)
            albums = if (hasAccess) GalleryAlbumRepository.loadAlbums(context) else emptyList()
            isLoading = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshAlbums()
    }

    LaunchedEffect(Unit) {
        if (hasAccess) {
            refreshAlbums()
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasAccess) {
            ScoreCard(backgroundColor = ScoreSurface) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ScoreInk),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = ScoreWhite
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACCESS GALLERY ALBUMS",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black,
                                color = ScoreInk
                            )
                            Text(
                                text = "Grant photo access to load entire folders like Camera, Travel, or Favorites.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ScoreMuted
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ScoreInk)
                            .clickable {
                                permissionLauncher.launch(GalleryAlbumRepository.requiredMediaPermissions())
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "ALLOW GALLERY ACCESS",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            color = ScoreWhite
                        )
                    }
                }
            }
        } else if (isLoading) {
            ScoreCard {
                Text(
                    text = "Scanning your gallery albums...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ScoreMuted
                )
            }
        } else if (albums.isEmpty()) {
            ScoreCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = ScoreMuted
                    )
                    Text(
                        text = "No photo albums found on device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ScoreMuted
                    )
                }
            }
        } else {
            albums.forEach { album ->
                ScoreCategoryAlbumCard(
                    album = album,
                    isSelected = selectedAlbumName.isNotEmpty() && selectedAlbumName == album.name,
                    onClick = { onAlbumSelected(album) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryAlbumPickerSheet(
    selectedAlbumName: String,
    onDismiss: () -> Unit,
    onAlbumSelected: (GalleryAlbum) -> Unit
) {
    val context = LocalContext.current
    var hasAccess by remember { mutableStateOf(GalleryAlbumRepository.hasGalleryReadAccess(context)) }
    var albums by remember { mutableStateOf<List<GalleryAlbum>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            isLoading = true
            hasAccess = GalleryAlbumRepository.hasGalleryReadAccess(context)
            albums = if (hasAccess) GalleryAlbumRepository.loadAlbums(context) else emptyList()
            isLoading = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refresh()
    }

    LaunchedEffect(Unit) {
        if (hasAccess) refresh()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ScoreWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "SELECT GALLERY ALBUM",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = ScoreInk
            )
            Text(
                text = "Pick an entire album from your gallery to cycle on your widget.",
                style = MaterialTheme.typography.bodySmall,
                color = ScoreMuted
            )

            if (!hasAccess) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ScoreInk)
                        .clickable {
                            permissionLauncher.launch(GalleryAlbumRepository.requiredMediaPermissions())
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ALLOW GALLERY ACCESS",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        color = ScoreWhite
                    )
                }
            } else if (isLoading) {
                Text(
                    text = "Loading albums...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ScoreMuted,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.height(420.dp)
                ) {
                    items(albums, key = { it.bucketId }) { album ->
                        ScoreCategoryAlbumCard(
                            album = album,
                            isSelected = selectedAlbumName == album.name,
                            onClick = {
                                onAlbumSelected(album)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}
