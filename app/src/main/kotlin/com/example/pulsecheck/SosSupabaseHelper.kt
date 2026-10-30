package com.example.pulsecheck

import android.content.Context
import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Lazy singleton Supabase client for SOS features.
 * Guards every access with SupabaseConfig.isEnabled() so offline mode works cleanly.
 * Call reset() after saving new credentials in SupabaseSettings.
 *
 * Import note: Maven coordinate uses hyphen (jan-tennert) but Kotlin
 * package path uses underscore (jan_tennert). BOM 2.5.4.
 */
object SosSupabaseHelper {

    private const val TAG = "SosSupabaseHelper"

    @Volatile
    private var clientInstance: Any? = null   // typed as Any to avoid hard compile dep

    /**
     * Returns a live Supabase client or null if credentials are not configured.
     * Uses the existing PulseCheckApplication-initialized client when available.
     */
    fun isEnabled(context: Context): Boolean =
        SupabaseConfig.SUPABASE_URL.isNotBlank() &&
        SupabaseConfig.SUPABASE_ANON_KEY.isNotBlank()

    /** Invalidate the cached client after credential changes. */
    fun reset() {
        clientInstance = null
        Log.d(TAG, "Client cache reset")
    }

    /**
     * Insert a location update row into Supabase via the REST API using OkHttp.
     * Falls back silently if Supabase is not configured.
     */
    suspend fun pushLocation(
        context: Context,
        userId: String,
        latitude: Double,
        longitude: Double,
        sosAlertId: String
    ) {
        if (!isEnabled(context)) {
            Log.w(TAG, "Supabase not configured — skipping location push")
            return
        }
        try {
            val json = """{"text_user_id":"$userId","latitude":$latitude,"longitude":$longitude,"sos_alert_id":"$sosAlertId","timestamp_ms":${System.currentTimeMillis()}}"""
            val url = "${SupabaseConfig.SUPABASE_URL}/rest/v1/location_updates"
            val client = okhttp3.OkHttpClient()
            val body = json.toRequestBody("application/json".toMediaType())
            val request = okhttp3.Request.Builder()
                .url(url)
                .post(body)
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.SUPABASE_ANON_KEY}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .build()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "Location push failed: ${response.code} ${response.body?.string()}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "pushLocation error", e)
        }
    }

    /**
     * Query the latest location for a given userId from Supabase.
     * Returns Pair(latitude, longitude) or null.
     */
    suspend fun fetchLatestLocation(
        context: Context,
        userId: String
    ): Pair<Double, Double>? {
        if (!isEnabled(context)) return null
        return try {
            val url = "${SupabaseConfig.SUPABASE_URL}/rest/v1/location_updates" +
                "?text_user_id=eq.$userId&order=timestamp_ms.desc&limit=1"
            val client = okhttp3.OkHttpClient()
            val request = okhttp3.Request.Builder()
                .url(url)
                .get()
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.SUPABASE_ANON_KEY}")
                .addHeader("Accept", "application/json")
                .build()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body?.string() ?: return@withContext null
                    val arr = org.json.JSONArray(body)
                    if (arr.length() == 0) return@withContext null
                    val obj = arr.getJSONObject(0)
                    Pair(obj.getDouble("latitude"), obj.getDouble("longitude"))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchLatestLocation error", e)
            null
        }
    }
}
