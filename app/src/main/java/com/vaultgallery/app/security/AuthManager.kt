package com.vaultgallery.app.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class AuthMethod(val label: String) {
    PIN("PIN"),
    PATTERN("Pattern"),
    FINGERPRINT("Fingerprint")
}

data class SecurityConfig(
    val isPinSet: Boolean = false,
    val isPatternSet: Boolean = false,
    val isRecoveryKeySet: Boolean = false,
    val fingerprintEnabled: Boolean = false,
    val fingerprintAvailable: Boolean = false,
    val preferredMethod: AuthMethod = AuthMethod.PIN,
    val appLockEnabled: Boolean = false,
    val privateAlbumsLockEnabled: Boolean = false,
    val vaultLockEnabled: Boolean = true,
    val settingsLockEnabled: Boolean = false,
    val failedAttempts: Int = 0,
    val lockoutUntilMs: Long = 0L
)

class AuthManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "vault_gallery_secure_auth"
        private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
        private const val PBKDF2_ITERATIONS = 100_000
        private const val KEY_LENGTH_BITS = 256
        private const val MAX_ATTEMPTS_BEFORE_COOLDOWN = 5
        private const val COOLDOWN_DURATION_MS = 30_000L

        private const val K_PIN_HASH = "pin_hash"
        private const val K_PIN_SALT = "pin_salt"
        private const val K_PATTERN_HASH = "pattern_hash"
        private const val K_PATTERN_SALT = "pattern_salt"
        private const val K_RECOVERY_HASH = "recovery_hash"
        private const val K_RECOVERY_SALT = "recovery_salt"
        private const val K_FINGERPRINT_ENABLED = "fingerprint_enabled"
        private const val K_PREFERRED_METHOD = "preferred_method"
        private const val K_APP_LOCK = "app_lock"
        private const val K_ALBUMS_LOCK = "albums_lock"
        private const val K_VAULT_LOCK = "vault_lock"
        private const val K_SETTINGS_LOCK = "settings_lock"
        private const val K_FAILED_ATTEMPTS = "failed_attempts"
        private const val K_LOCKOUT_UNTIL = "lockout_until"
    }

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<SecurityConfig> = _config.asStateFlow()

    fun refreshConfig() {
        _config.value = loadConfig()
    }

    fun isBiometricAvailable(): Boolean {
        val manager = BiometricManager.from(context)
        val result = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun hasAnyCredentialSet(): Boolean {
        val c = _config.value
        return c.isPinSet || c.isPatternSet
    }

    private fun loadConfig(): SecurityConfig {
        val isPin = prefs.contains(K_PIN_HASH) && prefs.contains(K_PIN_SALT)
        val isPattern = prefs.contains(K_PATTERN_HASH) && prefs.contains(K_PATTERN_SALT)
        val isRecovery = prefs.contains(K_RECOVERY_HASH) && prefs.contains(K_RECOVERY_SALT)
        val bioAvail = isBiometricAvailable()
        val bioEnabled = prefs.getBoolean(K_FINGERPRINT_ENABLED, false) && bioAvail
        val prefMethod = prefs.getString(K_PREFERRED_METHOD, AuthMethod.PIN.name)
            ?.let { runCatching { AuthMethod.valueOf(it) }.getOrNull() }
            ?: AuthMethod.PIN

        return SecurityConfig(
            isPinSet = isPin,
            isPatternSet = isPattern,
            isRecoveryKeySet = isRecovery,
            fingerprintEnabled = bioEnabled,
            fingerprintAvailable = bioAvail,
            preferredMethod = prefMethod,
            appLockEnabled = prefs.getBoolean(K_APP_LOCK, false),
            privateAlbumsLockEnabled = prefs.getBoolean(K_ALBUMS_LOCK, false),
            vaultLockEnabled = prefs.getBoolean(K_VAULT_LOCK, true),
            settingsLockEnabled = prefs.getBoolean(K_SETTINGS_LOCK, false),
            failedAttempts = prefs.getInt(K_FAILED_ATTEMPTS, 0),
            lockoutUntilMs = prefs.getLong(K_LOCKOUT_UNTIL, 0L)
        )
    }

    fun setupPin(pin: String): String {
        require(pin.length in 4..8 && pin.all { it.isDigit() }) {
            "PIN must be 4 to 8 digits"
        }
        val salt = generateSalt()
        val hash = pbkdf2(pin, salt)
        prefs.edit()
            .putString(K_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putString(K_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putInt(K_FAILED_ATTEMPTS, 0)
            .putLong(K_LOCKOUT_UNTIL, 0L)
            .apply()
        val recoveryKey = ensureRecoveryKey()
        refreshConfig()
        return recoveryKey
    }

    fun removePin() {
        prefs.edit().remove(K_PIN_HASH).remove(K_PIN_SALT).apply()
        if (_config.value.preferredMethod == AuthMethod.PIN && prefs.contains(K_PATTERN_HASH)) {
            prefs.edit().putString(K_PREFERRED_METHOD, AuthMethod.PATTERN.name).apply()
        }
        refreshConfig()
    }

    fun verifyPin(pin: String): Boolean {
        if (isLockedOut()) return false
        val hashStr = prefs.getString(K_PIN_HASH, null) ?: return false
        val saltStr = prefs.getString(K_PIN_SALT, null) ?: return false
        val expectedHash = Base64.decode(hashStr, Base64.NO_WRAP)
        val salt = Base64.decode(saltStr, Base64.NO_WRAP)
        val actualHash = pbkdf2(pin, salt)
        val match = MessageDigest.isEqual(expectedHash, actualHash)
        handleVerificationResult(match)
        return match
    }

    fun setupPattern(pattern: List<Int>): String {
        require(pattern.size >= 4) { "Pattern must connect at least 4 dots" }
        val serialized = pattern.joinToString("-")
        val salt = generateSalt()
        val hash = pbkdf2(serialized, salt)
        prefs.edit()
            .putString(K_PATTERN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putString(K_PATTERN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putInt(K_FAILED_ATTEMPTS, 0)
            .putLong(K_LOCKOUT_UNTIL, 0L)
            .apply()
        val recoveryKey = ensureRecoveryKey()
        refreshConfig()
        return recoveryKey
    }

    fun removePattern() {
        prefs.edit().remove(K_PATTERN_HASH).remove(K_PATTERN_SALT).apply()
        if (_config.value.preferredMethod == AuthMethod.PATTERN && prefs.contains(K_PIN_HASH)) {
            prefs.edit().putString(K_PREFERRED_METHOD, AuthMethod.PIN.name).apply()
        }
        refreshConfig()
    }

    fun verifyPattern(pattern: List<Int>): Boolean {
        if (isLockedOut()) return false
        val hashStr = prefs.getString(K_PATTERN_HASH, null) ?: return false
        val saltStr = prefs.getString(K_PATTERN_SALT, null) ?: return false
        val expectedHash = Base64.decode(hashStr, Base64.NO_WRAP)
        val salt = Base64.decode(saltStr, Base64.NO_WRAP)
        val actualHash = pbkdf2(pattern.joinToString("-"), salt)
        val match = MessageDigest.isEqual(expectedHash, actualHash)
        handleVerificationResult(match)
        return match
    }

    fun regenerateRecoveryKey(): String {
        val code = generateRecoveryCode()
        val salt = generateSalt()
        val hash = pbkdf2(normalizeRecovery(code), salt)
        prefs.edit()
            .putString(K_RECOVERY_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putString(K_RECOVERY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .apply()
        refreshConfig()
        return code
    }

    private fun ensureRecoveryKey(): String {
        if (prefs.contains(K_RECOVERY_HASH)) return ""
        return regenerateRecoveryKey()
    }

    fun verifyRecoveryKey(code: String): Boolean {
        val hashStr = prefs.getString(K_RECOVERY_HASH, null) ?: return false
        val saltStr = prefs.getString(K_RECOVERY_SALT, null) ?: return false
        val expectedHash = Base64.decode(hashStr, Base64.NO_WRAP)
        val salt = Base64.decode(saltStr, Base64.NO_WRAP)
        val actualHash = pbkdf2(normalizeRecovery(code), salt)
        val match = MessageDigest.isEqual(expectedHash, actualHash)
        if (match) {
            prefs.edit()
                .putInt(K_FAILED_ATTEMPTS, 0)
                .putLong(K_LOCKOUT_UNTIL, 0L)
                .apply()
            refreshConfig()
        }
        return match
    }

    fun setFingerprintEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(K_FINGERPRINT_ENABLED, enabled).apply()
        refreshConfig()
    }

    fun setPreferredMethod(method: AuthMethod) {
        prefs.edit().putString(K_PREFERRED_METHOD, method.name).apply()
        refreshConfig()
    }

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(K_APP_LOCK, enabled).apply()
        refreshConfig()
    }

    fun setPrivateAlbumsLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(K_ALBUMS_LOCK, enabled).apply()
        refreshConfig()
    }

    fun setVaultLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(K_VAULT_LOCK, enabled).apply()
        refreshConfig()
    }

    fun setSettingsLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(K_SETTINGS_LOCK, enabled).apply()
        refreshConfig()
    }

    fun isLockedOut(): Boolean {
        val until = prefs.getLong(K_LOCKOUT_UNTIL, 0L)
        return System.currentTimeMillis() < until
    }

    fun remainingLockoutSeconds(): Int {
        val until = prefs.getLong(K_LOCKOUT_UNTIL, 0L)
        val diff = until - System.currentTimeMillis()
        return if (diff > 0) ((diff + 999) / 1000).toInt() else 0
    }

    fun showBiometricPrompt(
        activity: FragmentActivity,
        title: String = "Unlock VaultGallery",
        subtitle: String = "Authenticate using your fingerprint",
        negativeButtonText: String = "Use PIN / Pattern",
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    handleVerificationResult(true)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onFailure(errString.toString())
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onFailure("Fingerprint not recognized")
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeButtonText)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .build()
        prompt.authenticate(info)
    }

    private fun handleVerificationResult(success: Boolean) {
        if (success) {
            prefs.edit()
                .putInt(K_FAILED_ATTEMPTS, 0)
                .putLong(K_LOCKOUT_UNTIL, 0L)
                .apply()
        } else {
            val attempts = prefs.getInt(K_FAILED_ATTEMPTS, 0) + 1
            val editor = prefs.edit().putInt(K_FAILED_ATTEMPTS, attempts)
            if (attempts >= MAX_ATTEMPTS_BEFORE_COOLDOWN) {
                val multiplier = (attempts - MAX_ATTEMPTS_BEFORE_COOLDOWN + 1).coerceAtMost(4)
                editor.putLong(K_LOCKOUT_UNTIL, System.currentTimeMillis() + COOLDOWN_DURATION_MS * multiplier)
            }
            editor.apply()
        }
        refreshConfig()
    }

    private fun generateSalt(): ByteArray = ByteArray(16).apply { SecureRandom().nextBytes(this) }

    private fun pbkdf2(input: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(input.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
        return factory.generateSecret(spec).encoded
    }

    private fun generateRecoveryCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        return (1..12).map { alphabet[random.nextInt(alphabet.length)] }
            .chunked(4)
            .joinToString("-") { it.joinToString("") }
    }

    private fun normalizeRecovery(code: String): String =
        code.uppercase().replace("-", "").replace(" ", "").trim()
}
