package com.vaultgallery.app.data.storage

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.vaultgallery.app.data.db.MediaEntity
import com.vaultgallery.app.data.db.MediaType
import com.vaultgallery.app.data.preferences.ThumbnailQuality
import com.vaultgallery.app.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

class PrivateStorageManager(
    private val context: Context,
    private val cryptoManager: CryptoManager
) {
    private val privateMediaDir = File(context.filesDir, "private_media").apply { mkdirs() }
    private val thumbnailsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
    private val vaultMediaDir = File(context.filesDir, "vault_media").apply { mkdirs() }
    private val vaultThumbsDir = File(context.filesDir, "vault_thumbs").apply { mkdirs() }
    private val sharedExportsDir = File(context.cacheDir, "shared_exports").apply { mkdirs() }

    fun getMediaFile(item: MediaEntity): File {
        return if (item.isInVault) {
            File(vaultMediaDir, item.filePath)
        } else {
            File(privateMediaDir, item.filePath)
        }
    }

    fun getThumbnailFile(item: MediaEntity): File {
        return if (item.isInVault) {
            File(vaultThumbsDir, item.thumbnailPath)
        } else {
            File(thumbnailsDir, item.thumbnailPath)
        }
    }

    fun getThumbnailFileByPath(thumbnailPath: String, isVault: Boolean = false): File {
        return if (isVault) {
            File(vaultThumbsDir, thumbnailPath)
        } else {
            File(thumbnailsDir, thumbnailPath)
        }
    }

    suspend fun importFromUri(
        uri: Uri,
        intoVault: Boolean,
        albumId: Long? = null,
        quality: ThumbnailQuality = ThumbnailQuality.HIGH
    ): MediaEntity = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri) ?: "image/jpeg"
        val originalName = queryDisplayName(uri) ?: "imported_${System.currentTimeMillis()}"
        val isVideo = rawMime.startsWith("video/")
        val mediaType = if (isVideo) MediaType.VIDEO else MediaType.PHOTO

        val ext = originalName.substringAfterLast('.', if (isVideo) "mp4" else "jpg")
        val uniqueMediaName = "${UUID.randomUUID()}.$ext"
        val uniqueThumbName = "${UUID.randomUUID()}.jpg"

        // Always copy into an internal staging file first; never modify or delete the source URI
        val stagingFile = File(privateMediaDir, uniqueMediaName)
        resolver.openInputStream(uri)?.use { input ->
            stagingFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: throw IllegalStateException("Unable to open selected media stream")

        val fileSize = stagingFile.length()
        var width = 0
        var height = 0
        var durationMs = 0L
        var dateTaken: Long? = null

        val thumbBytes: ByteArray
        if (isVideo) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(stagingFile.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
                val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                thumbBytes = if (frame != null) {
                    val scaled = scaleBitmap(frame, quality.maxPx)
                    val bytes = bitmapToJpegBytes(scaled, quality.jpegQuality)
                    if (scaled !== frame) scaled.recycle()
                    frame.recycle()
                    bytes
                } else {
                    ByteArray(0)
                }
            } finally {
                retriever.release()
            }
        } else {
            val exif = runCatching { ExifInterface(stagingFile.absolutePath) }.getOrNull()
            dateTaken = exif?.let { parseExifDate(it) }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(stagingFile.absolutePath, bounds)
            val orientation = exif?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            ) ?: ExifInterface.ORIENTATION_NORMAL
            val rotated = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                orientation == ExifInterface.ORIENTATION_ROTATE_270
            width = if (rotated) bounds.outHeight else bounds.outWidth
            height = if (rotated) bounds.outWidth else bounds.outHeight

            val decoded = decodeSampledBitmap(stagingFile, quality.maxPx)
            thumbBytes = if (decoded != null) {
                val oriented = applyExifOrientation(decoded, orientation)
                val scaled = scaleBitmap(oriented, quality.maxPx)
                val bytes = bitmapToJpegBytes(scaled, quality.jpegQuality)
                if (scaled !== oriented) scaled.recycle()
                if (oriented !== decoded) oriented.recycle()
                decoded.recycle()
                bytes
            } else {
                ByteArray(0)
            }
        }

        val finalMediaName: String
        val finalThumbName: String
        val isEncrypted: Boolean

        if (intoVault) {
            finalMediaName = "$uniqueMediaName.enc"
            finalThumbName = "$uniqueThumbName.enc"
            val encMediaFile = File(vaultMediaDir, finalMediaName)
            cryptoManager.encryptFile(stagingFile, encMediaFile)
            stagingFile.delete()

            val encThumbFile = File(vaultThumbsDir, finalThumbName)
            if (thumbBytes.isNotEmpty()) {
                cryptoManager.encryptBytes(thumbBytes, encThumbFile)
            }
            isEncrypted = true
        } else {
            finalMediaName = uniqueMediaName
            finalThumbName = uniqueThumbName
            val thumbFile = File(thumbnailsDir, finalThumbName)
            if (thumbBytes.isNotEmpty()) {
                thumbFile.writeBytes(thumbBytes)
            }
            isEncrypted = false
        }

        MediaEntity(
            fileName = originalName,
            mimeType = rawMime,
            mediaType = mediaType,
            filePath = finalMediaName,
            thumbnailPath = finalThumbName,
            fileSizeBytes = fileSize,
            width = width,
            height = height,
            durationMs = durationMs,
            dateImported = System.currentTimeMillis(),
            dateTaken = dateTaken,
            albumId = if (intoVault) null else albumId,
            isFavorite = false,
            isInVault = intoVault,
            isEncrypted = isEncrypted
        )
    }

    suspend fun moveToVault(item: MediaEntity): MediaEntity = withContext(Dispatchers.IO) {
        if (item.isInVault) return@withContext item
        val srcMedia = File(privateMediaDir, item.filePath)
        val srcThumb = File(thumbnailsDir, item.thumbnailPath)

        val encMediaName = "${item.filePath}.enc"
        val encThumbName = "${item.thumbnailPath}.enc"
        val dstMedia = File(vaultMediaDir, encMediaName)
        val dstThumb = File(vaultThumbsDir, encThumbName)

        if (srcMedia.exists()) {
            cryptoManager.encryptFile(srcMedia, dstMedia)
            srcMedia.delete()
        }
        if (srcThumb.exists()) {
            cryptoManager.encryptFile(srcThumb, dstThumb)
            srcThumb.delete()
        }

        item.copy(
            filePath = encMediaName,
            thumbnailPath = encThumbName,
            albumId = null,
            isInVault = true,
            isEncrypted = true
        )
    }

    suspend fun restoreFromVault(item: MediaEntity): MediaEntity = withContext(Dispatchers.IO) {
        if (!item.isInVault) return@withContext item
        val srcMedia = File(vaultMediaDir, item.filePath)
        val srcThumb = File(vaultThumbsDir, item.thumbnailPath)

        val plainMediaName = item.filePath.removeSuffix(".enc")
        val plainThumbName = item.thumbnailPath.removeSuffix(".enc")
        val dstMedia = File(privateMediaDir, plainMediaName)
        val dstThumb = File(thumbnailsDir, plainThumbName)

        if (srcMedia.exists()) {
            cryptoManager.decryptFileToFile(srcMedia, dstMedia)
            srcMedia.delete()
        }
        if (srcThumb.exists()) {
            cryptoManager.decryptFileToFile(srcThumb, dstThumb)
            srcThumb.delete()
        }

        item.copy(
            filePath = plainMediaName,
            thumbnailPath = plainThumbName,
            isInVault = false,
            isEncrypted = false
        )
    }

    suspend fun deleteMediaFiles(item: MediaEntity) = withContext(Dispatchers.IO) {
        getMediaFile(item).delete()
        getThumbnailFile(item).delete()
    }

    suspend fun loadDecryptedBytes(file: File): ByteArray = withContext(Dispatchers.IO) {
        cryptoManager.decryptFileToBytes(file)
    }

    suspend fun loadBitmapForEditing(item: MediaEntity): Bitmap? = withContext(Dispatchers.IO) {
        val mediaFile = getMediaFile(item)
        if (!mediaFile.exists()) return@withContext null
        return@withContext if (item.isEncrypted) {
            val bytes = cryptoManager.decryptFileToBytes(mediaFile)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } else {
            val exif = runCatching { ExifInterface(mediaFile.absolutePath) }.getOrNull()
            val orientation = exif?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            ) ?: ExifInterface.ORIENTATION_NORMAL
            val bmp = BitmapFactory.decodeFile(mediaFile.absolutePath) ?: return@withContext null
            val oriented = applyExifOrientation(bmp, orientation)
            if (oriented !== bmp) bmp.recycle()
            oriented
        }
    }

    suspend fun saveEditedBitmap(
        original: MediaEntity,
        editedBitmap: Bitmap,
        replaceExisting: Boolean,
        quality: ThumbnailQuality = ThumbnailQuality.HIGH
    ): MediaEntity = withContext(Dispatchers.IO) {
        val jpegBytes = bitmapToJpegBytes(editedBitmap, 95)
        val thumbScaled = scaleBitmap(editedBitmap, quality.maxPx)
        val thumbBytes = bitmapToJpegBytes(thumbScaled, quality.jpegQuality)
        if (thumbScaled !== editedBitmap) thumbScaled.recycle()

        if (replaceExisting) {
            val mediaFile = getMediaFile(original)
            val thumbFile = getThumbnailFile(original)
            if (original.isEncrypted) {
                cryptoManager.encryptBytes(jpegBytes, mediaFile)
                cryptoManager.encryptBytes(thumbBytes, thumbFile)
            } else {
                mediaFile.writeBytes(jpegBytes)
                thumbFile.writeBytes(thumbBytes)
            }
            original.copy(
                fileSizeBytes = jpegBytes.size.toLong(),
                width = editedBitmap.width,
                height = editedBitmap.height
            )
        } else {
            val baseName = original.fileName.substringBeforeLast('.')
            val newName = "${baseName}_edited_${System.currentTimeMillis()}.jpg"
            val rawMediaName = "${UUID.randomUUID()}.jpg"
            val rawThumbName = "${UUID.randomUUID()}.jpg"

            val finalMediaName: String
            val finalThumbName: String
            if (original.isInVault) {
                finalMediaName = "$rawMediaName.enc"
                finalThumbName = "$rawThumbName.enc"
                cryptoManager.encryptBytes(jpegBytes, File(vaultMediaDir, finalMediaName))
                cryptoManager.encryptBytes(thumbBytes, File(vaultThumbsDir, finalThumbName))
            } else {
                finalMediaName = rawMediaName
                finalThumbName = rawThumbName
                File(privateMediaDir, finalMediaName).writeBytes(jpegBytes)
                File(thumbnailsDir, finalThumbName).writeBytes(thumbBytes)
            }

            MediaEntity(
                fileName = newName,
                mimeType = "image/jpeg",
                mediaType = MediaType.PHOTO,
                filePath = finalMediaName,
                thumbnailPath = finalThumbName,
                fileSizeBytes = jpegBytes.size.toLong(),
                width = editedBitmap.width,
                height = editedBitmap.height,
                durationMs = 0L,
                dateImported = System.currentTimeMillis(),
                dateTaken = original.dateTaken,
                albumId = original.albumId,
                isFavorite = false,
                isInVault = original.isInVault,
                isEncrypted = original.isInVault
            )
        }
    }

    suspend fun rotatePhoto90(item: MediaEntity): MediaEntity = withContext(Dispatchers.IO) {
        val bmp = loadBitmapForEditing(item) ?: return@withContext item
        val matrix = Matrix().apply { postRotate(90f) }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        bmp.recycle()
        val updated = saveEditedBitmap(item, rotated, replaceExisting = true)
        rotated.recycle()
        updated
    }

    suspend fun createShareIntent(items: List<MediaEntity>): Intent = withContext(Dispatchers.IO) {
        cleanupTempShares()
        sharedExportsDir.mkdirs()

        val uris = ArrayList<Uri>()
        items.forEach { item ->
            val safeName = item.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val exportFile = File(sharedExportsDir, "${System.currentTimeMillis()}_$safeName")
            val sourceFile = getMediaFile(item)
            if (item.isEncrypted) {
                cryptoManager.decryptFileToFile(sourceFile, exportFile)
            } else {
                sourceFile.copyTo(exportFile, overwrite = true)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                exportFile
            )
            uris.add(uri)
        }

        val mimeType = when {
            items.all { it.mediaType == MediaType.PHOTO } -> "image/*"
            items.all { it.mediaType == MediaType.VIDEO } -> "video/*"
            else -> "*/*"
        }

        val shareIntent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = items.first().mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        Intent.createChooser(shareIntent, "Share Private Media").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun cleanupTempShares() {
        sharedExportsDir.listFiles()?.forEach { it.delete() }
    }

    fun clearThumbnailAndShareCache(): Long {
        var freed = 0L
        sharedExportsDir.listFiles()?.forEach {
            freed += it.length()
            it.delete()
        }
        context.cacheDir.listFiles()?.forEach { file ->
            if (file.name != "shared_exports" && file.isDirectory) {
                freed += file.walkBottomUp().sumOf { if (it.isFile) it.length() else 0L }
                file.deleteRecursively()
            }
        }
        return freed
    }

    fun getCacheSizeBytes(): Long {
        return context.cacheDir.walkBottomUp().sumOf { if (it.isFile) it.length() else 0L }
    }

    private fun queryDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun parseExifDate(exif: ExifInterface): Long? {
        val raw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            ?: return null
        return runCatching {
            SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(raw)?.time
        }.getOrNull()
    }

    private fun decodeSampledBitmap(file: File, maxDim: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        val (w, h) = options.outWidth to options.outHeight
        if (w <= 0 || h <= 0) return null
        var inSampleSize = 1
        while (w / inSampleSize > maxDim * 2 || h / inSampleSize > maxDim * 2) {
            inSampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxCurrent = maxOf(bitmap.width, bitmap.height)
        if (maxCurrent <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxCurrent.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun bitmapToJpegBytes(bitmap: Bitmap, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        return baos.toByteArray()
    }
}
