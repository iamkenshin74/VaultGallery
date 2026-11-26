package com.vaultgallery.app.ui.security

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.vaultgallery.app.security.AuthManager
import com.vaultgallery.app.security.AuthMethod
import kotlinx.coroutines.delay

@Composable
fun LockGateScreen(
    title: String,
    subtitle: String,
    authManager: AuthManager,
    allowBackNavigation: Boolean = false,
    onBack: () -> Unit = {},
    onUnlocked: () -> Unit
) {
    // Prevent bypassing sensitive lock screens (like App Lock or Vault) via back button
    BackHandler(enabled = !allowBackNavigation) { /* intentionally blocked */ }

    val context = LocalContext.current
    val config by authManager.config.collectAsState()

    var activeMethod by remember(config.preferredMethod, config.isPinSet, config.isPatternSet) {
        mutableStateOf(
            when {
                config.preferredMethod == AuthMethod.PATTERN && config.isPatternSet -> AuthMethod.PATTERN
                config.isPinSet -> AuthMethod.PIN
                config.isPatternSet -> AuthMethod.PATTERN
                else -> AuthMethod.PIN
            }
        )
    }

    var pinInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutSeconds by remember { mutableIntStateOf(authManager.remainingLockoutSeconds()) }
    var showRecoveryDialog by remember { mutableStateOf(false) }

    LaunchedEffect(config.lockoutUntilMs) {
        lockoutSeconds = authManager.remainingLockoutSeconds()
        while (lockoutSeconds > 0) {
            delay(1000L)
            lockoutSeconds = authManager.remainingLockoutSeconds()
        }
    }

    fun triggerBiometric() {
        val activity = context as? FragmentActivity ?: return
        authManager.showBiometricPrompt(
            activity = activity,
            title = title,
            subtitle = "Verify your fingerprint to continue",
            onSuccess = onUnlocked,
            onFailure = { msg -> errorMessage = msg }
        )
    }

    LaunchedEffect(Unit) {
        if (config.fingerprintEnabled && config.fingerprintAvailable && lockoutSeconds == 0) {
            triggerBiometric()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (allowBackNavigation) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        TextButton(onClick = onBack) { Text("Back") }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(title, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (lockoutSeconds > 0) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Too many failed attempts. Try again in ${lockoutSeconds}s",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (errorMessage != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (activeMethod == AuthMethod.PIN && config.isPinSet) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val dotCount = maxOf(4, pinInput.length)
                        repeat(dotCount) { index ->
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (index < pinInput.length) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline
                                    )
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    PinKeypad(
                        enabled = lockoutSeconds == 0,
                        onDigit = { d ->
                            if (pinInput.length < 8) {
                                errorMessage = null
                                pinInput += d
                            }
                        },
                        onBackspace = {
                            if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                        },
                        onSubmit = {
                            if (pinInput.length >= 4) {
                                if (authManager.verifyPin(pinInput)) {
                                    pinInput = ""
                                    onUnlocked()
                                } else {
                                    pinInput = ""
                                    errorMessage = "Incorrect PIN"
                                }
                            }
                        }
                    )
                }
            } else if (config.isPatternSet) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PatternLockGrid(
                        isError = errorMessage != null,
                        onPatternComplete = { pattern ->
                            if (lockoutSeconds > 0) return@PatternLockGrid
                            if (authManager.verifyPattern(pattern)) {
                                errorMessage = null
                                onUnlocked()
                            } else {
                                errorMessage = "Incorrect pattern"
                            }
                        }
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (config.fingerprintEnabled && config.fingerprintAvailable) {
                        IconButton(
                            onClick = { triggerBiometric() },
                            enabled = lockoutSeconds == 0
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = "Use Fingerprint",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    if (config.isPinSet && config.isPatternSet) {
                        TextButton(onClick = {
                            errorMessage = null
                            pinInput = ""
                            activeMethod = if (activeMethod == AuthMethod.PIN) AuthMethod.PATTERN else AuthMethod.PIN
                        }) {
                            Text(if (activeMethod == AuthMethod.PIN) "Use Pattern" else "Use PIN")
                        }
                    }
                    if (config.isRecoveryKeySet) {
                        TextButton(onClick = { showRecoveryDialog = true }) {
                            Text("Forgot?")
                        }
                    }
                }
            }
        }
    }

    if (showRecoveryDialog) {
        var recoveryInput by remember { mutableStateOf("") }
        var recoveryError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showRecoveryDialog = false },
            title = { Text("Offline Recovery Key") },
            text = {
                Column {
                    Text(
                        "Enter the 12-character Recovery Key generated when you set up your lock.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = recoveryInput,
                        onValueChange = {
                            recoveryInput = it
                            recoveryError = null
                        },
                        label = { Text("XXXX-XXXX-XXXX") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (recoveryError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(recoveryError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (authManager.verifyRecoveryKey(recoveryInput)) {
                        showRecoveryDialog = false
                        onUnlocked()
                    } else {
                        recoveryError = "Invalid recovery key"
                    }
                }) {
                    Text("Verify & Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRecoveryDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PinKeypad(
    enabled: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("DEL", "0", "OK")
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { key ->
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(enabled = enabled) {
                                when (key) {
                                    "DEL" -> onBackspace()
                                    "OK" -> onSubmit()
                                    else -> onDigit(key)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when (key) {
                            "DEL" -> Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace")
                            "OK" -> Text("OK", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            else -> Text(key, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
    }
}
