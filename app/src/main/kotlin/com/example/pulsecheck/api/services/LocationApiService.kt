package com.example.pulsecheck.api.services

import com.example.pulsecheck.api.models.*
import retrofit2.Response
import retrofit2.http.*

interface LocationApiService {
    
    @POST("/api/location")
    suspend fun saveLocation(@Body request: LocationSaveRequest): Response<ApiResponse<LocationUpdate>>
    
    @GET("/api/location/{alertId}")
    suspend fun getAlertLocationTracking(@Path("alertId") alertId: Int): Response<ApiResponse<LocationUpdateListResponse>>
    
    @GET("/api/location/live")
    suspend fun getLiveLocationByPhone(@Query("phone") phone: String): Response<ApiResponse<LiveLocationResponse>>
}

data class LocationSaveRequest(
    @com.google.gson.annotations.SerializedName("alert_id")
    val alertId: Int,
    
    @com.google.gson.annotations.SerializedName("latitude")
    val latitude: Double,
    
    @com.google.gson.annotations.SerializedName("longitude")
    val longitude: Double
)
