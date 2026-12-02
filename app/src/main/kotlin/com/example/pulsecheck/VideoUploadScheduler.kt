package com.example.pulsecheck

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Scheduler for background video uploads via WorkManager
 * 
 * Features:
 * - Schedules uploads with network constraints (WiFi-only or any connection)
 * - Exponential backoff retry: starts at 30s, doubles each retry, max 5 attempts
 * - Unique work name prevents duplicate uploads for same video
 * - Survives app closure and device reboot
 * - Automatically executes when constraints are met (e.g., WiFi available)
 * 
 * Usage:
 * VideoUploadScheduler.scheduleUpload(context, videoId, sessionId, wifiOnly = true)
 */
object VideoUploadScheduler {
    
    private const val TAG = "VideoUploadScheduler"
    private const val MAX_RETRY_ATTEMPTS = 5
    private const val INITIAL_BACKOFF_DELAY_SECONDS = 30L
    
    /**
     * Schedule a video upload with WorkManager
     * 
     * @param context Application context
     * @param videoId Database ID of the video to upload
     * @param sessionId SOS session identifier
     * @param filePath Path to the video file
     * @param wifiOnly If true, upload only on WiFi; if false, upload on any connection
     */
    fun scheduleUpload(
        context: Context,
        videoId: Long,
        sessionId: String,
        filePath: String,
        wifiOnly: Boolean
    ) {
        Log.d(TAG, "Scheduling upload for video $videoId (WiFi-only: $wifiOnly)")
        
        // Build network constraints based on WiFi-only setting
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (wifiOnly) NetworkType.UNMETERED  // WiFi or unlimited data
                else NetworkType.CONNECTED           // Any internet connection
            )
            .build()
        
        // Build input data for the worker
        val inputData = Data.Builder()
            .putLong(UploadVideoWorker.KEY_VIDEO_ID, videoId)
            .putString(UploadVideoWorker.KEY_SESSION_ID, sessionId)
            .putString(UploadVideoWorker.KEY_FILE_PATH, filePath)
            .build()
        
        // Build the work request with exponential backoff
        val uploadRequest = OneTimeWorkRequestBuilder<UploadVideoWorker>()
            .setConstraints(constraints)
            .setInputData(inputData)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                INITIAL_BACKOFF_DELAY_SECONDS,
                TimeUnit.SECONDS
            )
            .build()
        
        // Enqueue with unique work name to prevent duplicate uploads
        val uniqueWorkName = "upload_video_$videoId"
        
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName,
            ExistingWorkPolicy.KEEP,  // Keep existing work if already scheduled
            uploadRequest
        )
        
        Log.d(TAG, "✅ Upload scheduled for video $videoId (work name: $uniqueWorkName)")
    }
    
    /**
     * Cancel a scheduled upload
     * 
     * @param context Application context
     * @param videoId Database ID of the video
     */
    fun cancelUpload(context: Context, videoId: Long) {
        val uniqueWorkName = "upload_video_$videoId"
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName)
        Log.d(TAG, "Cancelled upload for video $videoId")
    }
    
    /**
     * Check if an upload is currently scheduled or running
     * 
     * @param context Application context
     * @param videoId Database ID of the video
     * @return True if work is enqueued or running
     */
    fun isUploadScheduled(context: Context, videoId: Long): Boolean {
        val uniqueWorkName = "upload_video_$videoId"
        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(uniqueWorkName)
            .get()
        
        return workInfos.any { !it.state.isFinished }
    }
}
