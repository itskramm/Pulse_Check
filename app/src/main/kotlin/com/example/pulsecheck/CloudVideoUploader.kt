package com.example.pulsecheck

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import com.example.pulsecheck.api.client.SessionManager
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Uploads a saved clip on a background thread. Local copies remain available on failure. */
object CloudVideoUploader {
    private const val BASE = "https://pulsecheck-api.pulsecheck-mark.workers.dev"
    private val client = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build()

    fun upload(context: Context, localId: Long, path: String, name: String, duration: Long, sessionId: String): Result<Unit> = runCatching {
        val token = SessionManager.getInstance(context).getSessionToken()
            ?.takeIf { it.isNotBlank() } ?: error("Sign in online to upload recordings")
        var temporary: File? = null
        try {
            val file = if (path.startsWith("content://")) {
                File.createTempFile("video_upload_", ".mp4", context.cacheDir).also { temp ->
                    temporary = temp
                    val input = context.contentResolver.openInputStream(Uri.parse(path)) ?: error("Cannot open recording")
                    input.use { source -> temp.outputStream().use { source.copyTo(it) } }
                }
            } else File(path)
            require(file.isFile && file.length() > 0) { "Recording is unavailable" }
            val payload = JSONObject().put("file_path", "pending")
                .put("file_name", name).put("duration_ms", duration)
                .put("file_size_bytes", file.length()).put("notes", "alert:$sessionId")
                .put("is_encrypted", false)
            val create = Request.Builder().url("$BASE/api/videos").header("X-Session-Token", token)
                .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
            val remoteId = client.newCall(create).execute().use { response ->
                if (!response.isSuccessful) error("Video metadata upload failed (${response.code})")
                JSONObject(response.body?.string() ?: "{}").getJSONObject("data").getLong("id")
            }
            val upload = Request.Builder().url("$BASE/api/videos/$remoteId/file")
                .header("X-Session-Token", token)
                .put(file.asRequestBody("video/mp4".toMediaType())).build()
            client.newCall(upload).execute().use { response ->
                if (!response.isSuccessful) error("Video upload failed (${response.code})")
            }
            val db = VideoDatabaseHelper(context)
            try {
                db.writableDatabase.update("videos", ContentValues().apply {
                    put("uploaded_to_cloud", 1)
                    put("cloud_url", "$BASE/api/videos/$remoteId/file")
                }, "id = ?", arrayOf(localId.toString()))
            } finally { db.close() }
        } finally { temporary?.delete() }
    }
}
