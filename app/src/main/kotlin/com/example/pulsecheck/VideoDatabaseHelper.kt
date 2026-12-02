package com.example.pulsecheck

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.*

/**
 * Database helper for storing video recording metadata
 * Refactored to use Room persistence library with backward-compatible API
 * 
 * Stores:
 * - Video file paths
 * - Recording timestamps
 * - Duration
 * - File size
 * - Associated SOS alert ID
 * - Sync status (uploaded to cloud or not)
 */
class VideoDatabaseHelper(context: Context) {

    private val database: VideoDatabase = VideoDatabase.getInstance(context)
    private val videoDao: VideoDao = database.videoDao()
    
    // Compatibility properties for legacy code that accesses the database directly
    @Deprecated("Use Room-based methods instead", ReplaceWith("VideoDatabase.getInstance(context)"))
    val readableDatabase: SQLiteDatabase
        get() = throw UnsupportedOperationException("Direct database access is deprecated. Use Room-based methods.")
    
    @Deprecated("Use Room-based methods instead", ReplaceWith("VideoDatabase.getInstance(context)"))
    val writableDatabase: SQLiteDatabase
        get() = throw UnsupportedOperationException("Direct database access is deprecated. Use Room-based methods.")
    
    @Deprecated("Room automatically manages database connections")
    fun close() {
        // Room manages its own lifecycle, so this is a no-op for compatibility
    }

    /**
     * Add a new video record to database (encrypted, not viewable by default)
     * 
     * @param filePath Full path to encrypted video file
     * @param fileName Original video file name (before encryption)
     * @param durationMs Recording duration in milliseconds
     * @param fileSizeBytes File size in bytes
     * @param alertId Associated alert history ID (optional)
     * @param sessionId SOS session identifier for grouping segments
     * @param isCompilation Whether this is a compiled video (not a segment)
     * @param segmentNumber Order of this segment within the session (0 for compilations)
     * @param encryptionIV Encryption initialization vector
     * @param viewableByUser Whether user can view (default: false for security)
     * @return Video record ID
     */
    fun addVideo(
        filePath: String,
        fileName: String,
        durationMs: Long = 0,
        fileSizeBytes: Long = 0,
        alertId: Int? = null,
        sessionId: String? = null,
        isCompilation: Boolean = false,
        segmentNumber: Int = 0,
        encryptionIV: String? = null,
        viewableByUser: Boolean = false
    ): Long = runBlocking {
        val entity = VideoEntity(
            filePath = filePath,
            fileName = fileName,
            durationMs = durationMs,
            fileSizeBytes = fileSizeBytes,
            recordedAt = getCurrentTimestamp(),
            alertId = alertId,
            sessionId = sessionId,
            isCompilation = if (isCompilation) 1 else 0,
            segmentNumber = segmentNumber,
            sharedCount = 0,
            uploadedToCloud = 0,
            cloudUrl = null,
            notes = null,
            isEncrypted = 1,
            encryptionIV = encryptionIV,
            viewableByUser = if (viewableByUser) 1 else 0
        )
        
        val id = videoDao.insertVideo(entity)
        android.util.Log.d("VideoDB", "Added video: $fileName (ID: $id, Session: $sessionId, Segment: $segmentNumber, Compilation: $isCompilation)")
        id
    }

    /**
     * Update video record after sharing
     */
    fun updateVideoShared(videoId: Long, sharedCount: Int) = runBlocking {
        val video = videoDao.getVideoById(videoId)
        if (video != null) {
            videoDao.updateVideo(video.copy(sharedCount = sharedCount))
            android.util.Log.d("VideoDB", "Updated video $videoId: shared with $sharedCount contacts")
        }
    }

    /**
     * Update video record after cloud upload
     */
    fun updateVideoCloudStatus(videoId: Long, cloudUrl: String) = runBlocking {
        val video = videoDao.getVideoById(videoId)
        if (video != null) {
            videoDao.updateVideo(video.copy(uploadedToCloud = 1, cloudUrl = cloudUrl))
            android.util.Log.d("VideoDB", "Updated video $videoId: uploaded to $cloudUrl")
        }
    }

    /**
     * Mark a video segment as a compilation
     * Used when only one segment exists and no merge is needed
     */
    fun markSegmentAsCompilation(videoId: Long) = runBlocking {
        val video = videoDao.getVideoById(videoId)
        if (video != null) {
            videoDao.updateVideo(video.copy(isCompilation = 1))
            android.util.Log.d("VideoDB", "Marked video $videoId as compilation")
        }
    }

    /**
     * Get all videos ordered by newest first
     */
    fun getAllVideos(): List<VideoRecord> = runBlocking {
        videoDao.getAllVideos().map { it.toVideoRecord() }
    }

    /**
     * Get videos that haven't been uploaded to cloud
     */
    fun getUnuploadedVideos(): List<VideoRecord> = runBlocking {
        videoDao.getUnuploadedVideos().map { it.toVideoRecord() }
    }

    /**
     * Get video by ID
     */
    fun getVideoById(videoId: Long): VideoRecord? = runBlocking {
        videoDao.getVideoById(videoId)?.toVideoRecord()
    }

    /**
     * Delete video record
     */
    fun deleteVideo(videoId: Long): Boolean = runBlocking {
        val video = videoDao.getVideoById(videoId)
        if (video != null) {
            videoDao.deleteVideo(video)
            android.util.Log.d("VideoDB", "Deleted video $videoId: success=true")
            true
        } else {
            android.util.Log.d("VideoDB", "Deleted video $videoId: success=false")
            false
        }
    }

    /**
     * Get total storage used by videos
     */
    fun getTotalStorageUsed(): Long = runBlocking {
        videoDao.getTotalStorageUsed() ?: 0L
    }

    /**
     * Get recent videos (used for SOS alerts)
     * @param limit Maximum number of videos to return
     * @return List of recent videos ordered by newest first
     */
    fun getRecentVideos(limit: Int = 10): List<VideoRecord> = runBlocking {
        // Room doesn't have direct limit support in queries, so we'll take from getAllVideos
        getAllVideos().take(limit).also { videos ->
            android.util.Log.d("VideoDB", "Retrieved ${videos.size} recent videos")
        }
    }
    
    /**
     * Link video to alert ID
     * @param videoId Video record ID
     * @param alertId Alert identifier (can be String for cloud alerts)
     */
    fun linkVideoToAlert(videoId: Long, alertId: String) = runBlocking {
        val video = videoDao.getVideoById(videoId)
        if (video != null) {
            videoDao.updateVideo(video.copy(notes = "alert:$alertId"))
            android.util.Log.d("VideoDB", "Linked video $videoId to alert $alertId")
        } else {
            android.util.Log.w("VideoDB", "Failed to link video $videoId to alert $alertId")
        }
    }
    
    /**
     * Get videos by alert ID (from notes field)
     */
    fun getVideosByAlert(alertId: String): List<VideoRecord> = runBlocking {
        // Since Room doesn't support LIKE queries easily in this simple DAO,
        // we'll filter in memory
        videoDao.getAllVideos()
            .filter { it.notes?.contains("alert:$alertId") == true }
            .map { it.toVideoRecord() }
            .also { videos ->
                android.util.Log.d("VideoDB", "Found ${videos.size} videos for alert $alertId")
            }
    }

    /**
     * Get video count
     */
    fun getVideoCount(): Int = runBlocking {
        videoDao.getVideoCount()
    }

    /**
     * Get current timestamp in standard format
     */
    private fun getCurrentTimestamp(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return sdf.format(Date())
    }

    /**
     * Get all video segments for a specific SOS session (excluding compilations)
     * @param sessionId The SOS session identifier
     * @return List of segments ordered by segment number
     */
    fun getSessionSegments(sessionId: String): List<VideoRecord> = runBlocking {
        videoDao.getSessionSegments(sessionId).map { it.toVideoRecord() }.also { videos ->
            android.util.Log.d("VideoDB", "Found ${videos.size} segments for session $sessionId")
        }
    }

    /**
     * Get compilation video for a specific session
     * @param sessionId The SOS session identifier
     * @return Compilation video record, or null if not yet created
     */
    fun getSessionCompilation(sessionId: String): VideoRecord? = runBlocking {
        videoDao.getSessionCompilation(sessionId)?.toVideoRecord()
    }

    /**
     * Get all compilations (sorted by newest first)
     * @return List of compilation videos
     */
    fun getAllCompilations(): List<VideoRecord> = runBlocking {
        videoDao.getAllCompilations().map { it.toVideoRecord() }.also { videos ->
            android.util.Log.d("VideoDB", "Found ${videos.size} compilations")
        }
    }

    /**
     * Check if a session has a compilation already
     * @param sessionId The SOS session identifier
     * @return True if compilation exists
     */
    fun hasCompilation(sessionId: String): Boolean {
        return getSessionCompilation(sessionId) != null
    }
    
    /**
     * Get all shared videos (viewable by user)
     * Internal method for extension function support
     */
    internal fun getSharedVideosInternal(): List<VideoRecord> = runBlocking {
        videoDao.getSharedVideos().map { it.toVideoRecord() }
    }
    
    /**
     * Convert VideoEntity to VideoRecord for backward compatibility
     */
    private fun VideoEntity.toVideoRecord(): VideoRecord {
        return VideoRecord(
            id = id,
            filePath = filePath,
            fileName = fileName,
            durationMs = durationMs,
            fileSizeBytes = fileSizeBytes,
            recordedAt = recordedAt,
            alertId = alertId,
            sessionId = sessionId,
            isCompilation = isCompilation == 1,
            segmentNumber = segmentNumber,
            sharedCount = sharedCount,
            uploadedToCloud = uploadedToCloud == 1,
            cloudUrl = cloudUrl,
            notes = notes,
            isEncrypted = isEncrypted == 1,
            encryptionIV = encryptionIV,
            viewableByUser = viewableByUser == 1
        )
    }
}

/**
 * Data class representing a video record
 */
data class VideoRecord(
    val id: Long,
    val filePath: String,
    val fileName: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val recordedAt: String,
    val alertId: Int?,
    val sessionId: String? = null,
    val isCompilation: Boolean = false,
    val segmentNumber: Int = 0,
    val sharedCount: Int,
    val uploadedToCloud: Boolean,
    val cloudUrl: String?,
    val notes: String?,
    val isEncrypted: Boolean = true,
    val encryptionIV: String? = null,
    val viewableByUser: Boolean = false
) {
    /**
     * Get formatted file size
     */
    fun getFormattedSize(): String {
        val kb = fileSizeBytes / 1024.0
        val mb = kb / 1024.0
        
        return when {
            mb >= 1.0 -> String.format("%.2f MB", mb)
            kb >= 1.0 -> String.format("%.2f KB", kb)
            else -> "$fileSizeBytes bytes"
        }
    }

    /**
     * Get formatted duration
     */
    fun getFormattedDuration(): String {
        val seconds = durationMs / 1000
        val minutes = seconds / 60
        val remainingSeconds = seconds % 60
        
        return if (minutes > 0) {
            String.format("%d:%02d", minutes, remainingSeconds)
        } else {
            "${seconds}s"
        }
    }
    
    /**
     * Check if video is accessible to user
     */
    fun isAccessible(): Boolean {
        return viewableByUser
    }
    
    /**
     * Get security status badge
     */
    fun getSecurityBadge(): String {
        return when {
            !viewableByUser && isEncrypted -> "🔒 Secure (Admin Only)"
            !viewableByUser -> "🔒 Restricted"
            isEncrypted -> "🔐 Encrypted"
            else -> "📹 Available"
        }
    }
}

// ── New methods on VideoDatabaseHelper ──────────────────────────────────────

/**
 * Insert a video recorded from the map/record screen.
 * is_shared = 1 means contacts can see it in SharedGalleryActivity.
 */
fun VideoDatabaseHelper.insertVideo(
    fileName: String,
    filePath: String,
    alertId: String,
    sessionId: String? = null,
    segmentNumber: Int = 0,
    isCompilation: Boolean = false,
    durationMs: Int = 5000,
    isShared: Boolean = true
): Long {
    val id = addVideo(
        filePath        = filePath,
        fileName        = fileName,
        durationMs      = durationMs.toLong(),
        fileSizeBytes   = 0L,
        alertId         = null,
        sessionId       = sessionId,
        isCompilation   = isCompilation,
        segmentNumber   = segmentNumber,
        encryptionIV    = null,
        viewableByUser  = isShared
    )
    if (id > 0) linkVideoToAlert(id, alertId)
    return id
}

/**
 * Returns all videos marked as shared (visible to contacts in gallery).
 */
fun VideoDatabaseHelper.getSharedVideos(): List<VideoRecord> {
    return this.getSharedVideosInternal()
}
