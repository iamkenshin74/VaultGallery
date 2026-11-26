package com.vaultgallery.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vaultgallery.app.data.preferences.UserSettings
import com.vaultgallery.app.ui.albums.AlbumDetailScreen
import com.vaultgallery.app.ui.albums.AlbumsScreen
import com.vaultgallery.app.ui.editor.PhotoEditorScreen
import com.vaultgallery.app.ui.gallery.FavouritesScreen
import com.vaultgallery.app.ui.gallery.PhotosScreen
import com.vaultgallery.app.ui.security.LockGateScreen
import com.vaultgallery.app.ui.settings.PrivacyDashboardScreen
import com.vaultgallery.app.ui.settings.SettingsScreen
import com.vaultgallery.app.ui.theme.VaultGalleryTheme
import com.vaultgallery.app.ui.vault.VaultScreen
import com.vaultgallery.app.ui.viewer.MediaViewerScreen
import kotlinx.coroutines.launch

private enum class TopLevelTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    PHOTOS("photos", "Photos", Icons.Default.PhotoLibrary),
    ALBUMS("albums", "Albums", Icons.Default.Folder),
    FAVOURITES("favourites", "Favourites", Icons.Default.Favorite),
    VAULT("vault", "Vault", Icons.Default.Lock),
    SETTINGS("settings", "Settings", Icons.Default.Settings)
}

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as VaultGalleryApp

        setContent {
            val settings by app.preferences.settingsFlow.collectAsState(initial = UserSettings())
            val authConfig by app.authManager.config.collectAsState()
            val isAppUnlocked by app.lockSessionManager.isAppUnlocked.collectAsState()

            VaultGalleryTheme(themeMode = settings.themeMode) {
                val appLockActive = authConfig.appLockEnabled &&
                    app.authManager.hasAnyCredentialSet() &&
                    !isAppUnlocked

                if (appLockActive) {
                    ApplyFlagSecure(enabled = true)
                    LockGateScreen(
                        title = "VaultGallery Locked",
                        subtitle = "Authenticate to access your private gallery",
                        authManager = app.authManager,
                        allowBackNavigation = false,
                        onUnlocked = { app.lockSessionManager.unlockApp() }
                    )
                } else {
                    MainAppShell(app = app, settings = settings)
                }
            }
        }
    }

    @Composable
    private fun ApplyFlagSecure(enabled: Boolean) {
        LaunchedEffect(enabled) {
            if (enabled) {
                window.setFlags(
                    WindowManager.LayoutParams.FLAG_SECURE,
                    WindowManager.LayoutParams.FLAG_SECURE
                )
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    @Composable
    private fun MainAppShell(
        app: VaultGalleryApp,
        settings: UserSettings
    ) {
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route

        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        fun showMessage(msg: String) {
            scope.launch { snackbarHostState.showSnackbar(msg) }
        }

        val galleryMedia by app.repository.observeGalleryMedia().collectAsState(initial = emptyList())
        val favoriteMedia by app.repository.observeFavoriteMedia().collectAsState(initial = emptyList())
        val vaultMedia by app.repository.observeVaultMedia().collectAsState(initial = emptyList())
        val albumsSummary by app.repository.observeAlbumsWithSummary().collectAsState(initial = emptyList())
        val allAlbums by app.repository.observeAllAlbums().collectAsState(initial = emptyList())

        val authConfig by app.authManager.config.collectAsState()
        val isSettingsUnlocked by app.lockSessionManager.isSettingsUnlocked.collectAsState()
        val isPrivateAlbumsUnlocked by app.lockSessionManager.isPrivateAlbumsUnlocked.collectAsState()
        val unlockedAlbumIds by app.lockSessionManager.unlockedAlbumIds.collectAsState()

        val sensitiveScreen = currentRoute == TopLevelTab.VAULT.route ||
            currentRoute == "privacy_dashboard" ||
            currentRoute?.startsWith("viewer/true") == true ||
            settings.flagSecureGlobal
        ApplyFlagSecure(enabled = sensitiveScreen)

        val showBottomBar = TopLevelTab.entries.any { it.route == currentRoute }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar {
                        TopLevelTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = TopLevelTab.PHOTOS.route,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(TopLevelTab.PHOTOS.route) {
                    PhotosScreen(
                        media = galleryMedia,
                        albums = allAlbums,
                        settings = settings,
                        repository = app.repository,
                        storage = app.storageManager,
                        onOpenMedia = { mediaId ->
                            navController.navigate("viewer/false/$mediaId")
                        },
                        onShowMessage = ::showMessage
                    )
                }

                composable(TopLevelTab.ALBUMS.route) {
                    AlbumsScreen(
                        albums = albumsSummary,
                        settings = settings,
                        preferences = app.preferences,
                        repository = app.repository,
                        storage = app.storageManager,
                        onOpenAlbum = { albumId ->
                            navController.navigate("album_detail/$albumId")
                        },
                        onShowMessage = ::showMessage
                    )
                }

                composable(TopLevelTab.FAVOURITES.route) {
                    FavouritesScreen(
                        media = favoriteMedia,
                        settings = settings,
                        repository = app.repository,
                        storage = app.storageManager,
                        onOpenMedia = { mediaId ->
                            navController.navigate("viewer/false/$mediaId")
                        },
                        onShowMessage = ::showMessage
                    )
                }

                composable(TopLevelTab.VAULT.route) {
                    VaultScreen(
                        vaultMedia = vaultMedia,
                        settings = settings,
                        repository = app.repository,
                        storage = app.storageManager,
                        authManager = app.authManager,
                        lockSessionManager = app.lockSessionManager,
                        onOpenMedia = { mediaId ->
                            navController.navigate("viewer/true/$mediaId")
                        },
                        onShowMessage = ::showMessage
                    )
                }

                composable(TopLevelTab.SETTINGS.route) {
                    val settingsLocked = authConfig.settingsLockEnabled &&
                        app.authManager.hasAnyCredentialSet() &&
                        !isSettingsUnlocked

                    if (settingsLocked) {
                        LockGateScreen(
                            title = "Settings Locked",
                            subtitle = "Authenticate to access Settings",
                            authManager = app.authManager,
                            allowBackNavigation = false,
                            onUnlocked = { app.lockSessionManager.unlockSettings() }
                        )
                    } else {
                        SettingsScreen(
                            settings = settings,
                            preferences = app.preferences,
                            repository = app.repository,
                            storage = app.storageManager,
                            authManager = app.authManager,
                            lockSessionManager = app.lockSessionManager,
                            albums = allAlbums,
                            onOpenPrivacyDashboard = { navController.navigate("privacy_dashboard") },
                            onShowMessage = ::showMessage
                        )
                    }
                }

                composable("privacy_dashboard") {
                    PrivacyDashboardScreen(
                        settings = settings,
                        authManager = app.authManager,
                        cryptoManager = app.cryptoManager,
                        repository = app.repository,
                        onBack = { navController.popBackStack() },
                        onOpenSecuritySettings = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "album_detail/{albumId}",
                    arguments = listOf(navArgument("albumId") { type = NavType.LongType })
                ) { entry ->
                    val albumId = entry.arguments?.getLong("albumId") ?: return@composable
                    val album = allAlbums.firstOrNull { it.id == albumId }
                    val needsLock = app.authManager.hasAnyCredentialSet() && (
                        (authConfig.privateAlbumsLockEnabled && !isPrivateAlbumsUnlocked) ||
                            (album?.isLocked == true && !unlockedAlbumIds.contains(albumId))
                        )

                    if (needsLock) {
                        LockGateScreen(
                            title = album?.name ?: "Locked Album",
                            subtitle = "Authenticate to open this album",
                            authManager = app.authManager,
                            allowBackNavigation = true,
                            onBack = { navController.popBackStack() },
                            onUnlocked = {
                                if (authConfig.privateAlbumsLockEnabled) {
                                    app.lockSessionManager.unlockPrivateAlbums()
                                }
                                app.lockSessionManager.unlockAlbum(albumId)
                            }
                        )
                    } else {
                        AlbumDetailScreen(
                            albumId = albumId,
                            allAlbums = allAlbums,
                            settings = settings,
                            repository = app.repository,
                            storage = app.storageManager,
                            authManager = app.authManager,
                            onBack = { navController.popBackStack() },
                            onOpenMedia = { mediaId ->
                                navController.navigate("viewer/false/$mediaId")
                            },
                            onShowMessage = ::showMessage
                        )
                    }
                }

                composable(
                    route = "viewer/{isVault}/{mediaId}",
                    arguments = listOf(
                        navArgument("isVault") { type = NavType.BoolType },
                        navArgument("mediaId") { type = NavType.LongType }
                    )
                ) { entry ->
                    val isVault = entry.arguments?.getBoolean("isVault") ?: false
                    val mediaId = entry.arguments?.getLong("mediaId") ?: return@composable
                    val list = if (isVault) vaultMedia else galleryMedia

                    MediaViewerScreen(
                        mediaList = list,
                        initialMediaId = mediaId,
                        albums = allAlbums,
                        settings = settings,
                        repository = app.repository,
                        storage = app.storageManager,
                        cryptoManager = app.cryptoManager,
                        onBack = { navController.popBackStack() },
                        onEditPhoto = { editId ->
                            navController.navigate("editor/$editId")
                        },
                        onShowMessage = ::showMessage
                    )
                }

                composable(
                    route = "editor/{mediaId}",
                    arguments = listOf(navArgument("mediaId") { type = NavType.LongType })
                ) { entry ->
                    val mediaId = entry.arguments?.getLong("mediaId") ?: return@composable
                    PhotoEditorScreen(
                        mediaId = mediaId,
                        quality = settings.thumbnailQuality,
                        repository = app.repository,
                        storage = app.storageManager,
                        onDone = { navController.popBackStack() },
                        onShowMessage = ::showMessage
                    )
                }
            }
        }
    }
}
