package com.example.pulsecheck

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File

/**
 * WorkManager worker for background video uploads with retry logic
 * 
 * Features:
 * - Runs in background even after app closes
 * - Survives device reboot (when WorkManager persistence is configured)
 * - Exponential backoff retry on network failures
 * - Respects network constraints (WiFi-only or any connection)
 * - Returns Result.retry() for temporary failures (network errors)
 * - Returns Result.failure() for permanent failures (file not found)
 * 
 * Input data:
 * - videoId: Long - Database ID of the video to upload
 * - sessionId: String - SOS session identifier
 * - filePath: String - Path to the video file
 * 
 * Usage: Scheduled via VideoUploadScheduler.scheduleUpload()
 */
class UploadVideoWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    
    companion object {
        private const val TAG = "UploadVideoWorker"
        const val KEY_VIDEO_ID = "video_id"
        const val KEY_SESSION_ID = "session_id"
        const val KEY_FILE_PATH = "file_path"
    }
    
    override suspend fun doWork(): Result {
        // Extract input data
        val videoId = inputData.getLong(KEY_VIDEO_ID, -1L)
        val sessionId = inputData.getString(KEY_SESSION_ID) ?: ""
        val filePath = inputData.getString(KEY_FILE_PATH) ?: ""
        
        // Validate inputs
        if (videoId == -1L || sessionId.isEmpty() || filePath.isEmpty()) {
            Log.e(TAG, "Invalid input data: videoId=$videoId, sessionId=$sessionId, filePath=$filePath")
            return Result.failure()
        }
        
        Log.d(TAG, "Starting upload for video $videoId (session: $sessionId)")
        
        // Check if file exists (permanent failure if missing)
        val file = File(filePath)
        if (!file.exists() || !file.isFile) {
            Log.e(TAG, "Video file not found: $filePath")
            return Result.failure()
        }
        
        // Attempt upload
        return try {
            val uploadResult = CompilationUploader.uploadCompilation(
                applicationContext,
                videoId,
                file,
                sessionId
            )
            
            uploadResult.fold(
                onSuccess = { cloudUrl ->
                    Log.d(TAG, "✅ Upload successful for video $videoId: $cloudUrl")
                    
                    // Send notifications to emergency contacts if auto-send is enabled
                    val sessionManager = SessionManager(applicationContext)
                    if (sessionManager.isAutoSendEnabled()) {
                        try {
                            val contactDb = ContactDatabaseHelper(applicationContext)
                            val emergencyContacts = contactDb.getAllContacts()
                            val location = getLastKnownLocation()
                            val senderName = sessionManager.getUserName()
                            
                            // Use coroutine scope for async notification sending
                            kotlinx.coroutines.runBlocking {
                                CompilationNotificationSender.sendToContacts(
                                    context = applicationContext,
                                    contacts = emergencyContacts,
                                    videoUrl = cloudUrl,
                                    sessionId = sessionId,
                                    location = location,
                                    senderName = senderName
                                )
                            }
                            
                            Log.d(TAG, "✅ Notifications sent to ${emergencyContacts.size} contacts")
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to send notifications: ${e.message}", e)
                            // Don't fail the upload if notifications fail
                        }
                    } else {
                        Log.d(TAG, "Auto-send disabled - skipping notifications")
                    }
                    
                    Result.success()
                },
                onFailure = { error ->
                    Log.w(TAG, "Upload failed for video $videoId: ${error.message}", error)
                    
                    // Determine if error is retriable
                    val isRetriable = isRetriableError(error)
                    
                    if (isRetriable) {
                        Log.d(TAG, "Retriable error - will retry with backoff")
                        Result.retry()
                    } else {
                        Log.e(TAG, "Permanent failure - not retrying")
                        Result.failure()
                    }
                }
            )
            
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during upload", e)
            
            // Retry on unexpected errors (likely network issues)
            Result.retry()
        }
    }
    
    /**
     * Determine if an error is retriable (network issues) or permanent (auth, file issues)
     */
    private fun isRetriableError(error: Throwable): Boolean {
        val message = error.message?.lowercase() ?: ""
        
        // Retriable errors (network issues)
        return when {
            message.contains("network") -> true
            message.contains("connection") -> true
            message.contains("timeout") -> true
            message.contains("unreachable") -> true
            message.contains("failed to connect") -> true
            error is java.net.SocketTimeoutException -> true
            error is java.net.UnknownHostException -> true
            error is java.net.ConnectException -> true
            error is java.io.IOException -> true
            
            // Non-retriable errors (auth, file issues)
            message.contains("sign in required") -> false
            message.contains("unauthorized") -> false
            message.contains("file not found") -> false
            message.contains("invalid") -> false
            message.contains("forbidden") -> false
            
            // Default: retry on unknown errors (conservative approach)
            else -> true
        }
    }
    
    /**
     * Get last known location as formatted string
     */
    private fun getLastKnownLocation(): String {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                if (applicationContext.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    val locationManager = applicationContext.getSystemService(Context.LOCATION_SERVICE) 
                        as android.location.LocationManager
                    val location = locationManager.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                        ?: locationManager.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
                    
                    location?.let { "${it.latitude},${it.longitude}" } ?: "Unknown location"
                } else {
                    "Unknown location"
                }
            } else {
                "Unknown location"
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not get location: ${e.message}")
            "Unknown location"
        }
    }
}
