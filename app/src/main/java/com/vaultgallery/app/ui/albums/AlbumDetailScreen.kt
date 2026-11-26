package com.vaultgallery.app.ui.albums

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vaultgallery.app.data.db.AlbumEntity
import com.vaultgallery.app.data.preferences.UserSettings
import com.vaultgallery.app.data.repository.GalleryRepository
import com.vaultgallery.app.data.storage.PrivateStorageManager
import com.vaultgallery.app.security.AuthManager
import com.vaultgallery.app.ui.components.AlbumPickerDialog
import com.vaultgallery.app.ui.components.ConfirmDeleteDialog
import com.vaultgallery.app.ui.components.MediaGridTile
import com.vaultgallery.app.ui.components.TextInputDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    albumId: Long,
    allAlbums: List<AlbumEntity>,
    settings: UserSettings,
    repository: GalleryRepository,
    storage: PrivateStorageManager,
    authManager: AuthManager,
    onBack: () -> Unit,
    onOpenMedia: (Long) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val album by repository.observeAlbum(albumId).collectAsState(initial = null)
    val media by repository.observeAlbumMedia(albumId).collectAsState(initial = emptyList())

    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteAlbumDialog by remember { mutableStateOf(false) }
    var showDeleteMediaDialog by remember { mutableStateOf(false) }
    var showMoveAlbumDialog by remember { mutableStateOf(false) }

    val isSelectionMode = selectedIds.isNotEmpty()

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val count = repository.importUris(uris, intoVault = false, albumId = albumId, quality = settings.thumbnailQuality)
                onShowMessage("Imported $count item(s) to album")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (isSelectionMode) {
                        Text("${selectedIds.size} selected")
                    } else {
                        Text(album?.name ?: "Album", fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    if (isSelectionMode) {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear selection")
                        }
                    } else {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (isSelectionMode) {
                        IconButton(onClick = {
                            selectedIds = if (selectedIds.size == media.size) emptySet() else media.map { it.id }.toSet()
                        }) {
                            Icon(Icons.Default.SelectAll, contentDescription = "Select all")
                        }
                    } else {
                        album?.let { currentAlbum ->
                            IconButton(onClick = {
                                scope.launch {
                                    repository.setAlbumFavorite(currentAlbum.id, !currentAlbum.isFavorite)
                                }
                            }) {
                                Icon(
                                    imageVector = if (currentAlbum.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Favourite album",
                                    tint = if (currentAlbum.isFavorite) Color(0xFFF43F5E) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = {
                                if (!currentAlbum.isLocked && !authManager.hasAnyCredentialSet()) {
                                    onShowMessage("Set up a PIN or Pattern in Privacy & Security first")
                                } else {
                                    scope.launch {
                                        repository.setAlbumLocked(currentAlbum.id, !currentAlbum.isLocked)
                                        onShowMessage(if (!currentAlbum.isLocked) "Album locked" else "Album unlocked")
                                    }
                                }
                            }) {
                                Icon(
                                    imageVector = if (currentAlbum.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = "Toggle album lock"
                                )
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Album options")
                                }
                                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Rename Album") },
                                        onClick = {
                                            showMenu = false
                                            showRenameDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Reset Custom Cover") },
                                        onClick = {
                                            showMenu = false
                                            scope.launch {
                                                repository.setAlbumCover(albumId, null)
                                                onShowMessage("Album cover reset")
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete Album (Keep Photos)", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            showMenu = false
                                            showDeleteAlbumDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    onClick = {
                        pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Import to album")
                }
            }
        },
        bottomBar = {
            if (isSelectionMode) {
                BottomAppBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        IconButton(onClick = {
                            scope.launch {
                                val intent = repository.buildShareIntent(selectedIds.toList())
                                context.startActivity(intent)
                                selectedIds = emptySet()
                            }
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share")
                        }
                        if (selectedIds.size == 1) {
                            IconButton(onClick = {
                                val coverId = selectedIds.first()
                                selectedIds = emptySet()
                                scope.launch {
                                    repository.setAlbumCover(albumId, coverId)
                                    onShowMessage("Custom album cover updated")
                                }
                            }) {
                                Icon(Icons.Default.PhotoAlbum, contentDescription = "Set as album cover")
                            }
                        }
                        IconButton(onClick = { showMoveAlbumDialog = true }) {
                            Icon(Icons.Default.DriveFileMove, contentDescription = "Move to album")
                        }
                        IconButton(onClick = { showDeleteMediaDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (media.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Album is empty", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Import photos directly or move them here from Photos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(settings.gridColumns.coerceIn(2, 5)),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                items(media, key = { it.id }) { item ->
                    val selected = selectedIds.contains(item.id)
                    MediaGridTile(
                        item = item,
                        storage = storage,
                        isSelectionMode = isSelectionMode,
                        isSelected = selected,
                        onClick = {
                            if (isSelectionMode) {
                                selectedIds = if (selected) selectedIds - item.id else selectedIds + item.id
                            } else {
                                onOpenMedia(item.id)
                            }
                        },
                        onLongClick = {
                            selectedIds = if (selected) selectedIds - item.id else selectedIds + item.id
                        }
                    )
                }
            }
        }
    }

    if (showRenameDialog && album != null) {
        TextInputDialog(
            title = "Rename Album",
            initialValue = album!!.name,
            label = "Album name",
            onConfirm = { newName ->
                showRenameDialog = false
                scope.launch {
                    repository.renameAlbum(albumId, newName)
                    onShowMessage("Album renamed")
                }
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showDeleteAlbumDialog) {
        ConfirmDeleteDialog(
            title = "Delete Album?",
            message = "This will delete the album \"${album?.name ?: ""}\" only. All photos and videos inside will remain safely in your Photos gallery.",
            confirmLabel = "Delete Album",
            onConfirm = {
                showDeleteAlbumDialog = false
                scope.launch {
                    repository.deleteAlbumKeepPhotos(albumId)
                    onShowMessage("Album deleted; photos kept in gallery")
                    onBack()
                }
            },
            onDismiss = { showDeleteAlbumDialog = false }
        )
    }

    if (showDeleteMediaDialog) {
        ConfirmDeleteDialog(
            title = "Delete Permanently?",
            message = "Delete ${selectedIds.size} selected item(s) permanently?",
            onConfirm = {
                val ids = selectedIds.toList()
                showDeleteMediaDialog = false
                selectedIds = emptySet()
                scope.launch {
                    repository.deletePermanently(ids)
                    onShowMessage("Deleted ${ids.size} item(s)")
                }
            },
            onDismiss = { showDeleteMediaDialog = false }
        )
    }

    if (showMoveAlbumDialog) {
        AlbumPickerDialog(
            albums = allAlbums,
            onSelectAlbum = { targetId ->
                val ids = selectedIds.toList()
                showMoveAlbumDialog = false
                selectedIds = emptySet()
                scope.launch {
                    repository.moveMediaToAlbum(ids, targetId)
                    onShowMessage("Moved ${ids.size} item(s)")
                }
            },
            onCreateNewAlbum = { name ->
                val ids = selectedIds.toList()
                showMoveAlbumDialog = false
                selectedIds = emptySet()
                scope.launch {
                    val newId = repository.createAlbum(name)
                    repository.moveMediaToAlbum(ids, newId)
                    onShowMessage("Moved ${ids.size} item(s) to $name")
                }
            },
            onDismiss = { showMoveAlbumDialog = false }
        )
    }
}
