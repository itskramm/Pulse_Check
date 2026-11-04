package com.example.pulsecheck.api.services

import com.example.pulsecheck.api.models.*
import retrofit2.Response
import retrofit2.http.*

interface UserApiService {
    
    @POST("/api/users/register")
    suspend fun register(@Body request: RegisterRequest): Response<ApiResponse<LoginResponse>>
    
    @POST("/api/users/login")
    suspend fun login(@Body request: LoginRequest): Response<ApiResponse<LoginResponse>>
    
    @POST("/api/users/logout")
    suspend fun logout(): Response<ApiResponse<Unit>>
    
    @GET("/api/users/{id}")
    suspend fun getProfile(@Path("id") userId: Int): Response<ApiResponse<User>>
    
    @PUT("/api/users/{id}")
    suspend fun updateProfile(
        @Path("id") userId: Int,
        @Body request: UpdateProfileRequest
    ): Response<ApiResponse<User>>
    
    @POST("/api/users/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<ApiResponse<Unit>>
}
