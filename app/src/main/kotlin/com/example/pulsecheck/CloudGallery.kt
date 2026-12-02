package com.example.pulsecheck

import android.content.Context
import com.example.pulsecheck.api.client.SessionManager
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CloudGallery {
    private val client = OkHttpClient()

    // Called on the IO dispatcher; R2 objects are only read through the authenticated API.
    fun load(context: Context, received: Boolean): List<VideoRecord> {
        val session = SessionManager.getInstance(context)
        val token = session.getSessionToken()?.takeIf { it.isNotBlank() } ?: return emptyList()
        val path = if (received) "/api/videos/received" else "/api/videos/${session.getUserId()}?page=1&limit=100"
        val request = Request.Builder().url(BuildConfig.API_BASE_URL + path)
            .header("X-Session-Token", token).build()
        return client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Cloud gallery unavailable (${response.code})" }
            val videos = JSONObject(response.body!!.string()).getJSONObject("data").getJSONArray("videos")
            val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            (0 until videos.length()).mapNotNull { index ->
                val video = videos.getJSONObject(index)
                if (!received && video.optInt("uploaded_to_cloud") != 1) return@mapNotNull null
                val id = video.getLong("id")
                val url = "${BuildConfig.API_BASE_URL}/api/videos/$id/file"
                val notes = video.optString("notes")
                VideoRecord(id = -id, filePath = url, fileName = video.getString("file_name"),
                    durationMs = video.optLong("duration_ms"), fileSizeBytes = video.optLong("file_size_bytes"),
                    recordedAt = formatter.format(Date(video.getLong("recorded_at"))), alertId = null,
                    isCompilation = notes.startsWith("compilation:"), sharedCount = 0,
                    uploadedToCloud = true, cloudUrl = url, notes = notes, isEncrypted = false,
                    viewableByUser = true)
            }
        }
    }
}
