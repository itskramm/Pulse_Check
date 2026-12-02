package com.example.pulsecheck.api.models

import com.google.gson.annotations.SerializedName

data class User(
    @SerializedName("id")
    val id: Int,
    
    @SerializedName("full_name")
    val fullName: String,
    
    @SerializedName("phone")
    val phone: String,
    
    @SerializedName("email")
    val email: String?,
    
    @SerializedName("gender")
    val gender: String?,
    
    @SerializedName("permanent_address")
    val permanentAddress: String?,
    
    @SerializedName("work_address")
    val workAddress: String?,
    
    @SerializedName("other_addresses")
    val otherAddresses: String?,
    
    @SerializedName("created_at")
    val createdAt: String?
)

data class RegisterRequest(
    @SerializedName("full_name")
    val fullName: String,
    
    @SerializedName("phone")
    val phone: String,
    
    @SerializedName("email")
    val email: String,
    
    @SerializedName("password")
    val password: String
)

data class LoginRequest(
    @SerializedName("phone")
    val phone: String,
    
    @SerializedName("password")
    val password: String
)

data class LoginResponse(
    @SerializedName("user")
    val user: User,
    
    @SerializedName("session")
    val session: ApiSession
) {
    val sessionToken: String get() = session.token
}

data class ApiSession(
    @SerializedName("token") val token: String,
    @SerializedName("expires_at") val expiresAt: Long
)

data class UpdateProfileRequest(
    @SerializedName("full_name")
    val fullName: String?,
    
    @SerializedName("email")
    val email: String?,
    
    @SerializedName("gender")
    val gender: String?,
    
    @SerializedName("permanent_address")
    val permanentAddress: String?,
    
    @SerializedName("work_address")
    val workAddress: String?,
    
    @SerializedName("other_addresses")
    val otherAddresses: String?
)

data class ResetPasswordRequest(
    @SerializedName("phone")
    val phone: String,
    
    @SerializedName("new_password")
    val newPassword: String
)
