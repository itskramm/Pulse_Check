package com.example.pulsecheck.api.models

import com.google.gson.annotations.SerializedName

data class Notification(
    @SerializedName("id")
    val id: Int,
    
    @SerializedName("user_id")
    val userId: Int,
    
    @SerializedName("type")
    val type: String,
    
    @SerializedName("message")
    val message: String,
    
    @SerializedName("is_read")
    val isRead: Boolean,
    
    @SerializedName("sender_id")
    val senderId: String?,
    
    @SerializedName("time")
    val time: Long,

    @SerializedName("created_at")
    val createdAt: Long
)

data class NotificationRequest(
    @SerializedName("user_id")
    val userId: Int,
    
    @SerializedName("type")
    val type: String,
    
    @SerializedName("message")
    val message: String,
    
    @SerializedName("sender_id")
    val senderId: String? = null
)

data class NotificationListResponse(
    @SerializedName("notifications")
    val notifications: List<Notification>
)

data class UnreadCountResponse(
    @SerializedName("unread_count")
    val unreadCount: Int
)
