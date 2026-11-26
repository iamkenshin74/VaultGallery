package com.vaultgallery.app.ui.vault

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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vaultgallery.app.data.db.MediaEntity
import com.vaultgallery.app.data.preferences.UserSettings
import com.vaultgallery.app.data.repository.GalleryRepository
import com.vaultgallery.app.data.storage.PrivateStorageManager
import com.vaultgallery.app.security.AuthManager
import com.vaultgallery.app.security.LockSessionManager
import com.vaultgallery.app.ui.components.ConfirmDeleteDialog
import com.vaultgallery.app.ui.components.MediaGridTile
import com.vaultgallery.app.ui.security.LockGateScreen
import com.vaultgallery.app.ui.security.RecoveryKeyDialog
import com.vaultgallery.app.ui.security.SetupPinDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    vaultMedia: List<MediaEntity>,
    settings: UserSettings,
    repository: GalleryRepository,
    storage: PrivateStorageManager,
    authManager: AuthManager,
    lockSessionManager: LockSessionManager,
    onOpenMedia: (Long) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by authManager.config.collectAsState()
    val isVaultUnlocked by lockSessionManager.isVaultUnlocked.collectAsState()

    var showSetupPin by remember { mutableStateOf(false) }
    var newRecoveryKey by remember { mutableStateOf<String?>(null) }

    if (!authManager.hasAnyCredentialSet()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.EnhancedEncryption,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(60.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text("Set Up Private Vault Protection", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Create a 4–8 digit PIN to encrypt and protect your Private Vault. You can also add Pattern and Fingerprint unlock in Privacy & Security.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(18.dp))
                Button(onClick = { showSetupPin = true }) {
                    Text("Create Vault PIN")
                }
            }
        }
        if (showSetupPin) {
            SetupPinDialog(
                onPinConfirmed = { pin ->
                    val recovery = authManager.setupPin(pin)
                    showSetupPin = false
                    lockSessionManager.unlockVault()
                    if (recovery.isNotEmpty()) newRecoveryKey = recovery
                },
                onDismiss = { showSetupPin = false }
            )
        }
        newRecoveryKey?.let { key ->
            RecoveryKeyDialog(recoveryKey = key, onDismiss = { newRecoveryKey = null })
        }
        return
    }

    if (config.vaultLockEnabled && !isVaultUnlocked) {
        LockGateScreen(
            title = "Private Vault",
            subtitle = "Authenticate to decrypt and view vault media",
            authManager = authManager,
            allowBackNavigation = false,
            onUnlocked = { lockSessionManager.unlockVault() }
        )
        return
    }

    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }
    val isSelectionMode = selectedIds.isNotEmpty()

    val vaultPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isImporting = true
                val count = repository.importUris(uris, intoVault = true, quality = settings.thumbnailQuality)
                isImporting = false
                onShowMessage("Encrypted & imported $count item(s) into Vault")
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
                        Text("Private Vault", fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    if (isSelectionMode) {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                actions = {
                    if (isSelectionMode) {
                        IconButton(onClick = {
                            selectedIds = if (selectedIds.size == vaultMedia.size) emptySet() else vaultMedia.map { it.id }.toSet()
                        }) {
                            Icon(Icons.Default.SelectAll, contentDescription = "Select all")
                        }
                    } else {
                        IconButton(onClick = {
                            lockSessionManager.lockVault()
                            onShowMessage("Vault locked")
                        }) {
                            Icon(Icons.Default.Lock, contentDescription = "Lock Vault now")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    onClick = {
                        vaultPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Import directly to Vault")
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
                        IconButton(onClick = {
                            scope.launch {
                                val count = selectedIds.size
                                repository.restoreFromVault(selectedIds.toList())
                                selectedIds = emptySet()
                                onShowMessage("Restored $count item(s) to Gallery")
                            }
                        }) {
                            Icon(Icons.Default.LockOpen, contentDescription = "Restore to Gallery")
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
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
                        "Encrypting with AES-256-GCM...",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
            }

            if (vaultMedia.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(
                            imageVector = Icons.Default.EnhancedEncryption,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("Private Vault is Empty", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Items here are encrypted with Android Keystore AES-256-GCM and hidden from the main gallery.",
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
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(vaultMedia, key = { it.id }) { item ->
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

    if (showDeleteConfirm) {
        ConfirmDeleteDialog(
            title = "Delete Permanently from Vault?",
            message = "Permanently erase ${selectedIds.size} encrypted item(s)? This cannot be undone.",
            onConfirm = {
                val ids = selectedIds.toList()
                showDeleteConfirm = false
                selectedIds = emptySet()
                scope.launch {
                    repository.deletePermanently(ids)
                    onShowMessage("Permanently deleted ${ids.size} item(s)")
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}
