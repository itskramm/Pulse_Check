package com.example.pulsecheck.api.services

import com.example.pulsecheck.api.models.*
import retrofit2.Response
import retrofit2.http.*

interface VideoApiService {
    
    @POST("/api/videos")
    suspend fun saveVideoMetadata(@Body request: VideoRequest): Response<ApiResponse<VideoMetadata>>
    
    @GET("/api/videos/{userId}")
    suspend fun getUserVideos(@Path("userId") userId: Int): Response<ApiResponse<VideoListResponse>>
    
    @GET("/api/videos/{id}")
    suspend fun getVideoDetails(@Path("id") videoId: Int): Response<ApiResponse<VideoMetadata>>
    
    @PUT("/api/videos/{id}")
    suspend fun updateVideo(
        @Path("id") videoId: Int,
        @Body request: VideoRequest
    ): Response<ApiResponse<VideoMetadata>>
    
    @DELETE("/api/videos/{id}")
    suspend fun deleteVideo(@Path("id") videoId: Int): Response<ApiResponse<Unit>>
    
    @POST("/api/videos/{id}/share")
    suspend fun shareVideo(
        @Path("id") videoId: Int,
        @Body request: VideoShareRequest
    ): Response<ApiResponse<VideoShareResponse>>
    
    @GET("/api/videos/shared/{contactId}")
    suspend fun getSharedVideos(@Path("contactId") contactId: Int): Response<ApiResponse<VideoListResponse>>
}
