package com.example.pulsecheck

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity representing a video record in the database
 * Maps to the 'videos' table with 17 columns
 */
@Entity(tableName = "videos")
data class VideoEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    
    @ColumnInfo(name = "file_path")
    val filePath: String,
    
    @ColumnInfo(name = "file_name")
    val fileName: String,
    
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0,
    
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long = 0,
    
    @ColumnInfo(name = "recorded_at")
    val recordedAt: String,
    
    @ColumnInfo(name = "alert_id")
    val alertId: Int? = null,
    
    @ColumnInfo(name = "session_id")
    val sessionId: String? = null,
    
    @ColumnInfo(name = "is_compilation")
    val isCompilation: Int = 0,
    
    @ColumnInfo(name = "segment_number")
    val segmentNumber: Int = 0,
    
    @ColumnInfo(name = "shared_count")
    val sharedCount: Int = 0,
    
    @ColumnInfo(name = "uploaded_to_cloud")
    val uploadedToCloud: Int = 0,
    
    @ColumnInfo(name = "cloud_url")
    val cloudUrl: String? = null,
    
    @ColumnInfo(name = "notes")
    val notes: String? = null,
    
    @ColumnInfo(name = "is_encrypted")
    val isEncrypted: Int = 1,
    
    @ColumnInfo(name = "encryption_iv")
    val encryptionIV: String? = null,
    
    @ColumnInfo(name = "viewable_by_user")
    val viewableByUser: Int = 0
)
