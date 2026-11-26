package com.vaultgallery.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "vault_gallery_prefs")

enum class ThemeMode(val label: String) {
    AMOLED_DARK("Dark (AMOLED)"),
    LIGHT("Light"),
    SYSTEM("System Default")
}

enum class MediaSortOrder(val label: String) {
    DATE_NEWEST("Newest First"),
    DATE_OLDEST("Oldest First"),
    NAME_ASC("Name (A–Z)"),
    SIZE_DESC("Largest First")
}

enum class AlbumSortOrder(val label: String) {
    DATE_RECENT("Recently Updated"),
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)")
}

enum class ThumbnailSize(val label: String, val columnsDefault: Int) {
    COMPACT("Compact", 4),
    MEDIUM("Medium", 3),
    LARGE("Large", 2)
}

enum class ThumbnailQuality(val label: String, val maxPx: Int, val jpegQuality: Int) {
    STANDARD("Standard (Fast)", 360, 78),
    HIGH("High (Sharp)", 540, 88)
}

enum class AutoLockMode(val label: String, val timeoutMs: Long) {
    IMMEDIATE_ON_CLOSE("Immediately on close", 0L),
    ON_APP_SWITCH("When switching apps", 0L),
    AFTER_30_SECONDS("After 30 seconds", 30_000L),
    AFTER_1_MINUTE("After 1 minute", 60_000L),
    AFTER_5_MINUTES("After 5 minutes", 300_000L),
    MANUAL("Manual lock only", -1L)
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.AMOLED_DARK,
    val gridColumns: Int = 3,
    val thumbnailSize: ThumbnailSize = ThumbnailSize.MEDIUM,
    val thumbnailQuality: ThumbnailQuality = ThumbnailQuality.HIGH,
    val mediaSortOrder: MediaSortOrder = MediaSortOrder.DATE_NEWEST,
    val albumSortOrder: AlbumSortOrder = AlbumSortOrder.DATE_RECENT,
    val showDateHeaders: Boolean = true,
    val videoAutoPlay: Boolean = true,
    val videoStartMuted: Boolean = false,
    val autoLockMode: AutoLockMode = AutoLockMode.ON_APP_SWITCH,
    val flagSecureGlobal: Boolean = false
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val THUMBNAIL_SIZE = stringPreferencesKey("thumbnail_size")
        val THUMBNAIL_QUALITY = stringPreferencesKey("thumbnail_quality")
        val MEDIA_SORT_ORDER = stringPreferencesKey("media_sort_order")
        val ALBUM_SORT_ORDER = stringPreferencesKey("album_sort_order")
        val SHOW_DATE_HEADERS = booleanPreferencesKey("show_date_headers")
        val VIDEO_AUTO_PLAY = booleanPreferencesKey("video_auto_play")
        val VIDEO_START_MUTED = booleanPreferencesKey("video_start_muted")
        val AUTO_LOCK_MODE = stringPreferencesKey("auto_lock_mode")
        val FLAG_SECURE_GLOBAL = booleanPreferencesKey("flag_secure_global")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.AMOLED_DARK,
            gridColumns = prefs[Keys.GRID_COLUMNS] ?: 3,
            thumbnailSize = prefs[Keys.THUMBNAIL_SIZE]?.let { runCatching { ThumbnailSize.valueOf(it) }.getOrNull() }
                ?: ThumbnailSize.MEDIUM,
            thumbnailQuality = prefs[Keys.THUMBNAIL_QUALITY]?.let { runCatching { ThumbnailQuality.valueOf(it) }.getOrNull() }
                ?: ThumbnailQuality.HIGH,
            mediaSortOrder = prefs[Keys.MEDIA_SORT_ORDER]?.let { runCatching { MediaSortOrder.valueOf(it) }.getOrNull() }
                ?: MediaSortOrder.DATE_NEWEST,
            albumSortOrder = prefs[Keys.ALBUM_SORT_ORDER]?.let { runCatching { AlbumSortOrder.valueOf(it) }.getOrNull() }
                ?: AlbumSortOrder.DATE_RECENT,
            showDateHeaders = prefs[Keys.SHOW_DATE_HEADERS] ?: true,
            videoAutoPlay = prefs[Keys.VIDEO_AUTO_PLAY] ?: true,
            videoStartMuted = prefs[Keys.VIDEO_START_MUTED] ?: false,
            autoLockMode = prefs[Keys.AUTO_LOCK_MODE]?.let { runCatching { AutoLockMode.valueOf(it) }.getOrNull() }
                ?: AutoLockMode.ON_APP_SWITCH,
            flagSecureGlobal = prefs[Keys.FLAG_SECURE_GLOBAL] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setGridColumns(columns: Int) {
        context.dataStore.edit { it[Keys.GRID_COLUMNS] = columns.coerceIn(2, 5) }
    }

    suspend fun setThumbnailSize(size: ThumbnailSize) {
        context.dataStore.edit {
            it[Keys.THUMBNAIL_SIZE] = size.name
            it[Keys.GRID_COLUMNS] = size.columnsDefault
        }
    }

    suspend fun setThumbnailQuality(quality: ThumbnailQuality) {
        context.dataStore.edit { it[Keys.THUMBNAIL_QUALITY] = quality.name }
    }

    suspend fun setMediaSortOrder(order: MediaSortOrder) {
        context.dataStore.edit { it[Keys.MEDIA_SORT_ORDER] = order.name }
    }

    suspend fun setAlbumSortOrder(order: AlbumSortOrder) {
        context.dataStore.edit { it[Keys.ALBUM_SORT_ORDER] = order.name }
    }

    suspend fun setShowDateHeaders(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_DATE_HEADERS] = show }
    }

    suspend fun setVideoAutoPlay(autoPlay: Boolean) {
        context.dataStore.edit { it[Keys.VIDEO_AUTO_PLAY] = autoPlay }
    }

    suspend fun setVideoStartMuted(muted: Boolean) {
        context.dataStore.edit { it[Keys.VIDEO_START_MUTED] = muted }
    }

    suspend fun setAutoLockMode(mode: AutoLockMode) {
        context.dataStore.edit { it[Keys.AUTO_LOCK_MODE] = mode.name }
    }

    suspend fun setFlagSecureGlobal(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FLAG_SECURE_GLOBAL] = enabled }
    }
}
