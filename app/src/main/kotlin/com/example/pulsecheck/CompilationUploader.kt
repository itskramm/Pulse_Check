package com.example.pulsecheck

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.pulsecheck.api.client.SessionManager
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Uploads compiled videos to cloud storage
 * 
 * Features:
 * - Uploads compilation videos to Cloudflare API
 * - Longer timeout for large files (compilations are bigger than segments)
 * - Retry logic with exponential backoff
 * - Connection pooling for better performance
 * - Structured logging with correlation IDs
 * - Updates database with cloud URL
 * - Returns shareable public URL
 * 
 * Architecture Note:
 * Uses OkHttp directly (not Ktor/Retrofit) for optimal file upload handling:
 * - Direct control over multipart uploads and progress tracking
 * - Simpler request body streaming for large video files
 * - Dedicated timeout configuration for long-running uploads
 * - Existing codebase pattern for video uploads
 * 
 * Usage:
 * val result = CompilationUploader.uploadCompilation(context, videoId, file, sessionId)
 * result.onSuccess { url -> 
 *     // Share url with emergency contacts
 * }
 */
object CompilationUploader {
    
    private const val TAG = "CompilationUploader"
    private const val BASE = "https://pulsecheck-api.pulsecheck-mark.workers.dev"
    private const val MAX_RETRIES = 3
    private const val INITIAL_RETRY_DELAY_MS = 2000L
    
    /**
     * Optimized OkHttp client for file uploads
     * - Extended timeouts for large compilations (up to 3 minutes write timeout)
     * - Connection pooling (max 5 connections, 5 min keep-alive)
     * - Automatic retry on connection failure
     */
    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)  // 3 minutes for large compilations
        .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .build()
    
    /**
     * Upload compilation video to cloud storage
     * 
     * @param context Application context
     * @param videoId Database ID of the video record
     * @param file Compiled video file
     * @param sessionId SOS session identifier
     * @return Result with shareable URL on success, or exception on failure
     */
    suspend fun uploadCompilation(
        context: Context,
        videoId: Long,
        file: File,
        sessionId: String
    ): Result<String> {
        val correlationId = UUID.randomUUID().toString()
        Log.d(TAG, "[$correlationId] Starting upload for compilation (ID: $videoId, Session: $sessionId)")
        
        return try {
            // Check if user is signed in
            val token = SessionManager.getInstance(context).getSessionToken()
                ?.takeIf { it.isNotBlank() }
                ?: run {
                    Log.w(TAG, "[$correlationId] User not signed in - cannot upload compilation")
                    return Result.failure(Exception("Sign in required to upload compilation"))
                }
            
            // Validate file
            if (!file.isFile || file.length() == 0L) {
                Log.e(TAG, "[$correlationId] Invalid file: ${file.absolutePath}")
                return Result.failure(Exception("Video file is invalid or empty"))
            }
            
            Log.d(TAG, "[$correlationId] Uploading file: ${file.name} (Size: ${file.length()} bytes)")
            
            // Upload with retry logic
            val cloudUrl = uploadWithRetry(context, token, file, sessionId, correlationId)
            
            // Update database with cloud URL
            updateDatabaseWithCloudUrl(context, videoId, cloudUrl)
            
            Log.d(TAG, "[$correlationId] ✅ Upload successful: $cloudUrl")
            Result.success(cloudUrl)
            
        } catch (e: Exception) {
            Log.e(TAG, "[$correlationId] Upload failed for compilation $videoId", e)
            Result.failure(e)
        }
    }
    
    /**
     * Upload with exponential backoff retry
     */
    private suspend fun uploadWithRetry(
        context: Context,
        token: String,
        file: File,
        sessionId: String,
        correlationId: String
    ): String {
        var lastException: Exception? = null
        var delay = INITIAL_RETRY_DELAY_MS
        
        repeat(MAX_RETRIES) { attempt ->
            try {
                Log.d(TAG, "[$correlationId] Upload attempt ${attempt + 1}/$MAX_RETRIES")
                return performUpload(token, file, sessionId, correlationId)
            } catch (e: Exception) {
                lastException = e
                Log.w(TAG, "[$correlationId] Upload attempt ${attempt + 1} failed: ${e.message}")
                
                if (attempt < MAX_RETRIES - 1) {
                    Log.d(TAG, "[$correlationId] Retrying in ${delay}ms...")
                    kotlinx.coroutines.delay(delay)
                    delay *= 2  // Exponential backoff
                }
            }
        }
        
        throw lastException ?: Exception("Upload failed after $MAX_RETRIES attempts")
    }
    
    /**
     * Perform the actual upload to cloud API
     */
    private fun performUpload(token: String, file: File, sessionId: String, correlationId: String): String {
        // Step 1: Create video metadata
        val metadata = JSONObject().apply {
            put("file_path", "pending")
            put("file_name", file.name)
            put("duration_ms", getVideoDuration(file))
            put("file_size_bytes", file.length())
            put("notes", "compilation:$sessionId")
            put("is_encrypted", false)
        }
        
        val createRequest = Request.Builder()
            .url("$BASE/api/videos")
            .header("X-Session-Token", token)
            .header("X-Correlation-ID", correlationId)
            .post(metadata.toString().toRequestBody("application/json".toMediaType()))
            .build()
        
        val remoteId = client.newCall(createRequest).execute().use { response ->
            Log.d(TAG, "[$correlationId] Metadata upload: ${response.code} ${response.message}")
            
            if (!response.isSuccessful) {
                val errorBody = response.body?.string() ?: "No error details"
                Log.e(TAG, "[$correlationId] Metadata upload failed: $errorBody")
                throw Exception("Metadata upload failed: ${response.code} ${response.message}")
            }
            
            val body = response.body?.string() ?: throw Exception("Empty response from server")
            val json = JSONObject(body)
            json.getJSONObject("data").getLong("id")
        }
        
        Log.d(TAG, "[$correlationId] Metadata created with remote ID: $remoteId")
        
        // Step 2: Upload video file
        val uploadRequest = Request.Builder()
            .url("$BASE/api/videos/$remoteId/file")
            .header("X-Session-Token", token)
            .header("X-Correlation-ID", correlationId)
            .put(file.asRequestBody("video/mp4".toMediaType()))
            .build()
        
        client.newCall(uploadRequest).execute().use { response ->
            Log.d(TAG, "[$correlationId] File upload: ${response.code} ${response.message}")
            
            if (!response.isSuccessful) {
                val errorBody = response.body?.string() ?: "No error details"
                Log.e(TAG, "[$correlationId] File upload failed: $errorBody")
                throw Exception("File upload failed: ${response.code} ${response.message}")
            }
        }
        
        // Return shareable URL
        val cloudUrl = "$BASE/api/videos/$remoteId/file"
        Log.d(TAG, "[$correlationId] File uploaded successfully: $cloudUrl")
        return cloudUrl
    }
    
    /**
     * Get video duration from file
     */
    private fun getVideoDuration(file: File): Long {
        return try {
            android.media.MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(file.absolutePath)
                retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not get video duration", e)
            0L
        }
    }
    
    /**
     * Update database with cloud URL after successful upload
     */
    private fun updateDatabaseWithCloudUrl(context: Context, videoId: Long, cloudUrl: String) {
        try {
            val db = VideoDatabaseHelper(context)
            val values = ContentValues().apply {
                put("uploaded_to_cloud", 1)
                put("cloud_url", cloudUrl)
            }
            db.writableDatabase.update(
                "videos",
                values,
                "id = ?",
                arrayOf(videoId.toString())
            )
            db.close()
            Log.d(TAG, "Database updated with cloud URL for video $videoId")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update database with cloud URL", e)
        }
    }
    
    /**
     * Check network connectivity before upload
     */
    fun isNetworkAvailable(context: Context): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) 
            as android.net.ConnectivityManager
        
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork
            val capabilities = connectivityManager.getNetworkCapabilities(network)
            capabilities != null && (
                capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
            )
        } else {
            @Suppress("DEPRECATION")
            connectivityManager.activeNetworkInfo?.isConnected == true
        }
    }
    
    /**
     * Check if connected to WiFi (for settings option: "Upload on WiFi only")
     */
    fun isWiFiConnected(context: Context): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as android.net.ConnectivityManager
        
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork
            val capabilities = connectivityManager.getNetworkCapabilities(network)
            capabilities?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        } else {
            @Suppress("DEPRECATION")
            connectivityManager.activeNetworkInfo?.type == android.net.ConnectivityManager.TYPE_WIFI
        }
    }
}
