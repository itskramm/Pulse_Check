package com.example.pulsecheck

import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Firebase Cloud Messaging (FCM) push notification sender.
 * Sends push notifications to emergency contacts who have PulseCheck installed.
 *
 * Uses FCM Legacy HTTP API (simple, no service account needed).
 * Set FCM_SERVER_KEY in SupabaseConfig to enable.
 * If blank, skips silently — graceful degradation.
 *
 * Topic pattern: sos_contacts_{userId}
 * Contacts subscribe to the topic when they install the app and are added as contacts.
 */
object FcmNotificationSender {

    private const val TAG = "FcmSender"
    private const val FCM_URL = "https://fcm.googleapis.com/fcm/send"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /**
     * Send an SOS push notification to all contacts subscribed to the user's topic.
     * Topic = "sos_contacts_{userId}" where userId is the user's phone number (URL-safe).
     */
    suspend fun sendSosNotification(
        context: Context,
        userId: String,
        senderName: String,
        locationText: String,
        mapsLink: String
    ) {
        if (SupabaseConfig.FCM_SERVER_KEY.isBlank()) {
            Log.d(TAG, "No FCM server key configured — skipping push notification")
            return
        }

        val topic = "sos_contacts_${userId.replace("+", "").replace(" ", "")}"
        val title = "🚨 SOS ALERT"
        val body = "$senderName needs help! Location: $locationText"

        try {
            withContext(Dispatchers.IO) {
                val notificationColor = String.format("#%06X", 0xFFFFFF and ContextCompat.getColor(context, R.color.pulse_primary))
                
                val payload = JSONObject().apply {
                    put("to", "/topics/$topic")
                    put("priority", "high")
                    put("notification", JSONObject().apply {
                        put("title", title)
                        put("body", body)
                        put("sound", "default")
                        put("icon", "ic_launcher")
                        put("color", notificationColor)
                    })
                    put("data", JSONObject().apply {
                        put("type", "SOS_ALERT")
                        put("sender_name", senderName)
                        put("location", locationText)
                        put("maps_link", mapsLink)
                        put("timestamp", System.currentTimeMillis().toString())
                    })
                }.toString()

                val requestBody = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder()
                    .url(FCM_URL)
                    .post(requestBody)
                    .addHeader("Authorization", "key=${SupabaseConfig.FCM_SERVER_KEY}")
                    .addHeader("Content-Type", "application/json")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        Log.d(TAG, "FCM notification sent to topic: $topic")
                    } else {
                        Log.w(TAG, "FCM failed ${response.code}: ${response.body?.string()}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "FCM send error", e)
        }
    }

    /**
     * Subscribe a device token to the user's SOS topic.
     * Call this when a contact is added who has the app installed.
     */
    suspend fun subscribeToSosTopic(userId: String, deviceToken: String) {
        if (SupabaseConfig.FCM_SERVER_KEY.isBlank()) return
        val topic = "sos_contacts_${userId.replace("+", "").replace(" ", "")}"
        try {
            withContext(Dispatchers.IO) {
                val url = "https://iid.googleapis.com/iid/v1/$deviceToken/rel/topics/$topic"
                val request = Request.Builder()
                    .url(url)
                    .post(ByteArray(0).toRequestBody())
                    .addHeader("Authorization", "key=${SupabaseConfig.FCM_SERVER_KEY}")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    Log.d(TAG, "Subscribe to $topic: ${response.code}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "FCM subscribe error", e)
        }
    }
}
