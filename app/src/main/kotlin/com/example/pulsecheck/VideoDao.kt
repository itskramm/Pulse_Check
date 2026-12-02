package com.example.pulsecheck

import androidx.room.*

/**
 * Data Access Object for video records
 * Provides type-safe database operations using Room
 */
@Dao
interface VideoDao {
    
    @Insert
    suspend fun insertVideo(video: VideoEntity): Long
    
    @Update
    suspend fun updateVideo(video: VideoEntity)
    
    @Delete
    suspend fun deleteVideo(video: VideoEntity)
    
    @Query("SELECT * FROM videos ORDER BY id DESC")
    suspend fun getAllVideos(): List<VideoEntity>
    
    @Query("SELECT * FROM videos WHERE uploaded_to_cloud = 0 ORDER BY id DESC")
    suspend fun getUnuploadedVideos(): List<VideoEntity>
    
    @Query("SELECT * FROM videos WHERE id = :videoId")
    suspend fun getVideoById(videoId: Long): VideoEntity?
    
    @Query("SELECT * FROM videos WHERE session_id = :sessionId AND is_compilation = 0 ORDER BY segment_number ASC")
    suspend fun getSessionSegments(sessionId: String): List<VideoEntity>
    
    @Query("SELECT * FROM videos WHERE session_id = :sessionId AND is_compilation = 1")
    suspend fun getSessionCompilation(sessionId: String): VideoEntity?
    
    @Query("SELECT * FROM videos WHERE is_compilation = 1 ORDER BY id DESC")
    suspend fun getAllCompilations(): List<VideoEntity>
    
    @Query("SELECT * FROM videos WHERE viewable_by_user = 1 ORDER BY id DESC")
    suspend fun getSharedVideos(): List<VideoEntity>
    
    @Query("SELECT SUM(file_size_bytes) FROM videos")
    suspend fun getTotalStorageUsed(): Long?
    
    @Query("SELECT COUNT(*) FROM videos")
    suspend fun getVideoCount(): Int
}
