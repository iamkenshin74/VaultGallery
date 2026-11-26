package com.vaultgallery.app.data.storage

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.vaultgallery.app.security.CryptoManager
import java.io.File
import java.io.IOException

/**
 * Custom Media3 DataSource that streams AES-256-GCM encrypted Vault videos
 * directly in memory via CryptoManager.readDecryptedRange without ever writing
 * a plaintext copy to disk.
 */
@UnstableApi
class EncryptedMediaDataSource(
    private val cryptoManager: CryptoManager,
    private val fileResolver: (Uri) -> File
) : BaseDataSource(/* isNetwork = */ false) {

    private var currentUri: Uri? = null
    private var currentFile: File? = null
    private var bytesRemaining: Long = 0L
    private var currentPosition: Long = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        currentUri = dataSpec.uri
        transferInitializing(dataSpec)

        val file = fileResolver(dataSpec.uri)
        if (!file.exists()) {
            throw IOException("Encrypted vault file not found: ${file.name}")
        }
        currentFile = file
        val totalLength = cryptoManager.readPlaintextLength(file)
        if (dataSpec.position > totalLength) {
            throw IOException("Requested offset beyond end of decrypted stream")
        }
        currentPosition = dataSpec.position
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(dataSpec.length, totalLength - dataSpec.position)
        } else {
            totalLength - dataSpec.position
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val file = currentFile ?: return C.RESULT_END_OF_INPUT

        val toRead = minOf(length.toLong(), bytesRemaining).toInt()
        val read = cryptoManager.readDecryptedRange(file, currentPosition, buffer, offset, toRead)
        if (read <= 0) return C.RESULT_END_OF_INPUT

        currentPosition += read
        bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        currentFile = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(
        private val cryptoManager: CryptoManager,
        private val fileResolver: (Uri) -> File
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            return EncryptedMediaDataSource(cryptoManager, fileResolver)
        }
    }
}
