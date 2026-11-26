package com.vaultgallery.app.ui.security

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun SetupPinDialog(
    onPinConfirmed: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember { mutableStateOf(1) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (step == 1) "Create 4–8 Digit PIN" else "Confirm PIN") },
        text = {
            Column {
                OutlinedTextField(
                    value = if (step == 1) firstPin else confirmPin,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() }.take(8)
                        error = null
                        if (step == 1) firstPin = filtered else confirmPin = filtered
                    },
                    label = { Text(if (step == 1) "Enter PIN (4–8 digits)" else "Re-enter PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (step == 1) {
                    if (firstPin.length in 4..8) {
                        step = 2
                    } else {
                        error = "PIN must be 4 to 8 digits"
                    }
                } else {
                    if (confirmPin == firstPin) {
                        onPinConfirmed(firstPin)
                    } else {
                        error = "PINs do not match"
                        confirmPin = ""
                    }
                }
            }) {
                Text(if (step == 1) "Next" else "Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SetupPatternDialog(
    onPatternConfirmed: (List<Int>) -> Unit,
    onDismiss: () -> Unit
) {
    var firstPattern by remember { mutableStateOf<List<Int>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (firstPattern == null) "Draw Unlock Pattern" else "Confirm Pattern") },
        text = {
            Column {
                Text(
                    text = if (firstPattern == null) "Connect at least 4 dots" else "Draw the same pattern again to confirm",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (error != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(12.dp))
                PatternLockGrid(
                    isError = error != null,
                    onPatternComplete = { drawn ->
                        if (firstPattern == null) {
                            if (drawn.size < 4) {
                                error = "Connect at least 4 dots"
                            } else {
                                error = null
                                firstPattern = drawn
                            }
                        } else {
                            if (drawn == firstPattern) {
                                onPatternConfirmed(drawn)
                            } else {
                                error = "Patterns did not match. Try again."
                            }
                        }
                    }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RecoveryKeyDialog(
    recoveryKey: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Your Offline Recovery Key") },
        text = {
            Column {
                Text(
                    "Store this key somewhere safe offline. If you ever forget your PIN or Pattern, you can use it to unlock VaultGallery.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = recoveryKey,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("I Saved It") }
        }
    )
}
