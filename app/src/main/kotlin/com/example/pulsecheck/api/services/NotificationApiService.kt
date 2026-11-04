package com.example.pulsecheck.api.services

import com.example.pulsecheck.api.models.*
import retrofit2.Response
import retrofit2.http.*

interface NotificationApiService {
    
    @GET("/api/notifications/{userId}")
    suspend fun getNotifications(@Path("userId") userId: Int): Response<ApiResponse<NotificationListResponse>>
    
    @POST("/api/notifications")
    suspend fun createNotification(@Body request: NotificationRequest): Response<ApiResponse<Notification>>
    
    @PUT("/api/notifications/{id}/read")
    suspend fun markAsRead(@Path("id") notificationId: Int): Response<ApiResponse<Unit>>
    
    @DELETE("/api/notifications/{id}")
    suspend fun deleteNotification(@Path("id") notificationId: Int): Response<ApiResponse<Unit>>
    
    @GET("/api/notifications/{userId}/unread-count")
    suspend fun getUnreadCount(@Path("userId") userId: Int): Response<ApiResponse<UnreadCountResponse>>
}
