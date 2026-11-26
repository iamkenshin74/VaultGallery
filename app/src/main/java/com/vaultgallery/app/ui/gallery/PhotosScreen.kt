package com.vaultgallery.app.ui.gallery

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vaultgallery.app.data.db.AlbumEntity
import com.vaultgallery.app.data.db.MediaEntity
import com.vaultgallery.app.data.preferences.MediaSortOrder
import com.vaultgallery.app.data.preferences.UserSettings
import com.vaultgallery.app.data.repository.GalleryRepository
import com.vaultgallery.app.data.storage.PrivateStorageManager
import com.vaultgallery.app.ui.components.AlbumPickerDialog
import com.vaultgallery.app.ui.components.ConfirmDeleteDialog
import com.vaultgallery.app.ui.components.MediaGridTile
import com.vaultgallery.app.ui.util.FormattingUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotosScreen(
    media: List<MediaEntity>,
    albums: List<AlbumEntity>,
    settings: UserSettings,
    repository: GalleryRepository,
    storage: PrivateStorageManager,
    onOpenMedia: (Long) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAlbumPicker by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }

    val isSelectionMode = selectedIds.isNotEmpty()

    val sortedAndFiltered = remember(media, searchQuery, settings.mediaSortOrder) {
        val filtered = if (searchQuery.isBlank()) {
            media
        } else {
            media.filter { it.fileName.contains(searchQuery.trim(), ignoreCase = true) }
        }
        when (settings.mediaSortOrder) {
            MediaSortOrder.DATE_NEWEST -> filtered.sortedByDescending { it.dateTaken ?: it.dateImported }
            MediaSortOrder.DATE_OLDEST -> filtered.sortedBy { it.dateTaken ?: it.dateImported }
            MediaSortOrder.NAME_ASC -> filtered.sortedBy { it.fileName.lowercase() }
            MediaSortOrder.SIZE_DESC -> filtered.sortedByDescending { it.fileSizeBytes }
        }
    }

    val groupedByDay = remember(sortedAndFiltered, settings.showDateHeaders) {
        if (!settings.showDateHeaders || settings.mediaSortOrder == MediaSortOrder.NAME_ASC || settings.mediaSortOrder == MediaSortOrder.SIZE_DESC) {
            listOf("" to sortedAndFiltered)
        } else {
            sortedAndFiltered.groupBy { FormattingUtils.dayBucketKey(it.dateTaken ?: it.dateImported) }
                .entries
                .map { (_, items) ->
                    val ts = items.first().dateTaken ?: items.first().dateImported
                    FormattingUtils.formatSectionDate(ts) to items
                }
        }
    }

    fun handleImport(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            isImporting = true
            val count = runCatching {
                repository.importUris(uris, intoVault = false, quality = settings.thumbnailQuality)
            }.getOrElse {
                onShowMessage("Import failed: ${it.message}")
                0
            }
            isImporting = false
            if (count > 0) {
                onShowMessage("Imported $count private ${if (count == 1) "item" else "items"}")
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        handleImport(uris)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (isSelectionMode) {
                        Text("${selectedIds.size} selected")
                    } else {
                        Text("Photos", fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (isSelectionMode) {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear selection")
                        }
                    }
                },
                actions = {
                    if (isSelectionMode) {
                        IconButton(onClick = {
                            selectedIds = if (selectedIds.size == sortedAndFiltered.size) {
                                emptySet()
                            } else {
                                sortedAndFiltered.map { it.id }.toSet()
                            }
                        }) {
                            Icon(Icons.Default.SelectAll, contentDescription = "Select all / Deselect all")
                        }
                    } else {
                        IconButton(onClick = {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        }) {
                            Icon(Icons.Default.Search, contentDescription = "Search photos")
                        }
                        IconButton(onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Import media")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Import Photos or Videos")
                }
            }
        },
        bottomBar = {
            if (isSelectionMode) {
                BottomAppBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(onClick = {
                            scope.launch {
                                val intent = repository.buildShareIntent(selectedIds.toList())
                                context.startActivity(intent)
                                selectedIds = emptySet()
                            }
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share")
                        }
                        IconButton(onClick = { showAlbumPicker = true }) {
                            Icon(Icons.Default.DriveFileMove, contentDescription = "Move to album")
                        }
                        IconButton(onClick = {
                            scope.launch {
                                repository.setFavorite(selectedIds.toList(), true)
                                selectedIds = emptySet()
                                onShowMessage("Added to Favourites")
                            }
                        }) {
                            Icon(Icons.Default.Favorite, contentDescription = "Favourite")
                        }
                        IconButton(onClick = {
                            scope.launch {
                                val count = selectedIds.size
                                repository.moveToVault(selectedIds.toList())
                                selectedIds = emptySet()
                                onShowMessage("Moved $count item(s) to Private Vault")
                            }
                        }) {
                            Icon(Icons.Default.Lock, contentDescription = "Move to Vault")
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedVisibility(visible = showSearch && !isSelectionMode) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by filename...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            if (isImporting) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(
                        "Copying media into private internal storage...",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
            }

            if (sortedAndFiltered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching photos" else "Your private gallery is empty",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tap + to import photos & videos privately.\nOriginals remain untouched in your phone gallery.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(settings.gridColumns.coerceIn(2, 5)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    groupedByDay.forEach { (header, items) ->
                        if (header.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = header,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                                )
                            }
                        }
                        items(items, key = { it.id }) { item ->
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
        }
    }

    if (showDeleteConfirm) {
        ConfirmDeleteDialog(
            title = "Delete Permanently?",
            message = "Delete ${selectedIds.size} selected private item(s) permanently from VaultGallery? Originals in your phone's default gallery are not affected.",
            onConfirm = {
                val ids = selectedIds.toList()
                showDeleteConfirm = false
                selectedIds = emptySet()
                scope.launch {
                    repository.deletePermanently(ids)
                    onShowMessage("Deleted ${ids.size} item(s)")
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    if (showAlbumPicker) {
        AlbumPickerDialog(
            albums = albums,
            onSelectAlbum = { albumId ->
                val ids = selectedIds.toList()
                showAlbumPicker = false
                selectedIds = emptySet()
                scope.launch {
                    repository.moveMediaToAlbum(ids, albumId)
                    onShowMessage("Moved ${ids.size} item(s)")
                }
            },
            onCreateNewAlbum = { name ->
                val ids = selectedIds.toList()
                showAlbumPicker = false
                selectedIds = emptySet()
                scope.launch {
                    val newId = repository.createAlbum(name)
                    repository.moveMediaToAlbum(ids, newId)
                    onShowMessage("Moved ${ids.size} item(s) to $name")
                }
            },
            onDismiss = { showAlbumPicker = false }
        )
    }
}
