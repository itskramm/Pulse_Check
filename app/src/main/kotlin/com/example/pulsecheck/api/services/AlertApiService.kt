package com.example.pulsecheck.api.services

import com.example.pulsecheck.api.models.*
import retrofit2.Response
import retrofit2.http.*

interface AlertApiService {
    
    @POST("/api/alerts")
    suspend fun createAlert(@Body request: AlertRequest): Response<ApiResponse<AlertCreateResponse>>
    
    @GET("/api/alerts/{userId}?page=1&limit=100")
    suspend fun getAlertHistory(@Path("userId") userId: Int): Response<ApiResponse<AlertListResponse>>
    
    @GET("/api/alerts/{id}")
    suspend fun getAlertDetails(@Path("id") alertId: Int): Response<ApiResponse<AlertHistory>>
    
    @PUT("/api/alerts/{id}/status")
    suspend fun updateAlertStatus(
        @Path("id") alertId: Int,
        @Body request: AlertStatusUpdateRequest
    ): Response<ApiResponse<Unit>>

    @DELETE("/api/alerts/{id}")
    suspend fun deleteAlert(@Path("id") alertId: Int): Response<Unit>
    
    @GET("/api/alerts/{id}/location-updates")
    suspend fun getLocationUpdates(@Path("id") alertId: Int): Response<ApiResponse<LocationUpdateListResponse>>
}
