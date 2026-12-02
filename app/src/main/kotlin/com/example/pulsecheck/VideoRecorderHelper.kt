package com.example.pulsecheck

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Helper class to record 5-second video segments during SOS alerts
 * 
 * Features:
 * - Records from back camera (captures what user sees)
 * - Auto-creates 5-second video segments while button is held
 * - Saves each segment to app's private storage
 * - Automatically starts next segment if still recording
 * - Background recording (no preview needed)
 * - Uses CameraX VideoCapture with Media3 for better quality and compression
 * 
 * Usage:
 * val recorder = VideoRecorderHelper(context, lifecycleOwner)
 * recorder.startRecording { videoFile ->
 *     // Called when each 5-second segment completes
 * }
 * // While button is held, new segments auto-start
 * recorder.stopRecording() // Stops current segment
 */
class VideoRecorderHelper(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner
) {
    
    companion object {
        private const val TAG = "VideoRecorderHelper"
        private const val SEGMENT_DURATION_MS = 5000L // 5 seconds per segment
    }
    
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private val handler = Handler(Looper.getMainLooper())
    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var isRecording = false
    private var shouldContinueRecording = false // Track if user still holding button
    private var videoFile: File? = null
    private var recordingCallback: RecordingCallback? = null
    private var segmentCount = 0
    private var segmentStartTime = 0L
    
    interface RecordingCallback {
        fun onRecordingStarted()
        fun onSegmentComplete(videoFile: File, segmentNumber: Int)
        fun onRecordingFailed(error: String)
    }
    
    /**
     * Check if camera permission is granted
     */
    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }
    
    /**
     * Initialize CameraX VideoCapture
     */
    private fun initializeCamera() {
        if (videoCapture != null) return // Already initialized
        
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                
                // Setup Recorder with high quality settings using Media3
                val recorder = Recorder.Builder()
                    .setQualitySelector(
                        QualitySelector.from(
                            Quality.HD, // 720p for good quality/size balance
                            FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
                        )
                    )
                    .build()
                
                videoCapture = VideoCapture.withOutput(recorder)
                
                // Bind to lifecycle with back camera
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    videoCapture
                )
                
                Log.d(TAG, "CameraX initialized with HD quality")
                
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize camera", e)
                recordingCallback?.onRecordingFailed("Camera initialization failed: ${e.message}")
                cleanup()
            }
        }, ContextCompat.getMainExecutor(context))
    }
    
    /**
     * Start 5-second segment recording
     * Automatically creates new segments every 5 seconds while shouldContinueRecording is true
     */
    fun startRecording(callback: RecordingCallback) {
        if (isRecording) {
            Log.w(TAG, "Already recording")
            return
        }
        
        if (!hasPermission()) {
            callback.onRecordingFailed("Camera permission not granted")
            return
        }
        
        recordingCallback = callback
        shouldContinueRecording = true
        segmentCount = 0
        
        // Initialize camera if needed
        initializeCamera()
        
        // Wait a bit for camera to initialize if this is first call
        handler.postDelayed({
            startNextSegment()
        }, 500)
    }
    
    /**
     * Start recording the next 5-second segment
     */
    private fun startNextSegment() {
        if (!shouldContinueRecording) {
            Log.d(TAG, "Not continuing to next segment (user released button)")
            return
        }
        
        if (videoCapture == null) {
            Log.e(TAG, "VideoCapture not initialized")
            recordingCallback?.onRecordingFailed("Camera not ready")
            return
        }
        
        segmentCount++
        
        try {
            // Create video file for this segment
            videoFile = createVideoFile(segmentCount)
            
            // Setup file output options
            val outputOptions = FileOutputOptions.Builder(videoFile!!).build()
            
            // Start recording with CameraX
            recording = videoCapture!!.output
                .prepareRecording(context, outputOptions)
                .start(ContextCompat.getMainExecutor(context)) { event ->
                    handleRecordingEvent(event)
                }
            
            isRecording = true
            segmentStartTime = System.currentTimeMillis()
            
            Log.d(TAG, "Recording segment $segmentCount started: ${videoFile?.name}")
            recordingCallback?.onRecordingStarted()
            
            // Schedule auto-stop after 5 seconds
            handler.postDelayed({
                if (isRecording && segmentCount == getCurrentSegmentNumber()) {
                    Log.d(TAG, "5-second segment complete (timeout)")
                    stopCurrentSegment()
                }
            }, SEGMENT_DURATION_MS)
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start segment recording", e)
            recordingCallback?.onRecordingFailed(e.message ?: "Unknown error")
            cleanup()
        }
    }
    
    /**
     * Get current segment number (for handler callback identification)
     */
    private fun getCurrentSegmentNumber(): Int = segmentCount
    
    /**
     * Handle CameraX recording events
     */
    private fun handleRecordingEvent(event: VideoRecordEvent) {
        when (event) {
            is VideoRecordEvent.Start -> {
                // Recording started successfully
                Log.d(TAG, "VideoRecordEvent.Start received")
            }
            is VideoRecordEvent.Finalize -> {
                // Recording finalized (stopped or completed)
                if (event.hasError()) {
                    Log.e(TAG, "Recording error: ${event.error}")
                    recordingCallback?.onRecordingFailed("Recording error: ${event.error}")
                } else {
                    Log.d(TAG, "Segment finalized successfully")
                }
                // Note: cleanup handled by stopCurrentSegment
            }
            is VideoRecordEvent.Status -> {
                // Recording status update (progress)
                // Can be used to show real-time duration if needed
            }
        }
    }
    
    /**
     * Stop recording - user released button
     * Stops current segment and prevents new segments from starting
     */
    fun stopRecording() {
        shouldContinueRecording = false // Stop creating new segments
        
        if (!isRecording) {
            Log.w(TAG, "Not currently recording")
            return
        }
        
        stopCurrentSegment()
    }
    
    /**
     * Stop the current 5-second segment
     */
    private fun stopCurrentSegment() {
        if (!isRecording) return
        
        try {
            // Stop the recording
            recording?.stop()
            recording = null
            isRecording = false
            
            Log.d(TAG, "Segment $segmentCount stopped")
            
            // Wait a moment for file to be written
            handler.postDelayed({
                // Notify callback with the saved video file
                val savedFile = videoFile
                if (savedFile != null && savedFile.exists()) {
                    recordingCallback?.onSegmentComplete(savedFile, segmentCount)
                } else {
                    Log.e(TAG, "Video file not found after stopping segment")
                }
                
                // If still holding button, start next segment
                if (shouldContinueRecording) {
                    handler.postDelayed({
                        startNextSegment()
                    }, 100) // Small delay to ensure cleanup
                }
            }, 200) // Give time for file to be written
            
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping segment", e)
            recordingCallback?.onRecordingFailed("Error stopping segment: ${e.message}")
            cleanup()
        }
    }
    
    /**
     * Create video file in app's private directory
     * Each segment gets a unique number
     */
    private fun createVideoFile(segmentNumber: Int): File {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "SOS_VIDEO_${timestamp}_seg${segmentNumber}.mp4"
        
        // Save to app's private files directory
        val videosDir = File(context.filesDir, "sos_videos")
        if (!videosDir.exists()) {
            videosDir.mkdirs()
        }
        
        return File(videosDir, fileName)
    }
    
    /**
     * Clean up resources
     */
    private fun cleanup() {
        isRecording = false
        shouldContinueRecording = false
        segmentCount = 0
        
        recording?.stop()
        recording = null
        
        // Note: Don't unbind camera here as it's managed by lifecycle
        // The lifecycle owner will handle cleanup when appropriate
        
        handler.removeCallbacksAndMessages(null)
    }
    
    /**
     * Release all resources (call when done with helper)
     */
    fun release() {
        cleanup()
        cameraExecutor.shutdown()
        
        // Unbind camera from lifecycle
        try {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            if (cameraProviderFuture.isDone) {
                val cameraProvider = cameraProviderFuture.get()
                cameraProvider.unbindAll()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing camera", e)
        }
    }
    
    /**
     * Get all recorded videos
     */
    fun getAllVideos(): List<File> {
        val videosDir = File(context.filesDir, "sos_videos")
        if (!videosDir.exists()) return emptyList()
        
        return videosDir.listFiles()?.filter { it.extension == "mp4" }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }
    
    /**
     * Delete video file
     */
    fun deleteVideo(file: File): Boolean {
        return try {
            file.delete()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete video", e)
            false
        }
    }
    
    /**
     * Delete all videos older than specified days
     */
    fun deleteOldVideos(daysOld: Int = 30) {
        val cutoffTime = System.currentTimeMillis() - (daysOld * 24 * 60 * 60 * 1000L)
        getAllVideos().filter { it.lastModified() < cutoffTime }.forEach { deleteVideo(it) }
    }
}
