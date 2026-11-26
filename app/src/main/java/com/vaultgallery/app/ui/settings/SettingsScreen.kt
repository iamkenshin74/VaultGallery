package com.vaultgallery.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pattern
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vaultgallery.app.BuildConfig
import com.vaultgallery.app.data.db.AlbumEntity
import com.vaultgallery.app.data.db.StorageStats
import com.vaultgallery.app.data.preferences.AppPreferences
import com.vaultgallery.app.data.preferences.AutoLockMode
import com.vaultgallery.app.data.preferences.MediaSortOrder
import com.vaultgallery.app.data.preferences.ThemeMode
import com.vaultgallery.app.data.preferences.ThumbnailQuality
import com.vaultgallery.app.data.preferences.ThumbnailSize
import com.vaultgallery.app.data.preferences.UserSettings
import com.vaultgallery.app.data.repository.GalleryRepository
import com.vaultgallery.app.data.storage.PrivateStorageManager
import com.vaultgallery.app.security.AuthManager
import com.vaultgallery.app.security.AuthMethod
import com.vaultgallery.app.security.LockSessionManager
import com.vaultgallery.app.ui.security.RecoveryKeyDialog
import com.vaultgallery.app.ui.security.SetupPatternDialog
import com.vaultgallery.app.ui.security.SetupPinDialog
import com.vaultgallery.app.ui.util.FormattingUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    preferences: AppPreferences,
    repository: GalleryRepository,
    storage: PrivateStorageManager,
    authManager: AuthManager,
    lockSessionManager: LockSessionManager,
    albums: List<AlbumEntity>,
    onOpenPrivacyDashboard: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val config by authManager.config.collectAsState()
    val stats by repository.observeStorageStats().collectAsState(initial = StorageStats(0L, 0, 0, 0))
    val albumCount by repository.observeAlbumCount().collectAsState(initial = 0)

    var showThemeDialog by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showAutoLockDialog by remember { mutableStateOf(false) }
    var showPreferredAuthDialog by remember { mutableStateOf(false) }
    var showThumbSizeDialog by remember { mutableStateOf(false) }
    var showThumbQualityDialog by remember { mutableStateOf(false) }
    var showAlbumLocksDialog by remember { mutableStateOf(false) }
    var showSetupPin by remember { mutableStateOf(false) }
    var showSetupPattern by remember { mutableStateOf(false) }
    var recoveryKeyToShow by remember { mutableStateOf<String?>(null) }
    var showAboutDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            item { SectionHeader("Appearance") }
            item {
                ListItem(
                    headlineContent = { Text("Theme") },
                    supportingContent = { Text(settings.themeMode.label) },
                    leadingContent = { Icon(Icons.Default.DarkMode, contentDescription = null) },
                    modifier = Modifier.clickable { showThemeDialog = true }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Thumbnail Size") },
                    supportingContent = { Text(settings.thumbnailSize.label) },
                    leadingContent = { Icon(Icons.Default.GridView, contentDescription = null) },
                    modifier = Modifier.clickable { showThumbSizeDialog = true }
                )
            }
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text("Grid Columns: ${settings.gridColumns}", style = MaterialTheme.typography.bodyLarge)
                    Slider(
                        value = settings.gridColumns.toFloat(),
                        onValueChange = { scope.launch { preferences.setGridColumns(it.toInt()) } },
                        valueRange = 2f..5f,
                        steps = 2
                    )
                }
            }

            item { HorizontalDivider(); SectionHeader("Privacy & Security") }
            item {
                ListItem(
                    headlineContent = { Text("Privacy Dashboard") },
                    supportingContent = { Text("View live protection, lock & encryption status") },
                    leadingContent = { Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clickable { onOpenPrivacyDashboard() }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("PIN Lock") },
                    supportingContent = { Text(if (config.isPinSet) "Configured (Tap to change)" else "Not configured") },
                    leadingContent = { Icon(Icons.Default.Pin, contentDescription = null) },
                    modifier = Modifier.clickable { showSetupPin = true }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Pattern Lock (3×3)") },
                    supportingContent = { Text(if (config.isPatternSet) "Configured (Tap to change)" else "Not configured") },
                    leadingContent = { Icon(Icons.Default.Pattern, contentDescription = null) },
                    modifier = Modifier.clickable { showSetupPattern = true }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Fingerprint Authentication") },
                    supportingContent = {
                        Text(
                            if (config.fingerprintAvailable) "Use device fingerprint via BiometricPrompt"
                            else "No fingerprint enrolled on device"
                        )
                    },
                    leadingContent = { Icon(Icons.Default.Fingerprint, contentDescription = null) },
                    trailingContent = {
                        Switch(
                            checked = config.fingerprintEnabled,
                            enabled = config.fingerprintAvailable && authManager.hasAnyCredentialSet(),
                            onCheckedChange = { authManager.setFingerprintEnabled(it) }
                        )
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Preferred Unlock Method") },
                    supportingContent = { Text(config.preferredMethod.label) },
                    leadingContent = { Icon(Icons.Default.Security, contentDescription = null) },
                    modifier = Modifier.clickable { showPreferredAuthDialog = true }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Main Application Lock") },
                    supportingContent = { Text("Require authentication when opening VaultGallery") },
                    leadingContent = { Icon(Icons.Default.Lock, contentDescription = null) },
                    trailingContent = {
                        Switch(
                            checked = config.appLockEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !authManager.hasAnyCredentialSet()) {
                                    onShowMessage("Set up a PIN or Pattern first")
                                } else {
                                    authManager.setAppLockEnabled(enabled)
                                }
                            }
                        )
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Private Vault Lock") },
                    supportingContent = { Text("Require authentication before opening Private Vault") },
                    trailingContent = {
                        Switch(
                            checked = config.vaultLockEnabled,
                            onCheckedChange = { authManager.setVaultLockEnabled(it) }
                        )
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Private Albums Lock") },
                    supportingContent = { Text("Lock all albums behind authentication") },
                    trailingContent = {
                        Switch(
                            checked = config.privateAlbumsLockEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !authManager.hasAnyCredentialSet()) {
                                    onShowMessage("Set up a PIN or Pattern first")
                                } else {
                                    authManager.setPrivateAlbumsLockEnabled(enabled)
                                }
                            }
                        )
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Settings Lock") },
                    supportingContent = { Text("Require authentication to open Settings") },
                    trailingContent = {
                        Switch(
                            checked = config.settingsLockEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !authManager.hasAnyCredentialSet()) {
                                    onShowMessage("Set up a PIN or Pattern first")
                                } else {
                                    authManager.setSettingsLockEnabled(enabled)
                                }
                            }
                        )
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Individual Album Locks") },
                    supportingContent = { Text("Manage per-album locks (${albums.count { it.isLocked }} locked)") },
                    leadingContent = { Icon(Icons.Default.Folder, contentDescription = null) },
                    modifier = Modifier.clickable { showAlbumLocksDialog = true }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Automatic Locking") },
                    supportingContent = { Text(settings.autoLockMode.label) },
                    leadingContent = { Icon(Icons.Default.Timer, contentDescription = null) },
                    modifier = Modifier.clickable { showAutoLockDialog = true }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Screenshot & Recents Protection (Global)") },
                    supportingContent = { Text("Always active in Vault & Lock screens; toggle for entire app") },
                    trailingContent = {
                        Switch(
                            checked = settings.flagSecureGlobal,
                            onCheckedChange = { scope.launch { preferences.setFlagSecureGlobal(it) } }
                        )
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Generate New Recovery Key") },
                    supportingContent = { Text("Create an offline recovery code for PIN/Pattern reset") },
                    leadingContent = { Icon(Icons.Default.Key, contentDescription = null) },
                    modifier = Modifier.clickable {
                        recoveryKeyToShow = authManager.regenerateRecoveryKey()
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Lock App & Vault Now") },
                    supportingContent = { Text("Immediately lock all active unlock sessions") },
                    leadingContent = { Icon(Icons.Default.Lock, contentDescription = null) },
                    modifier = Modifier.clickable {
                        lockSessionManager.lockAllNow()
                        onShowMessage("All sessions locked")
                    }
                )
            }

            item { HorizontalDivider(); SectionHeader("Gallery") }
            item {
                ListItem(
                    headlineContent = { Text("Default Sorting") },
                    supportingContent = { Text(settings.mediaSortOrder.label) },
                    leadingContent = { Icon(Icons.Default.Sort, contentDescription = null) },
                    modifier = Modifier.clickable { showSortDialog = true }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Date Section Headers") },
                    supportingContent = { Text("Group photos by date in grid view") },
                    trailingContent = {
                        Switch(
                            checked = settings.showDateHeaders,
                            onCheckedChange = { scope.launch { preferences.setShowDateHeaders(it) } }
                        )
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Auto-Play Videos") },
                    trailingContent = {
                        Switch(
                            checked = settings.videoAutoPlay,
                            onCheckedChange = { scope.launch { preferences.setVideoAutoPlay(it) } }
                        )
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Start Videos Muted") },
                    trailingContent = {
                        Switch(
                            checked = settings.videoStartMuted,
                            onCheckedChange = { scope.launch { preferences.setVideoStartMuted(it) } }
                        )
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Thumbnail Quality") },
                    supportingContent = { Text(settings.thumbnailQuality.label) },
                    modifier = Modifier.clickable { showThumbQualityDialog = true }
                )
            }

            item { HorizontalDivider(); SectionHeader("Storage") }
            item {
                ListItem(
                    headlineContent = { Text("Total Private Storage Used") },
                    supportingContent = { Text(FormattingUtils.formatBytes(stats.totalBytes)) }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Private Media Breakdown") },
                    supportingContent = {
                        Text("${stats.photoCount} Photos • ${stats.videoCount} Videos • $albumCount Albums • ${stats.vaultCount} in Vault")
                    }
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Clear Export & Cache Files") },
                    supportingContent = { Text("Current cache: ${FormattingUtils.formatBytes(storage.getCacheSizeBytes())}") },
                    leadingContent = { Icon(Icons.Default.CleaningServices, contentDescription = null) },
                    modifier = Modifier.clickable {
                        val freed = storage.clearThumbnailAndShareCache()
                        onShowMessage("Cleared ${FormattingUtils.formatBytes(freed)}")
                    }
                )
            }

            item { HorizontalDivider(); SectionHeader("General") }
            item {
                ListItem(
                    headlineContent = { Text("About VaultGallery & Privacy") },
                    supportingContent = { Text("Version ${BuildConfig.VERSION_NAME} • 100% Offline") },
                    leadingContent = { Icon(Icons.Default.Info, contentDescription = null) },
                    modifier = Modifier.clickable { showAboutDialog = true }
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showThemeDialog) {
        SingleChoiceDialog(
            title = "Select Theme",
            options = ThemeMode.entries.map { it to it.label },
            selected = settings.themeMode,
            onSelect = {
                showThemeDialog = false
                scope.launch { preferences.setThemeMode(it) }
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showThumbSizeDialog) {
        SingleChoiceDialog(
            title = "Thumbnail Size",
            options = ThumbnailSize.entries.map { it to it.label },
            selected = settings.thumbnailSize,
            onSelect = {
                showThumbSizeDialog = false
                scope.launch { preferences.setThumbnailSize(it) }
            },
            onDismiss = { showThumbSizeDialog = false }
        )
    }

    if (showThumbQualityDialog) {
        SingleChoiceDialog(
            title = "Thumbnail Quality",
            options = ThumbnailQuality.entries.map { it to it.label },
            selected = settings.thumbnailQuality,
            onSelect = {
                showThumbQualityDialog = false
                scope.launch { preferences.setThumbnailQuality(it) }
            },
            onDismiss = { showThumbQualityDialog = false }
        )
    }

    if (showSortDialog) {
        SingleChoiceDialog(
            title = "Default Sorting",
            options = MediaSortOrder.entries.map { it to it.label },
            selected = settings.mediaSortOrder,
            onSelect = {
                showSortDialog = false
                scope.launch { preferences.setMediaSortOrder(it) }
            },
            onDismiss = { showSortDialog = false }
        )
    }

    if (showAutoLockDialog) {
        SingleChoiceDialog(
            title = "Automatic Locking",
            options = AutoLockMode.entries.map { it to it.label },
            selected = settings.autoLockMode,
            onSelect = {
                showAutoLockDialog = false
                scope.launch { preferences.setAutoLockMode(it) }
            },
            onDismiss = { showAutoLockDialog = false }
        )
    }

    if (showPreferredAuthDialog) {
        SingleChoiceDialog(
            title = "Preferred Unlock Method",
            options = AuthMethod.entries.map { it to it.label },
            selected = config.preferredMethod,
            onSelect = {
                showPreferredAuthDialog = false
                authManager.setPreferredMethod(it)
            },
            onDismiss = { showPreferredAuthDialog = false }
        )
    }

    if (showAlbumLocksDialog) {
        AlertDialog(
            onDismissRequest = { showAlbumLocksDialog = false },
            title = { Text("Individual Album Locks") },
            text = {
                if (albums.isEmpty()) {
                    Text("No albums created yet.")
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(albums, key = { it.id }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(album.name, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = album.isLocked,
                                    onCheckedChange = { lock ->
                                        if (lock && !authManager.hasAnyCredentialSet()) {
                                            onShowMessage("Set up a PIN or Pattern first")
                                        } else {
                                            scope.launch { repository.setAlbumLocked(album.id, lock) }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAlbumLocksDialog = false }) { Text("Done") }
            }
        )
    }

    if (showSetupPin) {
        SetupPinDialog(
            onPinConfirmed = { pin ->
                val recovery = authManager.setupPin(pin)
                showSetupPin = false
                if (recovery.isNotEmpty()) recoveryKeyToShow = recovery
                onShowMessage("PIN saved")
            },
            onDismiss = { showSetupPin = false }
        )
    }

    if (showSetupPattern) {
        SetupPatternDialog(
            onPatternConfirmed = { pattern ->
                val recovery = authManager.setupPattern(pattern)
                showSetupPattern = false
                if (recovery.isNotEmpty()) recoveryKeyToShow = recovery
                onShowMessage("Pattern saved")
            },
            onDismiss = { showSetupPattern = false }
        )
    }

    recoveryKeyToShow?.let { key ->
        RecoveryKeyDialog(recoveryKey = key, onDismiss = { recoveryKeyToShow = null })
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("About VaultGallery") },
            text = {
                Text(
                    "VaultGallery v${BuildConfig.VERSION_NAME}\n\n" +
                        "• 100% Offline: No INTERNET permission, no analytics, no cloud sync.\n" +
                        "• Private Internal Storage: Imported photos and videos are copied into app-private internal storage, invisible to MediaStore, WhatsApp, Telegram, and other apps.\n" +
                        "• Private Vault: Encrypted with AES-256-GCM backed by Android Keystore.\n" +
                        "• Scoped Sharing: Temporary copies are created only when you explicitly share via FileProvider."
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp)
    )
}

@Composable
private fun <T> SingleChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(value) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = value == selected, onClick = { onSelect(value) })
                        Text(label, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
