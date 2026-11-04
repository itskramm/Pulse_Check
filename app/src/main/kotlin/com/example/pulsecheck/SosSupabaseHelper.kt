package com.example.pulsecheck

import android.content.Context
import android.util.Log
import com.example.pulsecheck.api.client.NetworkHelper
import com.example.pulsecheck.api.client.RetrofitClient
import com.example.pulsecheck.api.services.LocationSaveRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Helper for SOS features with API and Supabase fallback
 */
object SosSupabaseHelper {

    private const val TAG = "SosSupabaseHelper"

    @Volatile
    private var clientInstance: Any? = null

    fun isEnabled(context: Context): Boolean =
        SupabaseConfig.SUPABASE_URL.isNotBlank() &&
        SupabaseConfig.SUPABASE_ANON_KEY.isNotBlank()

    fun reset() {
        clientInstance = null
        Log.d(TAG, "Client cache reset")
    }

    /**
     * Push location update via Cloudflare Workers API
     * Falls back to Supabase if API fails or is not configured
     */
    suspend fun pushLocation(
        context: Context,
        userId: String,
        latitude: Double,
        longitude: Double,
        sosAlertId: String
    ) {
        // Try API first
        val alertIdInt = sosAlertId.toIntOrNull()
        
        if (NetworkHelper.isNetworkAvailable(context) && alertIdInt != null) {
            try {
                val request = LocationSaveRequest(alertIdInt, latitude, longitude)
                val result = NetworkHelper.executeApiCall {
                    RetrofitClient.locationService.saveLocation(request)
                }
                
                when (result) {
                    is NetworkHelper.ApiResult.Success -> {
                        Log.d(TAG, "Location pushed successfully via API")
                        return
                    }
                    is NetworkHelper.ApiResult.Error -> {
                        Log.w(TAG, "API location push failed: ${result.message}")
                        // Fall through to Supabase fallback
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "API location push exception", e)
                // Fall through to Supabase fallback
            }
        }
        
        // Fallback to Supabase
        pushLocationSupabase(context, userId, latitude, longitude, sosAlertId)
    }

    private suspend fun pushLocationSupabase(
        context: Context,
        userId: String,
        latitude: Double,
        longitude: Double,
        sosAlertId: String
    ) {
        if (!isEnabled(context)) {
            Log.w(TAG, "Supabase not configured — skipping location push")
            return
        }
        try {
            val json = """{"text_user_id":"$userId","latitude":$latitude,"longitude":$longitude,"sos_alert_id":"$sosAlertId","timestamp_ms":${System.currentTimeMillis()}}"""
            val url = "${SupabaseConfig.SUPABASE_URL}/rest/v1/location_updates"
            val client = OkHttpClient()
            val body = json.toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url(url)
                .post(body)
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.SUPABASE_ANON_KEY}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .build()
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "Location push failed: ${response.code} ${response.body?.string()}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "pushLocation error", e)
        }
    }

    suspend fun fetchLatestLocation(
        context: Context,
        userId: String
    ): Pair<Double, Double>? {
        if (!isEnabled(context)) return null
        return try {
            val url = "${SupabaseConfig.SUPABASE_URL}/rest/v1/location_updates" +
                "?text_user_id=eq.$userId&order=timestamp_ms.desc&limit=1"
            val client = OkHttpClient()
            val request = Request.Builder()
                .url(url)
                .get()
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.SUPABASE_ANON_KEY}")
                .addHeader("Accept", "application/json")
                .build()
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body?.string() ?: return@withContext null
                    val arr = JSONArray(body)
                    if (arr.length() == 0) return@withContext null
                    val obj = arr.getJSONObject(0)
                    Pair(obj.getDouble("latitude"), obj.getDouble("longitude"))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchLatestLocation error", e)
            null
        }
    }

    suspend fun fetchUserVideos(
        context: Context,
        userId: String,
        alertId: String? = null
    ): List<SupabaseVideoMetadata> = withContext(Dispatchers.IO) {
        if (!isEnabled(context)) return@withContext emptyList()

        try {
            val url = SupabaseConfig.SUPABASE_URL
            val anonKey = SupabaseConfig.SUPABASE_ANON_KEY

            val endpoint = if (alertId != null) {
                "$url/rest/v1/video_recordings?text_user_id=eq.$userId&sos_alert_id=eq.$alertId&order=uploaded_at.desc"
            } else {
                "$url/rest/v1/video_recordings?text_user_id=eq.$userId&order=uploaded_at.desc&limit=50"
            }

            val request = Request.Builder()
                .url(endpoint)
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $anonKey")
                .build()

            val client = OkHttpClient()
            val response = client.newCall(request).execute()
            val json = response.body?.string() ?: "[]"

            if (!response.isSuccessful) {
                Log.w(TAG, "Failed to fetch videos: ${response.code} - $json")
                return@withContext emptyList()
            }

            val videos = mutableListOf<SupabaseVideoMetadata>()
            val jsonArray = JSONArray(json)

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val fileName = obj.optString("file_name", "video.mp4")
                val storagePath = obj.optString("storage_path", "")
                val durationMs = obj.optLong("duration_ms", 5000)
                val fileSizeBytes = obj.optLong("file_size_bytes", 0)
                val uploadedAt = obj.optString("uploaded_at", "")

                if (storagePath.isNotBlank()) {
                    val signedUrl = generateSignedUrl(context, storagePath)
                    if (signedUrl != null) {
                        videos.add(
                            SupabaseVideoMetadata(
                                fileName = fileName,
                                cloudUrl = signedUrl,
                                durationMs = durationMs,
                                fileSizeBytes = fileSizeBytes,
                                uploadedAt = uploadedAt
                            )
                        )
                    }
                }
            }

            videos
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching user videos", e)
            emptyList()
        }
    }

    private suspend fun generateSignedUrl(context: Context, storagePath: String): String? = withContext(Dispatchers.IO) {
        try {
            val url = SupabaseConfig.SUPABASE_URL
            val anonKey = SupabaseConfig.SUPABASE_ANON_KEY
            val bucketName = "sos-videos"

            val endpoint = "$url/storage/v1/object/sign/$bucketName/$storagePath"
            val requestBody = """{"expiresIn": 259200}"""

            val request = Request.Builder()
                .url(endpoint)
                .post(requestBody.toRequestBody("application/json".toMediaType()))
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $anonKey")
                .build()

            val client = OkHttpClient()
            val response = client.newCall(request).execute()
            val json = response.body?.string() ?: "{}"

            if (response.isSuccessful) {
                val signedPath = JSONObject(json).optString("signedURL", "")
                if (signedPath.isNotBlank()) {
                    "$url/storage/v1$signedPath"
                } else null
            } else {
                Log.w(TAG, "Failed to generate signed URL: ${response.code} - $json")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error generating signed URL", e)
            null
        }
    }

    suspend fun downloadVideo(context: Context, signedUrl: String): File? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(signedUrl).build()
            val client = OkHttpClient()
            val response = client.newCall(request).execute()

            if (!response.isSuccessful) {
                Log.w(TAG, "Video download failed: ${response.code}")
                return@withContext null
            }

            val cacheDir = File(context.cacheDir, "emergency_videos")
            cacheDir.mkdirs()

            val fileName = "video_${System.currentTimeMillis()}.mp4"
            val file = File(cacheDir, fileName)

            response.body?.byteStream()?.use { input ->
                file.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            Log.d(TAG, "Video downloaded to: ${file.absolutePath}")
            file
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading video", e)
            null
        }
    }

    data class SupabaseVideoMetadata(
        val fileName: String,
        val cloudUrl: String,
        val durationMs: Long,
        val fileSizeBytes: Long,
        val thumbnailUrl: String? = null,
        val uploadedAt: String? = null
    )
}
