package com.aiwave.app

import android.content.Context
import android.os.Build
import android.media.MediaMetadataRetriever
import android.net.Uri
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
            val bitDepth = if (Build.VERSION.SDK_INT >= 31) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)
                    ?.toIntOrNull()?.takeIf { it > 0 }?.let { "$it-bit" } ?: "не определена"
            } else "недоступна на этой версии Android"
            AudioFormatInfo(format, lossless, bitrate, sampleRate, bitDepth)
        } catch (_: Exception) {
            AudioFormatInfo(format, lossless, "недоступен", "недоступна", "недоступна")
        } finally {
            runCatching { retriever.release() }
        }
    }
}
