package com.vaultgallery.app.security

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.vaultgallery.app.data.preferences.AutoLockMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages authentication session state for App Lock, Vault Lock, Settings Lock,
 * Private Albums Lock, and Individual Album Locks, enforcing configurable auto-lock timeouts.
 */
class LockSessionManager(
    private val authManager: AuthManager
) : DefaultLifecycleObserver {

    private val _isAppUnlocked = MutableStateFlow(false)
    val isAppUnlocked: StateFlow<Boolean> = _isAppUnlocked.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _isSettingsUnlocked = MutableStateFlow(false)
    val isSettingsUnlocked: StateFlow<Boolean> = _isSettingsUnlocked.asStateFlow()

    private val _isPrivateAlbumsUnlocked = MutableStateFlow(false)
    val isPrivateAlbumsUnlocked: StateFlow<Boolean> = _isPrivateAlbumsUnlocked.asStateFlow()

    private val _unlockedAlbumIds = MutableStateFlow<Set<Long>>(emptySet())
    val unlockedAlbumIds: StateFlow<Set<Long>> = _unlockedAlbumIds.asStateFlow()

    @Volatile
    private var currentAutoLockMode: AutoLockMode = AutoLockMode.ON_APP_SWITCH

    @Volatile
    private var lastBackgroundTimestampMs: Long = 0L

    fun attachToProcessLifecycle() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    fun updateAutoLockMode(mode: AutoLockMode) {
        currentAutoLockMode = mode
    }

    fun unlockApp() {
        _isAppUnlocked.value = true
    }

    fun unlockVault() {
        _isVaultUnlocked.value = true
    }

    fun lockVault() {
        _isVaultUnlocked.value = false
    }

    fun unlockSettings() {
        _isSettingsUnlocked.value = true
    }

    fun unlockPrivateAlbums() {
        _isPrivateAlbumsUnlocked.value = true
    }

    fun unlockAlbum(albumId: Long) {
        _unlockedAlbumIds.value = _unlockedAlbumIds.value + albumId
    }

    fun lockAllNow() {
        _isAppUnlocked.value = false
        _isVaultUnlocked.value = false
        _isSettingsUnlocked.value = false
        _isPrivateAlbumsUnlocked.value = false
        _unlockedAlbumIds.value = emptySet()
    }

    fun isAppLockRequired(): Boolean {
        val cfg = authManager.config.value
        return cfg.appLockEnabled && authManager.hasAnyCredentialSet() && !_isAppUnlocked.value
    }

    fun isVaultLockRequired(): Boolean {
        val cfg = authManager.config.value
        return cfg.vaultLockEnabled && authManager.hasAnyCredentialSet() && !_isVaultUnlocked.value
    }

    fun isSettingsLockRequired(): Boolean {
        val cfg = authManager.config.value
        return cfg.settingsLockEnabled && authManager.hasAnyCredentialSet() && !_isSettingsUnlocked.value
    }

    fun isAlbumLockRequired(albumId: Long, isAlbumIndividuallyLocked: Boolean): Boolean {
        val cfg = authManager.config.value
        if (!authManager.hasAnyCredentialSet()) return false
        val lockedByGlobal = cfg.privateAlbumsLockEnabled && !_isPrivateAlbumsUnlocked.value
        val lockedByIndividual = isAlbumIndividuallyLocked && !_unlockedAlbumIds.value.contains(albumId)
        return lockedByGlobal || lockedByIndividual
    }

    override fun onStop(owner: LifecycleOwner) {
        lastBackgroundTimestampMs = System.currentTimeMillis()
        when (currentAutoLockMode) {
            AutoLockMode.IMMEDIATE_ON_CLOSE,
            AutoLockMode.ON_APP_SWITCH -> lockAllNow()
            else -> Unit
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        val bgTime = lastBackgroundTimestampMs
        if (bgTime == 0L) return
        val elapsed = System.currentTimeMillis() - bgTime
        when (currentAutoLockMode) {
            AutoLockMode.IMMEDIATE_ON_CLOSE,
            AutoLockMode.ON_APP_SWITCH -> lockAllNow()
            AutoLockMode.AFTER_30_SECONDS,
            AutoLockMode.AFTER_1_MINUTE,
            AutoLockMode.AFTER_5_MINUTES -> {
                if (elapsed >= currentAutoLockMode.timeoutMs) {
                    lockAllNow()
                }
            }
            AutoLockMode.MANUAL -> Unit
        }
    }
}
