package com.example.pulsecheck.api.services

import com.example.pulsecheck.api.models.ApiResponse
import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

data class FcmTokenRequest(
    @SerializedName("token") val token: String,
    @SerializedName("device_id") val deviceId: String
)

interface FcmApiService {
    @POST("/api/fcm/register")
    suspend fun register(@Body request: FcmTokenRequest): Response<ApiResponse<Any>>
}
