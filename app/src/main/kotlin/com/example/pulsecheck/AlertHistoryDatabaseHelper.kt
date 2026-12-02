package com.example.pulsecheck

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.example.pulsecheck.api.client.NetworkHelper
import com.example.pulsecheck.api.client.RetrofitClient
import com.example.pulsecheck.api.client.SessionManager
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlertHistoryDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    private val context: Context = context.applicationContext  // stored for getAlertWithVideos()

    override fun onCreate(db: SQLiteDatabase) = db.execSQL(CREATE_TABLE)

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_PATH_DISTANCE REAL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_PATH_DURATION INTEGER DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_PATH_POINTS INTEGER DEFAULT 0")
        }
        if (oldVersion < 3) db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_SERVER_ID INTEGER")
    }

    fun logAlert(triggerType: String, contactsSent: Int, status: String, location: String?): Long =
        logAlert(triggerType, contactsSent, status, location, 0.0, 0L, 0)

    fun logAlert(
        triggerType: String,
        contactsSent: Int,
        status: String,
        location: String?,
        pathDistance: Double,
        pathDuration: Long,
        pathPoints: Int
    ): Long {
        val now = System.currentTimeMillis()
        val date = Date(now)
        val values = ContentValues().apply {
            put(COL_TRIGGER_TYPE, triggerType)
            put(COL_TIMESTAMP, now)
            put(COL_DATE_DISPLAY, SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(date))
            put(COL_TIME_DISPLAY, SimpleDateFormat("h:mm a", Locale.getDefault()).format(date))
            put(COL_CONTACTS_SENT, contactsSent)
            put(COL_STATUS, status)
            put(COL_LOCATION, location ?: "Unknown")
            put(COL_PATH_DISTANCE, pathDistance)
            put(COL_PATH_DURATION, pathDuration)
            put(COL_PATH_POINTS, pathPoints)
        }
        return getWritableDatabase().use { it.insert(TABLE_HISTORY, null, values) }
    }

    fun getAllHistory(): List<AlertHistoryItem> {
        val items = mutableListOf<AlertHistoryItem>()
        getReadableDatabase().use { db ->
            db.query(TABLE_HISTORY, null, null, null, null, null, "$COL_TIMESTAMP DESC").use { cursor ->
                while (cursor.moveToNext()) {
                    val distanceIndex = cursor.getColumnIndex(COL_PATH_DISTANCE)
                    val durationIndex = cursor.getColumnIndex(COL_PATH_DURATION)
                    val pointsIndex = cursor.getColumnIndex(COL_PATH_POINTS)
                    items += AlertHistoryItem(
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_TRIGGER_TYPE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_DATE_DISPLAY)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_TIME_DISPLAY)),
                        cursor.getInt(cursor.getColumnIndexOrThrow(COL_CONTACTS_SENT)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_STATUS)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_LOCATION)),
                        if (distanceIndex >= 0) cursor.getDouble(distanceIndex) else 0.0,
                        if (durationIndex >= 0) cursor.getLong(durationIndex) else 0L,
                        if (pointsIndex >= 0) cursor.getInt(pointsIndex) else 0,
                        id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID))
                    )
                }
            }
        }
        return items
    }

    fun attachServerAlert(localId: Long, serverId: Int) {
        val values = ContentValues().apply { put(COL_SERVER_ID, serverId) }
        getWritableDatabase().use { it.update(TABLE_HISTORY, values, "$COL_ID=?", arrayOf(localId.toString())) }
    }

    fun syncWithServer() {
        val session = SessionManager.getInstance(context)
        val userId = session.getUserId()
        if (userId <= 0 || session.getSessionToken().isNullOrBlank()) return
        try {
            val result = runBlocking {
                NetworkHelper.executeApiCall { RetrofitClient.alertService.getAlertHistory(userId) }
            }
            val remote = when (result) {
                is NetworkHelper.ApiResult.Success -> result.data.data?.alerts.orEmpty()
                is NetworkHelper.ApiResult.Error -> return
            }
            val db = getWritableDatabase()
            db.use {
                it.beginTransaction()
                try {
                    remote.forEach { alert ->
                        val found = it.query(TABLE_HISTORY, arrayOf(COL_ID), "$COL_SERVER_ID=?",
                            arrayOf(alert.id.toString()), null, null, null).use { cursor -> cursor.moveToFirst() }
                        if (found) return@forEach
                        val localId = it.query(TABLE_HISTORY, arrayOf(COL_ID),
                            "$COL_SERVER_ID IS NULL AND $COL_TRIGGER_TYPE=? AND $COL_TIMESTAMP BETWEEN ? AND ?",
                            arrayOf(alert.triggerType, (alert.timestamp - 60_000).toString(), (alert.timestamp + 60_000).toString()),
                            null, null, null).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
                        if (localId != null) {
                            it.update(TABLE_HISTORY, ContentValues().apply { put(COL_SERVER_ID, alert.id) },
                                "$COL_ID=?", arrayOf(localId.toString()))
                        } else {
                            val timestamp = alert.timestamp
                            val date = Date(timestamp)
                            val contacts = alert.contactsSent.split(',').count { phone -> phone.isNotBlank() }
                            val values = ContentValues().apply {
                                put(COL_TRIGGER_TYPE, alert.triggerType)
                                put(COL_TIMESTAMP, timestamp)
                                put(COL_DATE_DISPLAY, SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(date))
                                put(COL_TIME_DISPLAY, SimpleDateFormat("h:mm a", Locale.getDefault()).format(date))
                                put(COL_CONTACTS_SENT, contacts)
                                put(COL_STATUS, alert.status)
                                put(COL_LOCATION, alert.location ?: "Unknown")
                                put(COL_PATH_DISTANCE, alert.pathDistance ?: 0.0)
                                put(COL_PATH_DURATION, alert.pathDuration ?: 0L)
                                put(COL_PATH_POINTS, alert.pathPoints?.toIntOrNull() ?: 0)
                                put(COL_SERVER_ID, alert.id)
                            }
                            it.insert(TABLE_HISTORY, null, values)
                        }
                    }
                    it.setTransactionSuccessful()
                } finally { it.endTransaction() }
            }
        } catch (e: Exception) {
            Log.w("AlertHistory", "Alert sync deferred: ${e.message}")
        }
    }

    fun clearHistory(): Boolean {
        val serverIds = getReadableDatabase().use { db ->
            db.query(TABLE_HISTORY, arrayOf(COL_SERVER_ID), "$COL_SERVER_ID IS NOT NULL", null, null, null, null).use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getInt(0)) }
            }
        }
        if (serverIds.isNotEmpty()) {
            val session = SessionManager.getInstance(context)
            if (session.getUserId() <= 0 || session.getSessionToken().isNullOrBlank()) return false
            val allDeleted = runBlocking {
                serverIds.all { id -> runCatching {
                    val response = RetrofitClient.alertService.deleteAlert(id)
                    response.isSuccessful || response.code() == 404
                }.getOrDefault(false) }
            }
            if (!allDeleted) return false
        }
        getWritableDatabase().use { it.delete(TABLE_HISTORY, null, null) }
        return true
    }

    data class AlertWithVideos(val alert: AlertHistoryItem, val videos: List<VideoRecord>)

    /**
     * Fetches a single alert with its linked video recordings.
     * readableDatabase wrapped in .use{} to prevent resource leak.
     */
    fun getAlertWithVideos(alertId: Long): AlertWithVideos? {
        val item = getReadableDatabase().use { db ->
            db.query(TABLE_HISTORY, null, "$COL_ID = ?",
                arrayOf(alertId.toString()), null, null, null).use { cursor ->
                if (!cursor.moveToFirst()) return null
                val distanceIndex = cursor.getColumnIndex(COL_PATH_DISTANCE)
                val durationIndex = cursor.getColumnIndex(COL_PATH_DURATION)
                val pointsIndex   = cursor.getColumnIndex(COL_PATH_POINTS)
                AlertHistoryItem(
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_TRIGGER_TYPE)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_DATE_DISPLAY)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_TIME_DISPLAY)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_CONTACTS_SENT)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_STATUS)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_LOCATION)),
                    if (distanceIndex >= 0) cursor.getDouble(distanceIndex) else 0.0,
                    if (durationIndex >= 0) cursor.getLong(durationIndex) else 0L,
                    if (pointsIndex >= 0) cursor.getInt(pointsIndex) else 0,
                    id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID))
                )
            }
        } ?: return null

        val videoDb = VideoDatabaseHelper(context)
        val videos = try { videoDb.getVideosByAlert(alertId.toString()) } catch (e: Exception) { emptyList() }
        videoDb.close()
        return AlertWithVideos(item, videos)
    }

    fun getTotalAlertCount(): Int =
        getReadableDatabase().use { db ->
            db.rawQuery("SELECT COUNT(*) FROM $TABLE_HISTORY", null).use {
                if (it.moveToFirst()) it.getInt(0) else 0
            }
        }

    companion object {
        private const val DATABASE_NAME = "pulsecheck_history.db"
        private const val DATABASE_VERSION = 3
        const val TABLE_HISTORY = "alert_history"
        const val COL_ID = "_id"
        private const val COL_SERVER_ID = "server_id"
        const val COL_TRIGGER_TYPE = "trigger_type"
        const val COL_TIMESTAMP = "timestamp"
        const val COL_DATE_DISPLAY = "date_display"
        const val COL_TIME_DISPLAY = "time_display"
        const val COL_CONTACTS_SENT = "contacts_sent"
        const val COL_STATUS = "status"
        const val COL_LOCATION = "location"
        const val COL_PATH_DISTANCE = "path_distance"
        const val COL_PATH_DURATION = "path_duration"
        const val COL_PATH_POINTS = "path_points"
        private val CREATE_TABLE = "CREATE TABLE $TABLE_HISTORY (" +
            "$COL_ID INTEGER PRIMARY KEY AUTOINCREMENT, $COL_TRIGGER_TYPE TEXT NOT NULL, " +
            "$COL_TIMESTAMP INTEGER NOT NULL, $COL_DATE_DISPLAY TEXT NOT NULL, " +
            "$COL_TIME_DISPLAY TEXT NOT NULL, $COL_CONTACTS_SENT INTEGER DEFAULT 0, " +
            "$COL_STATUS TEXT NOT NULL, $COL_LOCATION TEXT DEFAULT 'Unknown', " +
            "$COL_PATH_DISTANCE REAL DEFAULT 0, $COL_PATH_DURATION INTEGER DEFAULT 0, " +
            "$COL_PATH_POINTS INTEGER DEFAULT 0, $COL_SERVER_ID INTEGER);"
    }
}
