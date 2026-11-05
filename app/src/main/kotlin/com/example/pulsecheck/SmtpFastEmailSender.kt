package com.example.pulsecheck

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * SMTPfast REST API email sender.
 * Free tier: 3,000 emails/month — https://smtpfa.st/docs
 *
 * If SMTPFAST_API_KEY is blank, falls back to the existing JavaMail SosEmailSender.
 * This means zero downtime if the API key is not yet configured.
 */
object SmtpFastEmailSender {

    private const val TAG = "SmtpFastEmail"
    private const val API_URL = "https://api.smtpfa.st/v1/send"
    private const val FROM_EMAIL = "noreply@pulsecheck.app"
    private const val FROM_NAME = "PulseCheck Emergency"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * Send an SOS alert email to a single recipient.
     * Returns true on success, false on failure.
     * Falls back to JavaMail if API key is not configured.
     */
    suspend fun sendSosEmail(
        toEmail: String,
        toName: String,
        senderName: String,
        locationText: String,
        mapsLink: String,
        timestamp: String,
        triggerReason: String
    ): Boolean {
        // Fall back to JavaMail if no API key
        if (SupabaseConfig.SMTPFAST_API_KEY.isBlank()) {
            Log.d(TAG, "No SMTPfast key — using JavaMail fallback for $toEmail")
            return false // caller handles fallback
        }

        val subject = "🚨 SOS ALERT — $senderName needs help"
        val htmlBody = buildHtmlBody(senderName, locationText, mapsLink, timestamp, triggerReason)

        return try {
            withContext(Dispatchers.IO) {
                val jsonPayload = JSONObject().apply {
                    put("from", JSONObject().apply {
                        put("email", FROM_EMAIL)
                        put("name", FROM_NAME)
                    })
                    put("to", org.json.JSONArray().apply {
                        put(JSONObject().apply {
                            put("email", toEmail)
                            put("name", toName.ifBlank { toEmail })
                        })
                    })
                    put("subject", subject)
                    put("html", htmlBody)
                }.toString()

                val body = jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder()
                    .url(API_URL)
                    .post(body)
                    .addHeader("Authorization", "Bearer ${SupabaseConfig.SMTPFAST_API_KEY}")
                    .addHeader("Content-Type", "application/json")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        Log.d(TAG, "Email sent to $toEmail via SMTPfast")
                        true
                    } else {
                        Log.w(TAG, "SMTPfast failed ${response.code}: ${response.body?.string()}")
                        false
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "SMTPfast exception for $toEmail", e)
            false
        }
    }

    private fun buildHtmlBody(
        senderName: String,
        locationText: String,
        mapsLink: String,
        timestamp: String,
        triggerReason: String
    ) = """
        <!DOCTYPE html>
        <html>
        <body style="font-family:sans-serif;background:#FFEEF0;padding:20px">
          <div style="background:white;border-radius:16px;padding:24px;max-width:480px;margin:auto">
            <h1 style="color:#EF5350;margin:0 0 8px">🚨 SOS ALERT</h1>
            <p style="color:#333;font-size:16px"><strong>$senderName</strong> has triggered an emergency alert.</p>
            <hr style="border:1px solid #FFEEF0;margin:16px 0"/>
            <p><strong>Time:</strong> $timestamp</p>
            <p><strong>Location:</strong> $locationText</p>
            <p><strong>Reason:</strong> $triggerReason</p>
            <a href="$mapsLink" style="display:inline-block;background:#EF5350;color:white;padding:12px 24px;border-radius:24px;text-decoration:none;margin-top:16px;font-weight:bold">
              📍 View on Map
            </a>
            <p style="margin-top:24px;color:#999;font-size:12px">
              This alert was sent automatically by PulseCheck.
            </p>
          </div>
        </body>
        </html>
    """.trimIndent()
    // Note: Email HTML uses hardcoded light theme colors (#FFEEF0, #EF5350) as inline styles.
    // This is standard practice for email clients which don't support external stylesheets or dark mode.
}
