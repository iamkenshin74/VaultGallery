package com.vaultgallery.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items WHERE isInVault = 0 ORDER BY COALESCE(dateTaken, dateImported) DESC")
    fun observeGalleryMedia(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE isInVault = 0 AND isFavorite = 1 ORDER BY COALESCE(dateTaken, dateImported) DESC")
    fun observeFavoriteMedia(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE isInVault = 1 ORDER BY dateImported DESC")
    fun observeVaultMedia(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE isInVault = 0 AND albumId = :albumId ORDER BY COALESCE(dateTaken, dateImported) DESC")
    fun observeAlbumMedia(albumId: Long): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE isInVault = 0 AND fileName LIKE '%' || :query || '%' ORDER BY COALESCE(dateTaken, dateImported) DESC")
    fun searchGalleryMedia(query: String): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id")
    suspend fun getById(id: Long): MediaEntity?

    @Query("SELECT * FROM media_items WHERE id = :id")
    fun observeById(id: Long): Flow<MediaEntity?>

    @Query("SELECT * FROM media_items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<MediaEntity>

    @Query("SELECT COUNT(*) FROM media_items WHERE albumId = :albumId AND isInVault = 0")
    fun observeAlbumCount(albumId: Long): Flow<Int>

    @Query("SELECT * FROM media_items WHERE albumId = :albumId AND isInVault = 0 ORDER BY COALESCE(dateTaken, dateImported) DESC LIMIT 1")
    suspend fun getLatestInAlbum(albumId: Long): MediaEntity?

    @Query(
        """
        SELECT 
            COALESCE(SUM(fileSizeBytes), 0) AS totalBytes,
            SUM(CASE WHEN mediaType = 'PHOTO' THEN 1 ELSE 0 END) AS photoCount,
            SUM(CASE WHEN mediaType = 'VIDEO' THEN 1 ELSE 0 END) AS videoCount,
            SUM(CASE WHEN isInVault = 1 THEN 1 ELSE 0 END) AS vaultCount
        FROM media_items
        """
    )
    fun observeStorageStats(): Flow<StorageStats>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: MediaEntity): Long

    @Update
    suspend fun update(item: MediaEntity)

    @Delete
    suspend fun delete(item: MediaEntity)

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE media_items SET albumId = :albumId WHERE id IN (:mediaIds)")
    suspend fun moveToAlbum(mediaIds: List<Long>, albumId: Long?)

    @Query("UPDATE media_items SET isFavorite = :favorite WHERE id IN (:mediaIds)")
    suspend fun setFavorite(mediaIds: List<Long>, favorite: Boolean)

    @Query("UPDATE media_items SET albumId = NULL WHERE albumId = :albumId")
    suspend fun clearAlbumFromMedia(albumId: Long)
}
