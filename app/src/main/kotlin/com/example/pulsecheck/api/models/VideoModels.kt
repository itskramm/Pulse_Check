package com.example.pulsecheck.api.models

import com.google.gson.annotations.SerializedName

data class VideoMetadata(
    @SerializedName("id")
    val id: Int,
    
    @SerializedName("user_id")
    val userId: Int,
    
    @SerializedName("file_name")
    val fileName: String,
    
    @SerializedName("storage_path")
    val storagePath: String?,
    
    @SerializedName("cloud_url")
    val cloudUrl: String?,
    
    @SerializedName("duration_ms")
    val durationMs: Long,
    
    @SerializedName("file_size_bytes")
    val fileSizeBytes: Long,
    
    @SerializedName("alert_id")
    val alertId: Int?,
    
    @SerializedName("is_encrypted")
    val isEncrypted: Boolean,
    
    @SerializedName("viewable_by_contacts")
    val viewableByContacts: Boolean,
    
    @SerializedName("uploaded_at")
    val uploadedAt: String,
    
    @SerializedName("created_at")
    val createdAt: String
)

data class VideoRequest(
    @SerializedName("file_name")
    val fileName: String,
    
    @SerializedName("storage_path")
    val storagePath: String?,
    
    @SerializedName("cloud_url")
    val cloudUrl: String?,
    
    @SerializedName("duration_ms")
    val durationMs: Long,
    
    @SerializedName("file_size_bytes")
    val fileSizeBytes: Long,
    
    @SerializedName("alert_id")
    val alertId: Int?,
    
    @SerializedName("is_encrypted")
    val isEncrypted: Boolean = true,
    
    @SerializedName("viewable_by_contacts")
    val viewableByContacts: Boolean = false
)

data class VideoListResponse(
    @SerializedName("videos")
    val videos: List<VideoMetadata>
)

data class VideoShareRequest(
    @SerializedName("contact_ids")
    val contactIds: List<Int>
)

data class VideoShareResponse(
    @SerializedName("shared_count") val sharedCount: Int,
    @SerializedName("shares") val shares: List<VideoShareResult> = emptyList()
)

data class VideoShareResult(
    @SerializedName("phone") val phone: String?,
    @SerializedName("access_url") val accessUrl: String,
    @SerializedName("push_sent") val pushSent: Boolean = false,
    @SerializedName("email_sent") val emailSent: Boolean = false
)
