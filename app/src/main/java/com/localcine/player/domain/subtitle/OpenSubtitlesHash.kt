package com.localcine.player.domain.subtitle

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Implements the standard 64-bit OpenSubtitles movie hash:
 * hash = fileSize + sum(little-endian uint64 of first 64 KiB) + sum(little-endian uint64 of last 64 KiB)
 */
object OpenSubtitlesHash {

    private const val HASH_CHUNK_BYTES = 64 * 1024 // 64 KiB

    fun compute(context: Context, uri: Uri, knownSizeBytes: Long = -1L): String? {
        return runCatching {
            if (uri.scheme == "file") {
                val path = uri.path ?: return null
                return compute(File(path))
            }
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).channel.use { channel ->
                    val size = if (knownSizeBytes > 0L) knownSizeBytes else channel.size()
                    computeFromChannel(channel, size)
                }
            }
        }.getOrNull()
    }

    fun compute(file: File): String? {
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            FileInputStream(file).channel.use { channel ->
                computeFromChannel(channel, file.length())
            }
        }.getOrNull()
    }

    fun computeFromBytes(data: ByteArray): String? {
        if (data.isEmpty()) return null
        val size = data.size.toLong()
        val chunkSize = minOf(HASH_CHUNK_BYTES, data.size)
        var hash = size
        hash += sumLittleEndian64(ByteBuffer.wrap(data, 0, chunkSize))
        val tailOffset = (data.size - chunkSize).coerceAtLeast(0)
        hash += sumLittleEndian64(ByteBuffer.wrap(data, tailOffset, chunkSize))
        return formatHash(hash)
    }

    private fun computeFromChannel(channel: FileChannel, fileSize: Long): String? {
        if (fileSize <= 0L) return null
        val chunkSize = minOf(HASH_CHUNK_BYTES.toLong(), fileSize).toInt()
        val headBuffer = ByteBuffer.allocate(chunkSize)
        channel.position(0L)
        readFully(channel, headBuffer)
        headBuffer.flip()

        val tailBuffer = ByteBuffer.allocate(chunkSize)
        channel.position((fileSize - chunkSize).coerceAtLeast(0L))
        readFully(channel, tailBuffer)
        tailBuffer.flip()

        val hash = fileSize + sumLittleEndian64(headBuffer) + sumLittleEndian64(tailBuffer)
        return formatHash(hash)
    }

    private fun readFully(channel: FileChannel, buffer: ByteBuffer) {
        while (buffer.hasRemaining()) {
            val read = channel.read(buffer)
            if (read <= 0) break
        }
    }

    private fun sumLittleEndian64(buffer: ByteBuffer): Long {
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        var sum = 0L
        while (buffer.remaining() >= 8) {
            sum += buffer.long
        }
        return sum
    }

    private fun formatHash(hash: Long): String {
        return "%016x".format(hash)
    }
}
