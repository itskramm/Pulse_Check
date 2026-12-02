package com.example.pulsecheck

import android.content.Context
import android.telephony.SmsManager
import android.util.Log
import com.example.pulsecheck.api.client.NetworkHelper
import com.example.pulsecheck.api.client.RetrofitClient
import com.example.pulsecheck.api.client.SessionManager
import com.example.pulsecheck.api.models.VideoShareRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object CompilationNotificationSender {
    private const val TAG = "CompilationNotification"

    suspend fun sendToContacts(
        context: Context,
        contacts: List<contact>,
        videoUrl: String,
        sessionId: String,
        location: String,
        senderName: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        val videoId = Regex("/api/videos/(\\d+)/file").find(videoUrl)?.groupValues?.get(1)?.toIntOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Uploaded video URL is invalid"))
        val session = SessionManager.getInstance(context)
        if (!session.isLoggedIn()) return@withContext Result.failure(IllegalStateException("Sign in to share the video"))

        val remoteContacts = when (val result = NetworkHelper.executeApiCall {
            RetrofitClient.contactService.getContacts(session.getUserId())
        }) {
            is NetworkHelper.ApiResult.Success -> result.data.data.orEmpty()
            is NetworkHelper.ApiResult.Error -> return@withContext Result.failure(IllegalStateException(result.message))
        }
        fun normalize(phone: String) = phone.filter(Char::isDigit).takeLast(10)
        val requested = contacts.map { normalize(it.getNumber()) }.toSet()
        val serverContacts = remoteContacts.filter { normalize(it.phone) in requested }
        if (serverContacts.isEmpty()) return@withContext Result.success(0)

        val share = when (val result = NetworkHelper.executeApiCall {
            RetrofitClient.videoService.shareVideo(videoId, VideoShareRequest(serverContacts.map { it.id }))
        }) {
            is NetworkHelper.ApiResult.Success -> result.data.data
                ?: return@withContext Result.failure(IllegalStateException("Server returned no share links"))
            is NetworkHelper.ApiResult.Error -> return@withContext Result.failure(IllegalStateException(result.message))
        }
        val links = share.shares.associateBy { normalize(it.phone.orEmpty()) }
        val videoDb = VideoDatabaseHelper(context)
        val duration = try {
            videoDb.getSessionCompilation(sessionId)?.durationMs?.let { formatDuration(it) } ?: "Unknown"
        } finally { videoDb.close() }
        var delivered = 0
        contacts.forEach { contact ->
            val shareInfo = links[normalize(contact.getNumber())] ?: return@forEach
            val smsSent = if (contact.getNumber().isNotBlank()) sendSms(contact, senderName, duration, location, shareInfo.accessUrl) else false
            val emailSent = shareInfo.emailSent || (contact.getEmail().isNotBlank() && SosEmailSender.sendCustomEmail(
                context, contact.getEmail(), senderName, "Emergency video shared by $senderName",
                "<p>${senderName.htmlEscape()} shared an emergency video.</p><p>Duration: ${duration.htmlEscape()}</p>" +
                    "<p>Location: ${location.htmlEscape()}</p><p><a href=\"${shareInfo.accessUrl}\">Watch video (link expires in 72 hours)</a></p>"
            ))
            if (smsSent || shareInfo.pushSent || emailSent) delivered++
            else Log.w(TAG, "No delivery channel confirmed for ${contact.getName()}")
        }
        Result.success(delivered)
    }

    private fun sendSms(contact: contact, sender: String, duration: String, location: String, link: String): Boolean = try {
        val message = "PulseCheck emergency video: $sender recorded a $duration video. Watch (expires in 72 hours): $link. Location: $location"
        val sms = SmsManager.getDefault()
        sms.sendMultipartTextMessage(contact.getNumber(), null, sms.divideMessage(message), null, null)
        true
    } catch (error: Exception) {
        Log.w(TAG, "SMS failed for ${contact.getName()}", error)
        false
    }

    private fun formatDuration(ms: Long): String {
        val seconds = ms / 1000
        return if (seconds >= 60) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"
    }

    private fun String.htmlEscape() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
