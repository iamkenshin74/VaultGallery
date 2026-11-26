package com.vaultgallery.app.data.repository

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import com.vaultgallery.app.data.db.AlbumDao
import com.vaultgallery.app.data.db.AlbumEntity
import com.vaultgallery.app.data.db.AlbumWithSummary
import com.vaultgallery.app.data.db.MediaDao
import com.vaultgallery.app.data.db.MediaEntity
import com.vaultgallery.app.data.db.StorageStats
import com.vaultgallery.app.data.preferences.ThumbnailQuality
import com.vaultgallery.app.data.storage.PrivateStorageManager
import kotlinx.coroutines.flow.Flow

class GalleryRepository(
    private val mediaDao: MediaDao,
    private val albumDao: AlbumDao,
    private val storage: PrivateStorageManager
) {
    fun observeGalleryMedia(): Flow<List<MediaEntity>> = mediaDao.observeGalleryMedia()
    fun observeFavoriteMedia(): Flow<List<MediaEntity>> = mediaDao.observeFavoriteMedia()
    fun observeVaultMedia(): Flow<List<MediaEntity>> = mediaDao.observeVaultMedia()
    fun observeAlbumMedia(albumId: Long): Flow<List<MediaEntity>> = mediaDao.observeAlbumMedia(albumId)
    fun searchGalleryMedia(query: String): Flow<List<MediaEntity>> = mediaDao.searchGalleryMedia(query)
    fun observeMediaById(id: Long): Flow<MediaEntity?> = mediaDao.observeById(id)
    fun observeStorageStats(): Flow<StorageStats> = mediaDao.observeStorageStats()

    fun observeAlbumsWithSummary(): Flow<List<AlbumWithSummary>> = albumDao.observeAlbumsWithSummary()
    fun observeAllAlbums(): Flow<List<AlbumEntity>> = albumDao.observeAllAlbums()
    fun observeAlbum(id: Long): Flow<AlbumEntity?> = albumDao.observeAlbum(id)
    fun observeAlbumCount(): Flow<Int> = albumDao.observeAlbumCount()
    fun observeLockedAlbumCount(): Flow<Int> = albumDao.observeLockedAlbumCount()

    suspend fun getMediaById(id: Long): MediaEntity? = mediaDao.getById(id)

    suspend fun importUris(
        uris: List<Uri>,
        intoVault: Boolean,
        albumId: Long? = null,
        quality: ThumbnailQuality = ThumbnailQuality.HIGH
    ): Int {
        var count = 0
        uris.forEach { uri ->
            val entity = storage.importFromUri(uri, intoVault, albumId, quality)
            mediaDao.insert(entity)
            count++
        }
        if (albumId != null) {
            albumDao.getById(albumId)?.let { album ->
                albumDao.update(album.copy(updatedAt = System.currentTimeMillis()))
            }
        }
        return count
    }

    suspend fun createAlbum(name: String): Long {
        val now = System.currentTimeMillis()
        return albumDao.insert(AlbumEntity(name = name.trim(), createdAt = now, updatedAt = now))
    }

    suspend fun renameAlbum(albumId: Long, newName: String) {
        albumDao.getById(albumId)?.let {
            albumDao.update(it.copy(name = newName.trim(), updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun setAlbumFavorite(albumId: Long, favorite: Boolean) {
        albumDao.getById(albumId)?.let {
            albumDao.update(it.copy(isFavorite = favorite))
        }
    }

    suspend fun setAlbumLocked(albumId: Long, locked: Boolean) {
        albumDao.getById(albumId)?.let {
            albumDao.update(it.copy(isLocked = locked))
        }
    }

    suspend fun setAlbumCover(albumId: Long, coverMediaId: Long?) {
        albumDao.getById(albumId)?.let {
            albumDao.update(it.copy(coverMediaId = coverMediaId, updatedAt = System.currentTimeMillis()))
        }
    }

    /**
     * Deletes the album record ONLY; photos remain safely in the main private gallery.
     */
    suspend fun deleteAlbumKeepPhotos(albumId: Long) {
        mediaDao.clearAlbumFromMedia(albumId)
        albumDao.getById(albumId)?.let { albumDao.delete(it) }
    }

    suspend fun moveMediaToAlbum(mediaIds: List<Long>, albumId: Long?) {
        mediaDao.moveToAlbum(mediaIds, albumId)
        if (albumId != null) {
            albumDao.getById(albumId)?.let {
                albumDao.update(it.copy(updatedAt = System.currentTimeMillis()))
            }
        }
    }

    suspend fun setFavorite(mediaIds: List<Long>, favorite: Boolean) {
        mediaDao.setFavorite(mediaIds, favorite)
    }

    suspend fun renameMedia(mediaId: Long, newName: String) {
        mediaDao.getById(mediaId)?.let {
            mediaDao.update(it.copy(fileName = newName.trim()))
        }
    }

    suspend fun rotatePhoto90(mediaId: Long) {
        val item = mediaDao.getById(mediaId) ?: return
        val updated = storage.rotatePhoto90(item)
        mediaDao.update(updated)
    }

    suspend fun saveEditedPhoto(
        original: MediaEntity,
        bitmap: Bitmap,
        replaceExisting: Boolean,
        quality: ThumbnailQuality
    ): MediaEntity {
        val saved = storage.saveEditedBitmap(original, bitmap, replaceExisting, quality)
        return if (replaceExisting) {
            mediaDao.update(saved)
            saved
        } else {
            val newId = mediaDao.insert(saved)
            saved.copy(id = newId)
        }
    }

    suspend fun moveToVault(mediaIds: List<Long>) {
        val items = mediaDao.getByIds(mediaIds)
        items.forEach { item ->
            val encryptedItem = storage.moveToVault(item)
            mediaDao.update(encryptedItem)
        }
    }

    suspend fun restoreFromVault(mediaIds: List<Long>) {
        val items = mediaDao.getByIds(mediaIds)
        items.forEach { item ->
            val restoredItem = storage.restoreFromVault(item)
            mediaDao.update(restoredItem)
        }
    }

    suspend fun deletePermanently(mediaIds: List<Long>) {
        val items = mediaDao.getByIds(mediaIds)
        items.forEach { storage.deleteMediaFiles(it) }
        mediaDao.deleteByIds(mediaIds)
    }

    suspend fun buildShareIntent(mediaIds: List<Long>): Intent {
        val items = mediaDao.getByIds(mediaIds)
        return storage.createShareIntent(items)
    }
}
