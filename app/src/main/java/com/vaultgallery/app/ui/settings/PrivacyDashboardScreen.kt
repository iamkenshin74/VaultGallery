package com.vaultgallery.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vaultgallery.app.data.preferences.UserSettings
import com.vaultgallery.app.data.repository.GalleryRepository
import com.vaultgallery.app.security.AuthManager
import com.vaultgallery.app.security.CryptoManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyDashboardScreen(
    settings: UserSettings,
    authManager: AuthManager,
    cryptoManager: CryptoManager,
    repository: GalleryRepository,
    onBack: () -> Unit,
    onOpenSecuritySettings: () -> Unit
) {
    val config by authManager.config.collectAsState()
    val lockedAlbumCount by repository.observeLockedAlbumCount().collectAsState(initial = 0)
    val keystoreReady = cryptoManager.isKeystoreReady()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Privacy Dashboard", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                "100% Offline Privacy Architecture",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "No INTERNET permission • App-private storage • Zero cloud sync",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            item {
                DashboardStatusRow(
                    title = "Main App Lock",
                    status = if (config.appLockEnabled) "Enabled" else "Disabled",
                    isProtected = config.appLockEnabled
                )
            }
            item {
                DashboardStatusRow(
                    title = "PIN Protection",
                    status = if (config.isPinSet) "Configured (PBKDF2-SHA256)" else "Not set",
                    isProtected = config.isPinSet
                )
            }
            item {
                DashboardStatusRow(
                    title = "Pattern Protection",
                    status = if (config.isPatternSet) "Configured (PBKDF2-SHA256)" else "Not set",
                    isProtected = config.isPatternSet
                )
            }
            item {
                DashboardStatusRow(
                    title = "Fingerprint Biometrics",
                    status = when {
                        !config.fingerprintAvailable -> "Unavailable on device"
                        config.fingerprintEnabled -> "Enabled"
                        else -> "Available (Disabled)"
                    },
                    isProtected = config.fingerprintEnabled
                )
            }
            item {
                DashboardStatusRow(
                    title = "Private Vault Protection",
                    status = if (config.vaultLockEnabled) "Locked & Protected" else "Unlocked",
                    isProtected = config.vaultLockEnabled
                )
            }
            item {
                DashboardStatusRow(
                    title = "Individual Album Locks",
                    status = if (lockedAlbumCount > 0) "$lockedAlbumCount album(s) locked" else "None locked",
                    isProtected = lockedAlbumCount > 0 || config.privateAlbumsLockEnabled
                )
            }
            item {
                DashboardStatusRow(
                    title = "Automatic Lock",
                    status = settings.autoLockMode.label,
                    isProtected = true
                )
            }
            item {
                DashboardStatusRow(
                    title = "Vault Encryption",
                    status = if (keystoreReady) "AES-256-GCM (Android Keystore)" else "Keystore unavailable",
                    isProtected = keystoreReady
                )
            }

            item {
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onOpenSecuritySettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Configure Security Settings")
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun DashboardStatusRow(
    title: String,
    status: String,
    isProtected: Boolean
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (isProtected) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isProtected) Color(0xFF22C55E) else Color(0xFFF59E0B)
            )
        }
    }
}
