package com.example.pulsecheck.api.models

import com.google.gson.annotations.SerializedName

data class ApiResponse<T>(
    @SerializedName("success")
    val success: Boolean,
    
    @SerializedName("data")
    val data: T? = null,
    
    @SerializedName("error")
    val error: String? = null,
    
    @SerializedName("message")
    val message: String? = null
)

data class ApiError(
    @SerializedName("success")
    val success: Boolean = false,
    
    @SerializedName("error")
    val error: String
)
