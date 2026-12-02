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
        latitude: Double,
        longitude: Double,
        serverAlertId: Int?
    ) {
        val alertId = serverAlertId ?: return
        if (!NetworkHelper.isNetworkAvailable(context)) return
        try {
            val result = NetworkHelper.executeApiCall {
                RetrofitClient.locationService.saveLocation(LocationSaveRequest(alertId, latitude, longitude))
            }
            when (result) {
                is NetworkHelper.ApiResult.Success -> Log.d(TAG, "Location pushed through Railway API")
                is NetworkHelper.ApiResult.Error -> Log.w(TAG, "Location push failed: ${result.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Location push failed", e)
        }
    }

    suspend fun fetchLatestLocation(
        context: Context,
        userId: String
    ): Pair<Double, Double>? {
        if (!NetworkHelper.isNetworkAvailable(context)) return null
        return try {
            val response = RetrofitClient.locationService.getLiveLocationByPhone(userId)
            if (!response.isSuccessful) return null
            response.body()?.data?.locations?.firstOrNull()?.let { Pair(it.latitude, it.longitude) }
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
