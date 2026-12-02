package com.example.pulsecheck

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.util.Log
import com.example.pulsecheck.api.client.NetworkHelper
import com.example.pulsecheck.api.client.RetrofitClient
import com.example.pulsecheck.api.client.SessionManager
import kotlinx.coroutines.runBlocking

class NotificationDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val appContext = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) = db.execSQL(CREATE_TABLE)

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_SENDER_ID TEXT DEFAULT ''")
        }
        if (oldVersion < 3) db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_SERVER_ID INTEGER")
    }

    fun addNotification(type: String, message: String, senderId: String = "") {
        val time = SimpleDateFormat("MMM dd, h:mm a", Locale.getDefault()).format(Date())
        val values = ContentValues().apply {
            put(COL_TYPE, type)
            put(COL_MESSAGE, message)
            put(COL_TIME, time)
            put(COL_SENDER_ID, senderId)
        }
        getWritableDatabase().use { it.insert(TABLE, null, values) }
    }

    fun getAll(): List<NotificationItem> {
        val list = mutableListOf<NotificationItem>()
        getReadableDatabase().use { db ->
            db.query(TABLE, null, null, null, null, null, "$COL_ID DESC").use { cursor ->
                while (cursor.moveToNext()) {
                    val senderIdx = cursor.getColumnIndex(COL_SENDER_ID)
                    list += NotificationItem(
                        cursor.getInt(cursor.getColumnIndexOrThrow(COL_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_TYPE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_MESSAGE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_TIME)),
                        if (senderIdx >= 0) cursor.getString(senderIdx) ?: "" else ""
                    )
                }
            }
        }
        return list
    }

    fun getCount(): Int =
        getReadableDatabase().use { db ->
            db.rawQuery("SELECT COUNT(*) FROM $TABLE", null).use {
                if (it.moveToFirst()) it.getInt(0) else 0
            }
        }

    fun syncWithServer() {
        val session = SessionManager.getInstance(appContext)
        val userId = session.getUserId()
        if (userId <= 0 || session.getSessionToken().isNullOrBlank()) return
        try {
            val result = runBlocking {
                NetworkHelper.executeApiCall { RetrofitClient.notificationService.getNotifications(userId) }
            }
            val remote = when (result) {
                is NetworkHelper.ApiResult.Success -> result.data.data?.notifications.orEmpty()
                is NetworkHelper.ApiResult.Error -> return
            }
            getWritableDatabase().use { db ->
                db.beginTransaction()
                try {
                    remote.forEach { item ->
                        val exists = db.query(TABLE, arrayOf(COL_ID), "$COL_SERVER_ID=?", arrayOf(item.id.toString()), null, null, null)
                            .use { it.moveToFirst() }
                        if (!exists) {
                            val matchingLocalId = db.query(TABLE, arrayOf(COL_ID), "$COL_SERVER_ID IS NULL AND $COL_TYPE=? AND $COL_MESSAGE=?",
                                arrayOf(item.type, item.message), null, null, "$COL_ID ASC").use { if (it.moveToFirst()) it.getLong(0) else null }
                            if (matchingLocalId != null) {
                                db.execSQL("UPDATE $TABLE SET $COL_SERVER_ID=? WHERE $COL_ID=?", arrayOf(item.id, matchingLocalId))
                            } else {
                                db.insert(TABLE, null, ContentValues().apply {
                                    put(COL_TYPE, item.type); put(COL_MESSAGE, item.message)
                                    put(COL_TIME, SimpleDateFormat("MMM dd, h:mm a", Locale.getDefault()).format(Date(item.time)))
                                    put(COL_SENDER_ID, item.senderId ?: ""); put(COL_SERVER_ID, item.id)
                                })
                            }
                        }
                    }
                    db.setTransactionSuccessful()
                } finally { db.endTransaction() }
            }
        } catch (e: Exception) {
            Log.w("Notifications", "Notification sync deferred: ${e.message}")
        }
    }

    fun clearAll(): Boolean {
        val serverIds = getReadableDatabase().use { db ->
            db.query(TABLE, arrayOf(COL_SERVER_ID), "$COL_SERVER_ID IS NOT NULL", null, null, null, null).use {
                buildList { while (it.moveToNext()) add(it.getInt(0)) }
            }
        }
        if (serverIds.isNotEmpty()) {
            val session = SessionManager.getInstance(appContext)
            if (session.getUserId() <= 0 || session.getSessionToken().isNullOrBlank()) return false
            val removed = runBlocking {
                serverIds.all { id -> runCatching {
                    val response = RetrofitClient.notificationService.deleteNotification(id)
                    response.isSuccessful || response.code() == 404
                }.getOrDefault(false) }
            }
            if (!removed) return false
        }
        getWritableDatabase().use { it.delete(TABLE, null, null) }
        return true
    }

    class NotificationItem(
        @JvmField val id: Int,
        @JvmField val type: String,
        @JvmField val message: String,
        @JvmField val time: String,
        @JvmField val senderId: String = ""
    )

    companion object {
        private const val DB_NAME = "pulsecheck_notifications.db"
        private const val DB_VERSION = 3
        const val TABLE = "notifications"
        const val COL_ID = "_id"
        const val COL_TYPE = "type"
        const val COL_MESSAGE = "message"
        const val COL_TIME = "time"
        const val COL_SENDER_ID = "sender_id"   // phone/ANDROID_ID of whoever triggered SOS
        const val COL_SERVER_ID = "server_id"
        const val TYPE_CONTACT_ADDED = "contact_added"
        const val TYPE_SOS_SENT = "sos_sent"
        const val TYPE_SOS_RECEIVED = "sos_received"  // contact sees this when someone needs help
        const val TYPE_VIDEO_RECORDED = "video_recorded"
        const val TYPE_VIDEO_SHARED = "video_shared"
        const val TYPE_CLOUD_SYNC = "cloud_sync"
        private val CREATE_TABLE = "CREATE TABLE $TABLE (" +
            "$COL_ID INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "$COL_TYPE TEXT NOT NULL, $COL_MESSAGE TEXT NOT NULL, " +
            "$COL_TIME TEXT NOT NULL, $COL_SENDER_ID TEXT DEFAULT '', $COL_SERVER_ID INTEGER);"
    }
}
