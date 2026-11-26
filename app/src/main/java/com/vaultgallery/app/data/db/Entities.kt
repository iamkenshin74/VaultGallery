package com.vaultgallery.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MediaType {
    PHOTO,
    VIDEO
}

@Entity(
    tableName = "albums"
)
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val coverMediaId: Long? = null,
    val isFavorite: Boolean = false,
    val isLocked: Boolean = false
)

@Entity(
    tableName = "media_items",
    foreignKeys = [
        ForeignKey(
            entity = AlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["albumId"]),
        Index(value = ["isInVault"]),
        Index(value = ["isFavorite"]),
        Index(value = ["dateImported"])
    ]
)
data class MediaEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val fileName: String,
    val mimeType: String,
    val mediaType: MediaType,
    /** Relative filename inside filesDir/private_media or filesDir/vault_media */
    val filePath: String,
    /** Relative filename inside filesDir/thumbnails or filesDir/vault_thumbs */
    val thumbnailPath: String,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0L,
    val dateImported: Long = System.currentTimeMillis(),
    val dateTaken: Long? = null,
    val albumId: Long? = null,
    val isFavorite: Boolean = false,
    val isInVault: Boolean = false,
    val isEncrypted: Boolean = false
)

data class StorageStats(
    val totalBytes: Long,
    val photoCount: Int,
    val videoCount: Int,
    val vaultCount: Int
)
