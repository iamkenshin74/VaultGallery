package com.vaultgallery.app.ui.viewer

import android.graphics.BitmapFactory
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.vaultgallery.app.data.db.AlbumEntity
import com.vaultgallery.app.data.db.MediaEntity
import com.vaultgallery.app.data.db.MediaType
import com.vaultgallery.app.data.preferences.UserSettings
import com.vaultgallery.app.data.repository.GalleryRepository
import com.vaultgallery.app.data.storage.EncryptedMediaDataSource
import com.vaultgallery.app.data.storage.PrivateStorageManager
import com.vaultgallery.app.security.CryptoManager
import com.vaultgallery.app.ui.components.AlbumPickerDialog
import com.vaultgallery.app.ui.components.ConfirmDeleteDialog
import com.vaultgallery.app.ui.components.TextInputDialog
import com.vaultgallery.app.ui.util.FormattingUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaViewerScreen(
    mediaList: List<MediaEntity>,
    initialMediaId: Long,
    albums: List<AlbumEntity>,
    settings: UserSettings,
    repository: GalleryRepository,
    storage: PrivateStorageManager,
    cryptoManager: CryptoManager,
    onBack: () -> Unit,
    onEditPhoto: (Long) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val startIndex = remember(mediaList, initialMediaId) {
        mediaList.indexOfFirst { it.id == initialMediaId }.coerceAtLeast(0)
    }

    if (mediaList.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { mediaList.size })
    val currentItem = mediaList.getOrNull(pagerState.currentPage) ?: return

    var showMenu by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAlbumPicker by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = currentItem.fileName,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.72f),
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            val intent = repository.buildShareIntent(listOf(currentItem.id))
                            context.startActivity(intent)
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share")
                    }
                    if (!currentItem.isInVault) {
                        IconButton(onClick = {
                            scope.launch {
                                repository.setFavorite(listOf(currentItem.id), !currentItem.isFavorite)
                            }
                        }) {
                            Icon(
                                imageVector = if (currentItem.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favourite",
                                tint = if (currentItem.isFavorite) Color(0xFFF43F5E) else Color.White
                            )
                        }
                    }
                    if (currentItem.mediaType == MediaType.PHOTO) {
                        IconButton(onClick = { onEditPhoto(currentItem.id) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit photo")
                        }
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Photo / Video Information") },
                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showInfoSheet = true
                                }
                            )
                            if (currentItem.mediaType == MediaType.PHOTO) {
                                DropdownMenuItem(
                                    text = { Text("Rotate 90°") },
                                    leadingIcon = { Icon(Icons.Default.RotateRight, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        scope.launch {
                                            repository.rotatePhoto90(currentItem.id)
                                            onShowMessage("Rotated 90°")
                                        }
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Rename") },
                                onClick = {
                                    showMenu = false
                                    showRenameDialog = true
                                }
                            )
                            if (!currentItem.isInVault) {
                                DropdownMenuItem(
                                    text = { Text("Move to Album") },
                                    onClick = {
                                        showMenu = false
                                        showAlbumPicker = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Move to Private Vault") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        scope.launch {
                                            repository.moveToVault(listOf(currentItem.id))
                                            onShowMessage("Moved to Private Vault")
                                            if (mediaList.size <= 1) onBack()
                                        }
                                    }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text("Restore to Gallery") },
                                    leadingIcon = { Icon(Icons.Default.LockOpen, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        scope.launch {
                                            repository.restoreFromVault(listOf(currentItem.id))
                                            onShowMessage("Restored to Gallery")
                                            if (mediaList.size <= 1) onBack()
                                        }
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete Permanently", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                },
                                onClick = {
                                    showMenu = false
                                    showDeleteDialog = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { page ->
            val item = mediaList[page]
            val isActivePage = pagerState.currentPage == page
            if (item.mediaType == MediaType.PHOTO) {
                ZoomablePhotoView(item = item, storage = storage)
            } else {
                VideoPlayerBox(
                    item = item,
                    storage = storage,
                    cryptoManager = cryptoManager,
                    isActivePage = isActivePage,
                    autoPlay = settings.videoAutoPlay,
                    startMuted = settings.videoStartMuted
                )
            }
        }
    }

    if (showInfoSheet) {
        ModalBottomSheet(onDismissRequest = { showInfoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Media Information", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                InfoRow("File Name", currentItem.fileName)
                InfoRow("Format", currentItem.mimeType)
                InfoRow("File Size", FormattingUtils.formatBytes(currentItem.fileSizeBytes))
                InfoRow(
                    if (currentItem.mediaType == MediaType.VIDEO) "Video Resolution" else "Image Resolution",
                    if (currentItem.width > 0 && currentItem.height > 0) "${currentItem.width} × ${currentItem.height}" else "Unknown"
                )
                if (currentItem.mediaType == MediaType.VIDEO) {
                    InfoRow("Video Duration", FormattingUtils.formatDuration(currentItem.durationMs))
                }
                InfoRow("Date Imported", FormattingUtils.formatFullDateTime(currentItem.dateImported))
                if (currentItem.dateTaken != null) {
                    InfoRow("Original Capture Date", FormattingUtils.formatFullDateTime(currentItem.dateTaken))
                }
                InfoRow("Storage", if (currentItem.isInVault) "Private Vault (AES-256-GCM Encrypted)" else "Private App Storage")
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showRenameDialog) {
        TextInputDialog(
            title = "Rename File",
            initialValue = currentItem.fileName,
            label = "File name",
            onConfirm = { newName ->
                showRenameDialog = false
                scope.launch {
                    repository.renameMedia(currentItem.id, newName)
                    onShowMessage("Renamed")
                }
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showDeleteDialog) {
        ConfirmDeleteDialog(
            title = "Delete Permanently?",
            message = "Delete \"${currentItem.fileName}\" permanently from VaultGallery?",
            onConfirm = {
                showDeleteDialog = false
                scope.launch {
                    repository.deletePermanently(listOf(currentItem.id))
                    onShowMessage("Deleted")
                    if (mediaList.size <= 1) onBack()
                }
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showAlbumPicker) {
        AlbumPickerDialog(
            albums = albums,
            onSelectAlbum = { albumId ->
                showAlbumPicker = false
                scope.launch {
                    repository.moveMediaToAlbum(listOf(currentItem.id), albumId)
                    onShowMessage("Moved to album")
                }
            },
            onCreateNewAlbum = { name ->
                showAlbumPicker = false
                scope.launch {
                    val newId = repository.createAlbum(name)
                    repository.moveMediaToAlbum(listOf(currentItem.id), newId)
                    onShowMessage("Moved to $name")
                }
            },
            onDismiss = { showAlbumPicker = false }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ZoomablePhotoView(
    item: MediaEntity,
    storage: PrivateStorageManager
) {
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
    val transformableState = rememberTransformableState { zoomChange, offsetChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, 5f)
        scale = newScale
        offset = if (newScale > 1f) offset + offsetChange else Offset.Zero
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .transformable(state = transformableState, enabled = scale > 1f || true),
        contentAlignment = Alignment.Center
    ) {
        val mediaFile = storage.getMediaFile(item)
        if (item.isEncrypted) {
            val bitmap = produceState<ImageBitmap?>(initialValue = null, item.id, item.filePath) {
                value = runCatching {
                    val bytes = storage.loadDecryptedBytes(mediaFile)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }.value

            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = item.fileName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            } else {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            AsyncImage(
                model = mediaFile,
                contentDescription = item.fileName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerBox(
    item: MediaEntity,
    storage: PrivateStorageManager,
    cryptoManager: CryptoManager,
    isActivePage: Boolean,
    autoPlay: Boolean,
    startMuted: Boolean
) {
    val context = LocalContext.current
    val mediaFile = storage.getMediaFile(item)

    val exoPlayer = remember(item.id, item.filePath) {
        ExoPlayer.Builder(context).build().apply {
            if (item.isEncrypted) {
                val factory = EncryptedMediaDataSource.Factory(cryptoManager) { mediaFile }
                val source = ProgressiveMediaSource.Factory(factory)
                    .createMediaSource(MediaItem.fromUri(Uri.fromFile(mediaFile)))
                setMediaSource(source)
            } else {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(mediaFile)))
            }
            prepare()
            volume = if (startMuted) 0f else 1f
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(item.durationMs.coerceAtLeast(1L)) }
    var volumeLevel by remember { mutableFloatStateOf(if (startMuted) 0f else 1f) }

    LaunchedEffect(isActivePage, autoPlay) {
        if (isActivePage && autoPlay) {
            exoPlayer.playWhenReady = true
        } else if (!isActivePage) {
            exoPlayer.pause()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && exoPlayer.duration > 0) {
                    totalDurationMs = exoPlayer.duration
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        while (true) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0) totalDurationMs = exoPlayer.duration
            delay(250L)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Slider(
                value = currentPositionMs.toFloat().coerceIn(0f, totalDurationMs.toFloat()),
                onValueChange = { pos ->
                    currentPositionMs = pos.toLong()
                    exoPlayer.seekTo(pos.toLong())
                },
                valueRange = 0f..totalDurationMs.toFloat().coerceAtLeast(1f),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    }) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = "${FormattingUtils.formatDuration(currentPositionMs)} / ${FormattingUtils.formatDuration(totalDurationMs)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(0.42f)
                ) {
                    IconButton(onClick = {
                        volumeLevel = if (volumeLevel > 0f) 0f else 1f
                        exoPlayer.volume = volumeLevel
                    }) {
                        Icon(
                            imageVector = if (volumeLevel > 0f) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Mute/Unmute",
                            tint = Color.White
                        )
                    }
                    Slider(
                        value = volumeLevel,
                        onValueChange = {
                            volumeLevel = it
                            exoPlayer.volume = it
                        },
                        valueRange = 0f..1f
                    )
                }
            }
        }
    }
}
