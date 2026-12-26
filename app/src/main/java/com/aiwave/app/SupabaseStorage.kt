package com.aiwave.app

import android.net.Uri
import android.content.Context
import android.provider.OpenableColumns
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SupabaseStorage {
    private const val BUCKET = "music"

    suspend fun uploadAudioTrack(context: Context, track: Track): String = withContext(Dispatchers.IO) {
        var originalName = track.title
        context.contentResolver.query(
            track.uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) originalName = cursor.getString(index) ?: originalName
            }
        }
        val safeName = originalName
            .substringAfterLast('/')
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .replace(' ', '_')
            .ifBlank { "iway_track.mp3" }
        val endpoint = BuildConfig.SUPABASE_URL.trimEnd('/') +
            "/storage/v1/object/" + BUCKET + "/" + Uri.encode(safeName)
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 60000
            doOutput = true
            setChunkedStreamingMode(0)
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Content-Type", context.contentResolver.getType(track.uri) ?: "application/octet-stream")
            setRequestProperty("x-upsert", "true")
        }
        try {
            val input = context.contentResolver.openInputStream(track.uri)
                ?: throw IllegalStateException("Не удалось открыть аудиофайл")
            input.use { source ->
                connection.outputStream.use { output -> source.copyTo(output) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Supabase HTTP $code: " + response.take(240))
            }
            safeName
        } finally {
            connection.disconnect()
        }
    }

    private fun cachedFile(context: Context, track: Track): File {
        val name = track.uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "track.audio"
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val folder = File(context.filesDir, "iway_music")
        if (!folder.exists()) folder.mkdirs()
        return File(folder, safeName)
    }

    suspend fun downloadAudioTrack(context: Context, track: Track): Track = withContext(Dispatchers.IO) {
        val target = cachedFile(context, track)
        if (!target.exists() || target.length() == 0L) {
            val temporary = File(target.parentFile, target.name + ".part")
            val connection = (URL(track.uri.toString()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20000
                readTimeout = 120000
                setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
                setRequestProperty("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY)
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    val error = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("Ошибка скачивания HTTP $code: " + error.take(180))
                }
                connection.inputStream.use { input ->
                    temporary.outputStream().buffered().use { output -> input.copyTo(output) }
                }
                if (!temporary.renameTo(target)) {
                    temporary.copyTo(target, overwrite = true)
                    temporary.delete()
                }
            } finally {
                connection.disconnect()
                temporary.delete()
            }
        }
        Track(track.title, track.artist, Uri.fromFile(target))
    }

    suspend fun listAudioTracks(context: Context): List<Track> = withContext(Dispatchers.IO) {
        val endpoint = BuildConfig.SUPABASE_URL.trimEnd('/') +
            "/storage/v1/object/list/" + BUCKET
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Content-Type", "application/json")
        }

        try {
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use {
                it.write("""{"prefix":"","limit":100,"offset":0,"sortBy":{"column":"name","order":"asc"}}""")
            }

            val responseCode = connection.responseCode
            val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (responseCode !in 200..299) {
                throw IllegalStateException("Supabase HTTP $responseCode: " + response.take(240))
            }

            val array = org.json.JSONArray(response)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val name = item.optString("name")
                    if (name.isBlank() || name.startsWith(".")) continue
                    val lower = name.lowercase()
                    if (!listOf(".mp3", ".m4a", ".m4b", ".aac", ".ogg", ".oga", ".opus", ".wav", ".flac").any { lower.endsWith(it) }) continue

                    val publicUrl = BuildConfig.SUPABASE_URL.trimEnd('/') +
                        "/storage/v1/object/public/" + BUCKET + "/" +
                        Uri.encode(name).replace("%2F", "/")
                    val cloudTrack = Track(
                        title = name.substringAfterLast('/').substringBeforeLast('.'),
                        artist = "iWay Cloud",
                        uri = Uri.parse(publicUrl)
                    )
                    val localFile = cachedFile(context, cloudTrack)
                    add(if (localFile.exists() && localFile.length() > 0L) {
                        cloudTrack.copy(uri = Uri.fromFile(localFile))
                    } else cloudTrack)
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
