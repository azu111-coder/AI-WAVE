package com.aiwave.app

import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SupabaseStorage {
    private const val BUCKET = "music"

    suspend fun listAudioTracks(): List<Track> = withContext(Dispatchers.IO) {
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
                    if (!listOf(".mp3", ".m4a", ".aac", ".ogg", ".opus", ".wav", ".flac").any { lower.endsWith(it) }) continue

                    val publicUrl = BuildConfig.SUPABASE_URL.trimEnd('/') +
                        "/storage/v1/object/public/" + BUCKET + "/" +
                        Uri.encode(name).replace("%2F", "/")
                    add(Track(
                        title = name.substringAfterLast('/').substringBeforeLast('.'),
                        artist = "iWay Cloud",
                        uri = Uri.parse(publicUrl)
                    ))
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
