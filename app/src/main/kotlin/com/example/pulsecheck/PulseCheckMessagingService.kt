package com.example.pulsecheck

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Handles incoming FCM push notifications.
 *
 * When User A triggers SOS, User B (contact with the app) receives a push.
 * This service:
 * 1. Stores a TYPE_SOS_RECEIVED notification in the local DB with sender's userId
 * 2. Shows a system notification with a "View Location" action
 * 3. Tapping the notification opens ContactMapViewActivity directly
 *
 * The sender's userId is passed in the FCM data payload as "sender_id".
 */
class PulseCheckMessagingService : FirebaseMessagingService() {

    companion object {
        private const val CHANNEL_ID   = "pulsecheck_sos"
        private const val CHANNEL_NAME = "SOS Alerts"
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val data       = message.data
        val type       = data["type"] ?: return
        val senderId   = data["sender_id"] ?: data["userId"] ?: ""
        val senderName = data["sender_name"] ?: "Someone"
        val location   = data["location"] ?: "Unknown"
        val mapsLink   = data["maps_link"] ?: ""

        if (type == "VIDEO_SHARED") {
            val videoUrl = data["video_url"] ?: return
            val notifDb = NotificationDatabaseHelper(this)
            notifDb.addNotification(NotificationDatabaseHelper.TYPE_VIDEO_SHARED,
                message.notification?.body ?: "An emergency video was shared with you", senderId = senderId)
            notifDb.close()
            showVideoNotification(message.notification?.title ?: "Emergency video shared", videoUrl)
            return
        }
        if (type != "SOS_ALERT") return

        // 1 — Store in local notifications DB so it appears in Notification.kt
        val notifDb = NotificationDatabaseHelper(this)
        notifDb.addNotification(
            type    = NotificationDatabaseHelper.TYPE_SOS_RECEIVED,
            message = "$senderName needs help! Location: $location",
            senderId = senderId
        )
        notifDb.close()

        // 2 — Show system notification with tap-to-open live map
        showSystemNotification(senderName, location, senderId)
    }

    private fun showSystemNotification(
        senderName: String,
        location: String,
        senderId: String
    ) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Create channel (Android 8+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Emergency SOS alerts from your contacts"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }

        // Tap notification → open ContactMapViewActivity
        val openMapIntent = Intent(this, ContactMapViewActivity::class.java).apply {
            putExtra(ContactMapViewActivity.EXTRA_USER_ID, senderId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openMapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Tap notification → open Notification screen (alternative)
        val openNotifIntent = Intent(this, Notification::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifPending = PendingIntent.getActivity(
            this, 1, openNotifIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.heart)
            .setContentTitle("🚨 SOS ALERT")
            .setContentText("$senderName needs help! Location: $location")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("$senderName needs help!\n📍 Location: $location\n\nTap to see live location on map."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)           // tap → live map
            .addAction(R.drawable.locating, "📍 View Live Location", pendingIntent)
            .addAction(R.drawable.notifications, "Notifications", notifPending)
            .build()

        nm.notify(System.currentTimeMillis().toInt(), notification)
    }

    private fun showVideoNotification(title: String, videoUrl: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH))
        }
        val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(videoUrl)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(this, 2, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        nm.notify(System.currentTimeMillis().toInt(), NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.notifications)
            .setContentTitle(title)
            .setContentText("Tap to view the private video link")
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build())
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        FcmTokenRegistrar.register(this)
    }
}
