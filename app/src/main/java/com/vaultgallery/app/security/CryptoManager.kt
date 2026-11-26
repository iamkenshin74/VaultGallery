package com.vaultgallery.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Chunked authenticated AES-256-GCM file encryption backed by Android Keystore.
 *
 * File format:
 * [4 bytes Magic "VGENC" -> "VG01"]
 * [8 bytes original plaintext length (Long)]
 * [4 bytes plaintext chunk size (Int, default 65536)]
 * Followed by N chunks, each:
 *   [12 bytes GCM IV]
 *   [4 bytes ciphertext length (Int)]
 *   [ciphertext + 16-byte GCM auth tag]
 *
 * Chunked format allows both memory-safe streaming encryption/decryption of large videos
 * AND O(1) random-access seeking for Media3 video playback without writing plaintext to disk.
 */
class CryptoManager {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "vault_gallery_master_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
        private const val DEFAULT_CHUNK_SIZE = 64 * 1024 // 64 KB
        private val MAGIC = byteArrayOf('V'.code.toByte(), 'G'.code.toByte(), '0'.code.toByte(), '1'.code.toByte())
        private const val HEADER_SIZE = 16 // 4 magic + 8 plaintextLength + 4 chunkSize
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun isKeystoreReady(): Boolean {
        return runCatching { getOrCreateMasterKey() != null }.getOrDefault(false)
    }

    fun encryptFile(sourceFile: File, destFile: File) {
        val plaintextLength = sourceFile.length()
        sourceFile.inputStream().use { input ->
            destFile.outputStream().use { output ->
                encryptStream(input, plaintextLength, output)
            }
        }
    }

    fun encryptBytes(plaintext: ByteArray, destFile: File) {
        destFile.outputStream().use { output ->
            encryptStream(plaintext.inputStream(), plaintext.size.toLong(), output)
        }
    }

    fun encryptStream(input: InputStream, plaintextLength: Long, output: OutputStream) {
        val key = getOrCreateMasterKey()
        val header = ByteBuffer.allocate(HEADER_SIZE)
            .put(MAGIC)
            .putLong(plaintextLength)
            .putInt(DEFAULT_CHUNK_SIZE)
            .array()
        output.write(header)

        val buffer = ByteArray(DEFAULT_CHUNK_SIZE)
        while (true) {
            val read = readFullyUpTo(input, buffer)
            if (read <= 0) break

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv // 12 bytes generated securely by Keystore
            val encryptedChunk = cipher.doFinal(buffer, 0, read)

            output.write(iv)
            output.write(ByteBuffer.allocate(4).putInt(encryptedChunk.size).array())
            output.write(encryptedChunk)
        }
        output.flush()
    }

    fun decryptFileToFile(encryptedFile: File, destFile: File) {
        encryptedFile.inputStream().use { input ->
            destFile.outputStream().use { output ->
                decryptStream(input, output)
            }
        }
    }

    fun decryptFileToBytes(encryptedFile: File): ByteArray {
        val baos = ByteArrayOutputStream()
        encryptedFile.inputStream().use { input ->
            decryptStream(input, baos)
        }
        return baos.toByteArray()
    }

    fun decryptStream(input: InputStream, output: OutputStream) {
        val key = getOrCreateMasterKey()
        val headerBytes = ByteArray(HEADER_SIZE)
        if (readFullyExact(input, headerBytes) != HEADER_SIZE) {
            throw IllegalStateException("Corrupted encrypted file header")
        }
        val header = ByteBuffer.wrap(headerBytes)
        val magic = ByteArray(4)
        header.get(magic)
        if (!magic.contentEquals(MAGIC)) {
            throw IllegalStateException("Invalid encrypted file magic")
        }
        header.getLong() // plaintextLength
        header.getInt()  // chunkSize

        val iv = ByteArray(GCM_IV_LENGTH)
        val lenBytes = ByteArray(4)
        while (true) {
            val ivRead = readFullyExact(input, iv)
            if (ivRead == 0) break
            if (ivRead != GCM_IV_LENGTH) throw IllegalStateException("Truncated chunk IV")

            if (readFullyExact(input, lenBytes) != 4) {
                throw IllegalStateException("Truncated chunk length")
            }
            val cipherLen = ByteBuffer.wrap(lenBytes).getInt()
            val cipherBytes = ByteArray(cipherLen)
            if (readFullyExact(input, cipherBytes) != cipherLen) {
                throw IllegalStateException("Truncated chunk payload")
            }

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainChunk = cipher.doFinal(cipherBytes)
            output.write(plainChunk)
        }
        output.flush()
    }

    fun readPlaintextLength(encryptedFile: File): Long {
        RandomAccessFile(encryptedFile, "r").use { raf ->
            val headerBytes = ByteArray(HEADER_SIZE)
            raf.readFully(headerBytes)
            val header = ByteBuffer.wrap(headerBytes)
            val magic = ByteArray(4)
            header.get(magic)
            if (!magic.contentEquals(MAGIC)) {
                throw IllegalStateException("Invalid encrypted file magic")
            }
            return header.getLong()
        }
    }

    /**
     * Random-access decryption of a byte range [offset, offset + length) for Media3 video playback.
     */
    fun readDecryptedRange(
        encryptedFile: File,
        offset: Long,
        target: ByteArray,
        targetOffset: Int,
        length: Int
    ): Int {
        if (length == 0) return 0
        val key = getOrCreateMasterKey()
        RandomAccessFile(encryptedFile, "r").use { raf ->
            val headerBytes = ByteArray(HEADER_SIZE)
            raf.readFully(headerBytes)
            val header = ByteBuffer.wrap(headerBytes)
            val magic = ByteArray(4)
            header.get(magic)
            if (!magic.contentEquals(MAGIC)) {
                throw IllegalStateException("Invalid encrypted file magic")
            }
            val plaintextLength = header.getLong()
            val chunkSize = header.getInt()
            if (offset >= plaintextLength) return -1

            val startChunkIndex = (offset / chunkSize).toInt()
            var chunkPlainOffset = startChunkIndex.toLong() * chunkSize

            // Skip chunks before startChunkIndex
            for (i in 0 until startChunkIndex) {
                raf.skipBytes(GCM_IV_LENGTH)
                val cipherLen = raf.readInt()
                raf.skipBytes(cipherLen)
            }

            var totalCopied = 0
            var currentPlainPos = offset
            val remainingToRead = minOf(length.toLong(), plaintextLength - offset).toInt()

            while (totalCopied < remainingToRead && raf.filePointer < raf.length()) {
                val iv = ByteArray(GCM_IV_LENGTH)
                raf.readFully(iv)
                val cipherLen = raf.readInt()
                val cipherBytes = ByteArray(cipherLen)
                raf.readFully(cipherBytes)

                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                val plainChunk = cipher.doFinal(cipherBytes)

                val inChunkOffset = (currentPlainPos - chunkPlainOffset).toInt()
                val availableInChunk = plainChunk.size - inChunkOffset
                val toCopy = minOf(availableInChunk, remainingToRead - totalCopied)

                System.arraycopy(plainChunk, inChunkOffset, target, targetOffset + totalCopied, toCopy)
                totalCopied += toCopy
                currentPlainPos += toCopy
                chunkPlainOffset += plainChunk.size
            }

            return if (totalCopied == 0) -1 else totalCopied
        }
    }

    private fun readFullyUpTo(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val count = input.read(buffer, total, buffer.size - total)
            if (count == -1) break
            total += count
        }
        return total
    }

    private fun readFullyExact(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val count = input.read(buffer, total, buffer.size - total)
            if (count == -1) return total
            total += count
        }
        return total
    }
}
