package com.vaultgallery.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class AlbumWithSummary(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val coverMediaId: Long?,
    val isFavorite: Boolean,
    val isLocked: Boolean,
    val itemCount: Int,
    val fallbackCoverPath: String?,
    val explicitCoverPath: String?
)

@Dao
interface AlbumDao {
    @Query(
        """
        SELECT a.id, a.name, a.createdAt, a.updatedAt, a.coverMediaId, a.isFavorite, a.isLocked,
               (SELECT COUNT(*) FROM media_items m WHERE m.albumId = a.id AND m.isInVault = 0) AS itemCount,
               (SELECT m2.thumbnailPath FROM media_items m2 WHERE m2.albumId = a.id AND m2.isInVault = 0 ORDER BY COALESCE(m2.dateTaken, m2.dateImported) DESC LIMIT 1) AS fallbackCoverPath,
               (SELECT m3.thumbnailPath FROM media_items m3 WHERE m3.id = a.coverMediaId AND m3.isInVault = 0 LIMIT 1) AS explicitCoverPath
        FROM albums a
        ORDER BY a.isFavorite DESC, a.updatedAt DESC
        """
    )
    fun observeAlbumsWithSummary(): Flow<List<AlbumWithSummary>>

    @Query("SELECT * FROM albums ORDER BY name COLLATE NOCASE ASC")
    fun observeAllAlbums(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums WHERE id = :id")
    fun observeAlbum(id: Long): Flow<AlbumEntity?>

    @Query("SELECT * FROM albums WHERE id = :id")
    suspend fun getById(id: Long): AlbumEntity?

    @Query("SELECT COUNT(*) FROM albums")
    fun observeAlbumCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM albums WHERE isLocked = 1")
    fun observeLockedAlbumCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(album: AlbumEntity): Long

    @Update
    suspend fun update(album: AlbumEntity)

    @Delete
    suspend fun delete(album: AlbumEntity)
}
