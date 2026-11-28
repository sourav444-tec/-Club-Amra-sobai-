package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.data.model.GalleryItem
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.resolveClubDrawable
import com.example.ui.theme.DeepIndigo
import com.example.ui.theme.SaffronGold
import com.example.ui.viewmodel.UiState

@Composable
fun GalleryScreen(
    galleryState: UiState<List<GalleryItem>>,
    currentUserId: String,
    isAdmin: Boolean,
    isActionInProgress: Boolean,
    onShareItem: (
        title: String,
        caption: String,
        mediaType: String,
        mediaKey: String,
        mediaUrl: String,
        eventTitle: String,
        activityDate: String,
        durationLabel: String,
        onComplete: () -> Unit
    ) -> Unit,
    onDeleteItem: (GalleryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var mediaFilter by remember { mutableIntStateOf(0) } // 0 = All, 1 = Photos, 2 = Videos
    var activePhoto by remember { mutableStateOf<GalleryItem?>(null) }
    var activeVideo by remember { mutableStateOf<GalleryItem?>(null) }
    var showShareDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        when (galleryState) {
            is UiState.Loading -> LoadingStateView("Loading past activity galleries...")
            is UiState.Error -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyOrErrorCard(
                    icon = Icons.Default.ErrorOutline,
                    title = "Gallery unavailable",
                    subtitle = galleryState.message,
                    isError = true
                )
            }
            is UiState.Success -> {
                val filteredItems = remember(galleryState.data, mediaFilter) {
                    when (mediaFilter) {
                        1 -> galleryState.data.filter { it.mediaType == "photo" }
                        2 -> galleryState.data.filter { it.mediaType == "video" }
                        else -> galleryState.data
                    }
                }
                val photoCount = galleryState.data.count { it.mediaType == "photo" }
                val videoCount = galleryState.data.count { it.mediaType == "video" }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Past Activity Archives",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "$photoCount photos · $videoCount video reels",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.Collections,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    item {
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gallery_filter_row")
                        ) {
                            listOf("All", "Photos", "Videos").forEachIndexed { index, label ->
                                SegmentedButton(
                                    selected = mediaFilter == index,
                                    onClick = { mediaFilter = index },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 3)
                                ) {
                                    Text(label)
                                }
                            }
                        }
                    }

                    if (filteredItems.isEmpty()) {
                        item {
                            EmptyOrErrorCard(
                                icon = Icons.Default.PhotoCamera,
                                title = "No moments here yet",
                                subtitle = "Share a photo or highlight reel from a recent club event."
                            )
                        }
                    } else {
                        items(filteredItems, key = { it.id }) { item ->
                            GalleryMediaCard(
                                item = item,
                                canDelete = isAdmin || item.uploadedBy == currentUserId,
                                onOpen = {
                                    if (item.mediaType == "video") activeVideo = item else activePhoto = item
                                },
                                onDelete = { onDeleteItem(item) }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showShareDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("share_gallery_fab")
        ) {
            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Share photo or video")
        }
    }

    activePhoto?.let { photo ->
        PhotoLightboxDialog(
            item = photo,
            onDismiss = { activePhoto = null }
        )
    }

    activeVideo?.let { video ->
        VideoPlayerDialog(
            item = video,
            onDismiss = { activeVideo = null }
        )
    }

    if (showShareDialog) {
        ShareGalleryDialog(
            isSubmitting = isActionInProgress,
            onDismiss = { showShareDialog = false },
            onSubmit = { title, caption, mediaType, mediaKey, mediaUrl, eventTitle, activityDate, duration ->
                onShareItem(title, caption, mediaType, mediaKey, mediaUrl, eventTitle, activityDate, duration) {
                    showShareDialog = false
                }
            }
        )
    }
}

@Composable
private fun GalleryMediaCard(
    item: GalleryItem,
    canDelete: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("gallery_card_${item.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            ) {
                GalleryThumbnailImage(item = item, modifier = Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = if (item.mediaType == "video") "VIDEO · ${item.durationLabel.ifBlank { "REEL" }}" else "PHOTO",
                        containerColor = if (item.mediaType == "video") SaffronGold else DeepIndigo.copy(alpha = 0.85f),
                        contentColor = if (item.mediaType == "video") DeepIndigo else Color.White
                    )
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete gallery item",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (item.mediaType == "video") {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play video",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                ) {
                    Text(
                        text = item.eventTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = SaffronGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (item.caption.isNotBlank()) {
                    Text(
                        text = item.caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Captured by ${item.photographerName} · ${item.activityDate}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun GalleryThumbnailImage(item: GalleryItem, modifier: Modifier = Modifier) {
    if (item.mediaUrl.isNotBlank() && item.mediaType == "photo") {
        AsyncImage(
            model = item.mediaUrl,
            contentDescription = item.title,
            modifier = modifier,
            contentScale = ContentScale.Crop,
            error = painterResource(id = resolveClubDrawable(item.mediaKey))
        )
    } else {
        Image(
            painter = painterResource(id = resolveClubDrawable(item.mediaKey)),
            contentDescription = item.title,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
private fun PhotoLightboxDialog(
    item: GalleryItem,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
        ) {
            GalleryThumbnailImage(
                item = item,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close photo viewer", tint = Color.White)
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(text = item.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(text = item.caption, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                Text(
                    text = "${item.eventTitle} · ${item.activityDate} · by ${item.photographerName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SaffronGold
                )
            }
        }
    }
}

@Composable
private fun VideoPlayerDialog(
    item: GalleryItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val videoSource = item.mediaUrl.ifBlank {
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4"
    }
    val exoPlayer = remember(videoSource) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoSource))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(text = item.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${item.eventTitle} · ${item.activityDate}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SaffronGold
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close video player", tint = Color.White)
            }
        }
    }
}

@Composable
private fun ShareGalleryDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        caption: String,
        mediaType: String,
        mediaKey: String,
        mediaUrl: String,
        eventTitle: String,
        activityDate: String,
        durationLabel: String
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var eventTitle by remember { mutableStateOf("Winter Cultural Showcase") }
    var mediaType by remember { mutableStateOf("photo") }
    var mediaUrl by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            mediaUrl = uri.toString()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share Activity Moment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mediaType == "photo",
                        onClick = { mediaType = "photo" },
                        leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Photo") }
                    )
                    FilterChip(
                        selected = mediaType == "video",
                        onClick = { mediaType = "video" },
                        leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Video") }
                    )
                }

                OutlinedButton(
                    onClick = {
                        val pickerType = if (mediaType == "video") {
                            ActivityResultContracts.PickVisualMedia.VideoOnly
                        } else {
                            ActivityResultContracts.PickVisualMedia.ImageOnly
                        }
                        photoPickerLauncher.launch(PickVisualMediaRequest(pickerType))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (pickedUri != null) "Media Selected from Device" else "Pick from Photo Picker")
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Moment Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = eventTitle,
                    onValueChange = { eventTitle = it },
                    label = { Text("Activity / Event Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mediaUrl,
                    onValueChange = { mediaUrl = it },
                    label = { Text("Media URL (optional for club album)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("Caption") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val key = if (mediaType == "video") "folk_night" else "hero_courtyard"
                    val finalUrl = if (mediaType == "video" && mediaUrl.isBlank()) {
                        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4"
                    } else {
                        mediaUrl
                    }
                    onSubmit(title, caption, mediaType, key, finalUrl, eventTitle, "Nov 2026", "0:20")
                },
                enabled = !isSubmitting && title.trim().length >= 2
            ) {
                Text("Post to Gallery")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
