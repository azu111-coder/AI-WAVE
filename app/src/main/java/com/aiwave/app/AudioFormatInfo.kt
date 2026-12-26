package com.aiwave.app

import android.content.Context
import android.os.Build
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.BufferedInputStream
import java.io.InputStream
import java.util.Locale

/**
 * Reads metadata embedded in an audio file. Values are informational: the
 * source file's properties do not guarantee the final Bluetooth/output format.
 */
data class AudioFormatInfo(
    val format: String,
    val lossless: Boolean,
    val bitrate: String,
    val sampleRate: String,
    val bitDepth: String
)

object AudioFormatInspector {
    fun read(context: Context, uri: Uri): AudioFormatInfo {
        val extension = uri.lastPathSegment.orEmpty()
            .substringAfterLast('.', "")
            .lowercase(Locale.ROOT)

        val format = when (extension) {
            "mp3" -> "MP3"
            "flac" -> "FLAC"
            "wav" -> "WAV"
            "m4a", "m4b" -> "AAC / M4A"
            "aac" -> "AAC"
            "ogg", "oga" -> "OGG"
            "opus" -> "OPUS"
            "alac" -> "ALAC"
            else -> extension.uppercase(Locale.ROOT).ifBlank { "AUDIO" }
        }
        val lossless = extension in setOf("flac", "wav", "alac")

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toLongOrNull()?.takeIf { it > 0L }
                ?.let { "${it / 1000} kbps" } ?: "не определён"
            val sampleRate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                ?.toIntOrNull()?.takeIf { it > 0 }
                ?.let { "${it / 1000f} kHz" } ?: "не определена"

            val bitDepth = when (extension) {
                "flac", "wav" -> {
                    val parsed = readContainerBitDepth(context, uri, extension)
                    parsed?.let { "${it}-bit" } ?: readPlatformBitDepth(retriever)
                }
                // Lossy codecs do not preserve a meaningful source PCM bit depth.
                "mp3", "aac", "m4a", "m4b", "ogg", "oga", "opus" ->
                    "не применяется (сжатый формат)"
                "alac" -> readPlatformBitDepth(retriever)
                else -> readPlatformBitDepth(retriever)
            }

            AudioFormatInfo(format, lossless, bitrate, sampleRate, bitDepth)
        } catch (_: Exception) {
            AudioFormatInfo(
                format,
                lossless,
                "недоступен",
                "недоступна",
                if (extension in setOf("mp3", "aac", "m4a", "m4b", "ogg", "oga", "opus"))
                    "не применяется (сжатый формат)"
                else "не определена"
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readPlatformBitDepth(retriever: MediaMetadataRetriever): String {
        if (Build.VERSION.SDK_INT < 31) return "недоступна на этой версии Android"
        return retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)
            ?.toIntOrNull()?.takeIf { it > 0 }?.let { "${it}-bit" } ?: "не определена"
    }

    private fun readContainerBitDepth(context: Context, uri: Uri, extension: String): Int? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { raw ->
                val input = BufferedInputStream(raw)
                when (extension) {
                    "wav" -> readWavBitDepth(input)
                    "flac" -> readFlacBitDepth(input)
                    else -> null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Reads the PCM/container bit depth from the WAV fmt chunk. */
    private fun readWavBitDepth(input: InputStream): Int? {
        val header = input.readExact(12) ?: return null
        if (header.copyOfRange(0, 4).toString(Charsets.US_ASCII) != "RIFF" ||
            header.copyOfRange(8, 12).toString(Charsets.US_ASCII) != "WAVE"
        ) return null

        repeat(128) {
            val chunkHeader = input.readExact(8) ?: return null
            val chunkId = chunkHeader.copyOfRange(0, 4).toString(Charsets.US_ASCII)
            val chunkSize = chunkHeader.readUInt32LE(4) ?: return null

            if (chunkId == "fmt ") {
                if (chunkSize < 16L) return null
                val fmt = input.readExact(16) ?: return null
                return fmt.readUInt16LE(14)
                    ?.takeIf { it in 1..64 }
            }

            if (!input.skipExact(chunkSize + (chunkSize and 1L))) return null
        }
        return null
    }

    /** Reads bits-per-sample from the FLAC STREAMINFO block. */
    private fun readFlacBitDepth(input: InputStream): Int? {
        val marker = input.readExact(4) ?: return null
        if (marker.toString(Charsets.US_ASCII) != "fLaC") return null

        repeat(128) {
            val blockHeader = input.readExact(4) ?: return null
            val blockType = blockHeader[0].toInt() and 0x7F
            val blockSize = ((blockHeader[1].toInt() and 0xFF) shl 16) or
                ((blockHeader[2].toInt() and 0xFF) shl 8) or
                (blockHeader[3].toInt() and 0xFF)

            if (blockType == 0) {
                if (blockSize != 34) return null
                val streamInfo = input.readExact(34) ?: return null
                var packed = 0L
                for (index in 10..17) {
                    packed = (packed shl 8) or (streamInfo[index].toLong() and 0xFFL)
                }
                return (((packed ushr 36) and 0x1F) + 1).toInt()
                    .takeIf { it in 4..32 }
            }

            if (!input.skipExact(blockSize.toLong())) return null
            if ((blockHeader[0].toInt() and 0x80) != 0) return null
        }
        return null
    }

    private fun InputStream.readExact(size: Int): ByteArray? {
        if (size < 0) return null
        val result = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val count = read(result, offset, size - offset)
            if (count <= 0) return null
            offset += count
        }
        return result
    }

    private fun InputStream.skipExact(size: Long): Boolean {
        var remaining = size
        val buffer = ByteArray(4096)
        while (remaining > 0L) {
            val skipped = skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val count = read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (count <= 0) return false
                remaining -= count
            }
        }
        return true
    }

    private fun ByteArray.readUInt16LE(offset: Int): Int? {
        if (offset < 0 || offset + 2 > size) return null
        return (this[offset].toInt() and 0xFF) or
            ((this[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun ByteArray.readUInt32LE(offset: Int): Long? {
        if (offset < 0 || offset + 4 > size) return null
        return (this[offset].toLong() and 0xFFL) or
            ((this[offset + 1].toLong() and 0xFFL) shl 8) or
            ((this[offset + 2].toLong() and 0xFFL) shl 16) or
            ((this[offset + 3].toLong() and 0xFFL) shl 24)
    }
}
