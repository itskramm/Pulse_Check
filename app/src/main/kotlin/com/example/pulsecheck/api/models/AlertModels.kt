package com.example.pulsecheck.api.models

import com.google.gson.annotations.SerializedName

data class AlertHistory(
    @SerializedName("id")
    val id: Int,
    
    @SerializedName("user_id")
    val userId: Int,
    
    @SerializedName("trigger_type")
    val triggerType: String,
    
    @SerializedName("timestamp")
    val timestamp: Long,
    
    @SerializedName("contacts_sent")
    val contactsSent: String,
    
    @SerializedName("status")
    val status: String,
    
    @SerializedName("location")
    val location: String?,
    
    @SerializedName("path_distance")
    val pathDistance: Double?,
    
    @SerializedName("path_duration")
    val pathDuration: Long?,
    
    @SerializedName("path_points")
    val pathPoints: String?,
    
    @SerializedName("created_at")
    val createdAt: String
)

data class AlertRequest(
    @SerializedName("trigger_type")
    val triggerType: String,
    
    @SerializedName("contacts_sent")
    val contactsSent: String,
    
    @SerializedName("location")
    val location: String?,
    
    @SerializedName("path_distance")
    val pathDistance: Double? = 0.0,
    
    @SerializedName("path_duration")
    val pathDuration: Long? = 0L,
    
    @SerializedName("path_points")
    val pathPoints: String? = null
)

data class AlertCreateResponse(
    @SerializedName("id") val id: Int,
    @SerializedName("trigger_type") val triggerType: String,
    @SerializedName("timestamp") val timestamp: Long,
    @SerializedName("status") val status: String
)

data class AlertListResponse(
    @SerializedName("alerts")
    val alerts: List<AlertHistory>
)

data class AlertStatusUpdateRequest(
    @SerializedName("status")
    val status: String
)

data class LocationUpdate(
    @SerializedName("id")
    val id: Int,
    
    @SerializedName("alert_id")
    val alertId: Int,
    
    @SerializedName("latitude")
    val latitude: Double,
    
    @SerializedName("longitude")
    val longitude: Double,
    
    @SerializedName("timestamp")
    val timestamp: Long,
    
    @SerializedName("created_at")
    val createdAt: String
)

data class LocationUpdateListResponse(
    @SerializedName("locations")
    val locations: List<LocationUpdate>
)

data class LiveLocationResponse(
    @SerializedName("locations") val locations: List<LocationUpdate>,
    @SerializedName("last_update") val lastUpdate: Long?
)
