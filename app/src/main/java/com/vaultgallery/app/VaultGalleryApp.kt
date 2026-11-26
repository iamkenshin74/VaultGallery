package com.vaultgallery.app

import android.app.Application
import com.vaultgallery.app.data.db.AppDatabase
import com.vaultgallery.app.data.preferences.AppPreferences
import com.vaultgallery.app.data.repository.GalleryRepository
import com.vaultgallery.app.data.storage.PrivateStorageManager
import com.vaultgallery.app.security.AuthManager
import com.vaultgallery.app.security.CryptoManager
import com.vaultgallery.app.security.LockSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class VaultGalleryApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var database: AppDatabase
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var cryptoManager: CryptoManager
        private set
    lateinit var storageManager: PrivateStorageManager
        private set
    lateinit var authManager: AuthManager
        private set
    lateinit var lockSessionManager: LockSessionManager
        private set
    lateinit var repository: GalleryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        preferences = AppPreferences(this)
        cryptoManager = CryptoManager()
        storageManager = PrivateStorageManager(this, cryptoManager)
        authManager = AuthManager(this)
        lockSessionManager = LockSessionManager(authManager).apply {
            attachToProcessLifecycle()
        }
        repository = GalleryRepository(
            mediaDao = database.mediaDao(),
            albumDao = database.albumDao(),
            storage = storageManager
        )

        // Clean any leftover temporary share files on launch
        storageManager.cleanupTempShares()

        // Keep LockSessionManager synced with user's AutoLockMode preference
        appScope.launch {
            preferences.settingsFlow.collectLatest { settings ->
                lockSessionManager.updateAutoLockMode(settings.autoLockMode)
            }
        }
    }
}
