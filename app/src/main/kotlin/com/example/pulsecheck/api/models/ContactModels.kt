package com.example.pulsecheck.api.models

import com.google.gson.annotations.SerializedName

data class Contact(
    @SerializedName("id")
    val id: Int,
    
    @SerializedName("user_id")
    val userId: Int,
    
    @SerializedName("name")
    val name: String,
    
    @SerializedName("affiliation")
    val affiliation: String?,
    
    @SerializedName("phone")
    val phone: String,
    
    @SerializedName("email")
    val email: String?,
    
    @SerializedName("gender")
    val gender: String?,
    
    @SerializedName("home_address")
    val homeAddress: String?,
    
    @SerializedName("work_address")
    val workAddress: String?,
    
    @SerializedName("other_address")
    val otherAddress: String?,
    
    @SerializedName("avatar_res")
    val avatarRes: Int?,
    
    @SerializedName("created_at")
    val createdAt: String?
)

data class ContactRequest(
    @SerializedName("user_id")
    val userId: Int,
    
    @SerializedName("name")
    val name: String,
    
    @SerializedName("affiliation")
    val affiliation: String?,
    
    @SerializedName("phone")
    val phone: String,
    
    @SerializedName("email")
    val email: String?,
    
    @SerializedName("gender")
    val gender: String?,
    
    @SerializedName("home_address")
    val homeAddress: String?,
    
    @SerializedName("work_address")
    val workAddress: String?,
    
    @SerializedName("other_address")
    val otherAddress: String?,
    
    @SerializedName("avatar_res")
    val avatarRes: Int?
)

data class ContactMutationResponse(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String,
    @SerializedName("phone") val phone: String
)
