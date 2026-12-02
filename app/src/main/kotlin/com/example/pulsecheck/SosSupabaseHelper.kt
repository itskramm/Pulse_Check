package com.example.pulsecheck

import android.content.Context
import android.util.Log
import com.example.pulsecheck.api.client.NetworkHelper
import com.example.pulsecheck.api.client.RetrofitClient
import com.example.pulsecheck.api.client.SessionManager as ApiSessionManager
import com.example.pulsecheck.api.services.LocationSaveRequest

/** Authenticated SOS location calls to the Railway API backed by Supabase Postgres. */
object SosSupabaseHelper {
    private const val TAG = "SosLocation"

    fun isEnabled(context: Context): Boolean = ApiSessionManager.getInstance(context).isLoggedIn()

    fun reset() = RetrofitClient.reset()

    suspend fun pushLocation(context: Context, latitude: Double, longitude: Double, serverAlertId: Int?) {
        val alertId = serverAlertId ?: return
        if (!NetworkHelper.isNetworkAvailable(context)) return
        when (val result = NetworkHelper.executeApiCall {
            RetrofitClient.locationService.saveLocation(LocationSaveRequest(alertId, latitude, longitude))
        }) {
            is NetworkHelper.ApiResult.Success -> Log.d(TAG, "Location pushed to the authenticated API")
            is NetworkHelper.ApiResult.Error -> Log.w(TAG, "Location push failed: ${result.message}")
        }
    }

    suspend fun fetchLatestLocation(context: Context, userId: String): Pair<Double, Double>? {
        if (!NetworkHelper.isNetworkAvailable(context)) return null
        return try {
            val response = RetrofitClient.locationService.getLiveLocationByPhone(userId)
            if (!response.isSuccessful) null else response.body()?.data?.locations?.firstOrNull()
                ?.let { it.latitude to it.longitude }
        } catch (e: Exception) {
            Log.e(TAG, "Live location fetch failed", e)
            null
        }
    }
}
