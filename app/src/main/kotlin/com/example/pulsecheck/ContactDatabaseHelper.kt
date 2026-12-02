package com.example.pulsecheck

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.example.pulsecheck.api.client.NetworkHelper
import com.example.pulsecheck.api.client.RetrofitClient
import com.example.pulsecheck.api.client.SessionManager
import com.example.pulsecheck.api.models.Contact
import com.example.pulsecheck.api.models.ContactRequest
import kotlinx.coroutines.runBlocking

class ContactDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
    private val appContext = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) = db.execSQL(CREATE_TABLE)

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_CONTACTS ADD COLUMN $COL_EMAIL TEXT DEFAULT ''")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE $TABLE_CONTACTS ADD COLUMN $COL_SERVER_ID INTEGER")
            db.execSQL("ALTER TABLE $TABLE_CONTACTS ADD COLUMN $COL_SYNC_STATE INTEGER NOT NULL DEFAULT 1")
        }
    }

    fun insertContact(
        name: String, affiliation: String, phone: String, email: String?,
        gender: String?, homeAddress: String?, workAddress: String?,
        otherAddress: String?, avatarRes: Int
    ): Long {
        val values = ContentValues().apply {
            put(COL_NAME, name)
            put(COL_AFFILIATION, affiliation)
            put(COL_PHONE, phone)
            put(COL_EMAIL, email ?: "")
            put(COL_GENDER, gender)
            put(COL_HOME_ADDRESS, homeAddress)
            put(COL_WORK_ADDRESS, workAddress)
            put(COL_OTHER_ADDRESS, otherAddress)
            put(COL_AVATAR_RES, avatarRes)
        }
        val id = getWritableDatabase().use { it.insert(TABLE_CONTACTS, null, values) }
        return id
    }

    fun insertContact(
        name: String, affiliation: String, phone: String, gender: String?,
        homeAddress: String?, workAddress: String?, otherAddress: String?, avatarRes: Int
    ) = insertContact(name, affiliation, phone, "", gender, homeAddress, workAddress, otherAddress, avatarRes)

    fun getAllContacts(): List<contact> {
        val contacts = mutableListOf<contact>()
        getReadableDatabase().use { db ->
            db.query(TABLE_CONTACTS, null, "$COL_SYNC_STATE != 2", null, null, null, "$COL_NAME ASC").use { cursor ->
                while (cursor.moveToNext()) {
                    var avatar = cursor.getInt(cursor.getColumnIndexOrThrow(COL_AVATAR_RES))
                    if (avatar == 0) avatar = R.drawable.person1
                    contacts += contact(
                        cursor.getInt(cursor.getColumnIndexOrThrow(COL_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_NAME)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_AFFILIATION)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_PHONE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_EMAIL)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_HOME_ADDRESS)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_WORK_ADDRESS)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_OTHER_ADDRESS)),
                        avatar
                    )
                }
            }
        }
        return contacts
    }

    fun getAllPhoneNumbers() = getStringColumn(COL_PHONE)
    fun getAllEmails() = getStringColumn(COL_EMAIL)

    private fun getStringColumn(column: String): List<String> {
        val values = mutableListOf<String>()
        getReadableDatabase().use { db ->
            db.query(TABLE_CONTACTS, arrayOf(column), null, null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    cursor.getString(0)?.trim()?.takeIf { it.isNotEmpty() }?.let(values::add)
                }
            }
        }
        return values
    }

    fun updateAvatar(name: String, phone: String, avatarRes: Int): Int {
        val values = ContentValues().apply { put(COL_AVATAR_RES, avatarRes); put(COL_SYNC_STATE, 1) }
        val rows = getWritableDatabase().use {
            it.update(TABLE_CONTACTS, values, "$COL_NAME=? AND $COL_PHONE=?", arrayOf(name, phone))
        }
        return rows
    }

    fun updateContact(
        id: Int, name: String, affiliation: String?, phone: String?, email: String?,
        gender: String?, homeAddress: String?, workAddress: String?,
        otherAddress: String?, avatarRes: Int
    ): Int {
        val values = ContentValues().apply {
            put(COL_NAME, name)
            put(COL_AFFILIATION, affiliation ?: "")
            put(COL_PHONE, phone ?: "")
            put(COL_EMAIL, email ?: "")
            put(COL_GENDER, gender ?: "")
            put(COL_HOME_ADDRESS, homeAddress ?: "")
            put(COL_WORK_ADDRESS, workAddress ?: "")
            put(COL_OTHER_ADDRESS, otherAddress ?: "")
            put(COL_AVATAR_RES, avatarRes)
            put(COL_SYNC_STATE, 1)
        }
        val rows = getWritableDatabase().use { it.update(TABLE_CONTACTS, values, "$COL_ID=?", arrayOf(id.toString())) }
        return rows
    }

    fun getContactById(id: Int): Array<String>? {
        getReadableDatabase().use { db ->
            db.query(TABLE_CONTACTS, null, "$COL_ID=?", arrayOf(id.toString()), null, null, null).use { cursor ->
                if (cursor.moveToFirst()) {
                    return arrayOf(
                        cursor.getInt(cursor.getColumnIndexOrThrow(COL_ID)).toString(),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_NAME)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_AFFILIATION)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_PHONE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_EMAIL)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_GENDER)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_HOME_ADDRESS)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_WORK_ADDRESS)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_OTHER_ADDRESS)),
                        cursor.getInt(cursor.getColumnIndexOrThrow(COL_AVATAR_RES)).toString()
                    )
                }
            }
        }
        return null
    }

    fun deleteContact(name: String, phone: String): Int {
        val rows = getWritableDatabase().use {
            val values = ContentValues().apply { put(COL_SYNC_STATE, 2) }
            it.update(TABLE_CONTACTS, values, "$COL_NAME=? AND $COL_PHONE=?", arrayOf(name, phone))
        }
        return rows
    }

    /** Pull server contacts, replay local edits, and keep a phone-local cache for offline SOS. */
    fun syncWithServer() {
        val session = SessionManager.getInstance(appContext)
        val userId = session.getUserId()
        if (userId <= 0 || session.getSessionToken().isNullOrBlank()) return
        try {
            val api = RetrofitClient.contactService
            val initial = runBlocking {
                when (val result = NetworkHelper.executeApiCall { api.getContacts(userId) }) {
                    is NetworkHelper.ApiResult.Success -> result.data.data.orEmpty()
                    is NetworkHelper.ApiResult.Error -> null
                }
            } ?: return

            val pending = getWritableDatabase().use { db ->
                val rows = mutableListOf<LocalContact>()
                db.query(TABLE_CONTACTS, null, "$COL_SYNC_STATE != 0", null, null, null, null).use { cursor ->
                    while (cursor.moveToNext()) rows += cursor.toLocalContact()
                }
                rows
            }
            for (local in pending) {
                if (local.syncState == 2) {
                    val remoteId = local.serverId ?: initial.firstOrNull { it.phone == local.phone }?.id
                    val deleted = remoteId == null || runBlocking {
                        runCatching { val response = api.deleteContact(remoteId); response.isSuccessful || response.code() == 404 }.getOrDefault(false)
                    }
                    if (deleted) deleteLocal(local.id)
                    continue
                }
                val matching = initial.firstOrNull { it.phone == local.phone }
                val request = local.toRequest(userId)
                val response = runBlocking {
                    NetworkHelper.executeApiCall {
                        if (matching == null && local.serverId == null) api.addContact(request)
                        else api.updateContact(matching?.id ?: local.serverId!!, request)
                    }
                }
                if (response is NetworkHelper.ApiResult.Success && response.data.success) {
                    val serverId = response.data.data?.id ?: matching?.id ?: local.serverId
                    if (serverId != null) markSynced(local.id, serverId)
                }
            }

            val refreshed = runBlocking {
                when (val result = NetworkHelper.executeApiCall { api.getContacts(userId) }) {
                    is NetworkHelper.ApiResult.Success -> result.data.data.orEmpty()
                    is NetworkHelper.ApiResult.Error -> null
                }
            } ?: return
            val currentIds = refreshed.map { it.id }.toSet()
            getWritableDatabase().use { db ->
                db.beginTransaction()
                try {
                    refreshed.forEach { remote -> upsertRemote(db, remote) }
                    if (currentIds.isEmpty()) {
                        db.delete(TABLE_CONTACTS, "$COL_SERVER_ID IS NOT NULL AND $COL_SYNC_STATE=0", null)
                    } else {
                        val ids = currentIds.joinToString(",")
                        db.delete(TABLE_CONTACTS, "$COL_SERVER_ID IS NOT NULL AND $COL_SYNC_STATE=0 AND $COL_SERVER_ID NOT IN ($ids)", null)
                    }
                    db.setTransactionSuccessful()
                } finally { db.endTransaction() }
            }
        } catch (e: Exception) {
            Log.w("ContactDatabase", "Contact sync deferred: ${e.message}")
        }
    }

    private fun upsertRemote(db: SQLiteDatabase, remote: Contact) {
        val hasPendingEdit = db.query(TABLE_CONTACTS, arrayOf(COL_ID), "($COL_SERVER_ID=? OR $COL_PHONE=?) AND $COL_SYNC_STATE != 0",
            arrayOf(remote.id.toString(), remote.phone), null, null, null).use { it.moveToFirst() }
        if (hasPendingEdit) return
        val existing = db.query(TABLE_CONTACTS, arrayOf(COL_ID), "$COL_SERVER_ID=? OR ($COL_PHONE=? AND $COL_SYNC_STATE=0)",
            arrayOf(remote.id.toString(), remote.phone), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        }
        val values = ContentValues().apply {
            put(COL_NAME, remote.name); put(COL_AFFILIATION, remote.affiliation ?: "")
            put(COL_PHONE, remote.phone); put(COL_EMAIL, remote.email ?: "")
            put(COL_GENDER, remote.gender ?: ""); put(COL_HOME_ADDRESS, remote.homeAddress ?: "")
            put(COL_WORK_ADDRESS, remote.workAddress ?: ""); put(COL_OTHER_ADDRESS, remote.otherAddress ?: "")
            put(COL_AVATAR_RES, remote.avatarRes ?: R.drawable.person1)
            put(COL_SERVER_ID, remote.id); put(COL_SYNC_STATE, 0)
        }
        if (existing == null) db.insert(TABLE_CONTACTS, null, values)
        else db.update(TABLE_CONTACTS, values, "$COL_ID=?", arrayOf(existing.toString()))
    }

    private fun android.database.Cursor.toLocalContact(): LocalContact {
        val serverIndex = getColumnIndexOrThrow(COL_SERVER_ID)
        return LocalContact(
            getLong(getColumnIndexOrThrow(COL_ID)), if (isNull(serverIndex)) null else getInt(serverIndex),
            getString(getColumnIndexOrThrow(COL_NAME)), getString(getColumnIndexOrThrow(COL_AFFILIATION)).orEmpty(),
            getString(getColumnIndexOrThrow(COL_PHONE)), getString(getColumnIndexOrThrow(COL_EMAIL)).orEmpty(),
            getString(getColumnIndexOrThrow(COL_GENDER)), getString(getColumnIndexOrThrow(COL_HOME_ADDRESS)),
            getString(getColumnIndexOrThrow(COL_WORK_ADDRESS)), getString(getColumnIndexOrThrow(COL_OTHER_ADDRESS)),
            getInt(getColumnIndexOrThrow(COL_AVATAR_RES)), getInt(getColumnIndexOrThrow(COL_SYNC_STATE))
        )
    }

    private fun LocalContact.toRequest(userId: Int) = ContactRequest(
        userId, name, affiliation, phone, email, gender, homeAddress, workAddress, otherAddress, avatarRes
    )

    private fun markSynced(localId: Long, serverId: Int) {
        val values = ContentValues().apply { put(COL_SERVER_ID, serverId); put(COL_SYNC_STATE, 0) }
        getWritableDatabase().use { it.update(TABLE_CONTACTS, values, "$COL_ID=?", arrayOf(localId.toString())) }
    }

    private fun deleteLocal(localId: Long) {
        getWritableDatabase().use { it.delete(TABLE_CONTACTS, "$COL_ID=?", arrayOf(localId.toString())) }
    }

    private data class LocalContact(
        val id: Long, val serverId: Int?, val name: String, val affiliation: String, val phone: String,
        val email: String, val gender: String?, val homeAddress: String?, val workAddress: String?,
        val otherAddress: String?, val avatarRes: Int, val syncState: Int
    )

    fun getContactCount(): Int =
        getReadableDatabase().use { db ->
            db.rawQuery("SELECT COUNT(*) FROM $TABLE_CONTACTS", null).use {
                if (it.moveToFirst()) it.getInt(0) else 0
            }
        }

    companion object {
        private const val DATABASE_NAME = "pulsecheck_contacts.db"
        private const val DATABASE_VERSION = 3
        const val TABLE_CONTACTS = "contacts"
        const val COL_ID = "_id"
        const val COL_NAME = "name"
        const val COL_AFFILIATION = "affiliation"
        const val COL_PHONE = "phone"
        const val COL_EMAIL = "email"
        const val COL_GENDER = "gender"
        const val COL_HOME_ADDRESS = "home_address"
        const val COL_WORK_ADDRESS = "work_address"
        const val COL_OTHER_ADDRESS = "other_address"
        const val COL_AVATAR_RES = "avatar_res"
        private const val COL_SERVER_ID = "server_id"
        private const val COL_SYNC_STATE = "sync_state"
        private val CREATE_TABLE = "CREATE TABLE $TABLE_CONTACTS (" +
            "$COL_ID INTEGER PRIMARY KEY AUTOINCREMENT, $COL_NAME TEXT NOT NULL, " +
            "$COL_AFFILIATION TEXT, $COL_PHONE TEXT NOT NULL, $COL_EMAIL TEXT DEFAULT '', " +
            "$COL_GENDER TEXT, $COL_HOME_ADDRESS TEXT, $COL_WORK_ADDRESS TEXT, " +
            "$COL_OTHER_ADDRESS TEXT, $COL_AVATAR_RES INTEGER, $COL_SERVER_ID INTEGER, " +
            "$COL_SYNC_STATE INTEGER NOT NULL DEFAULT 1);"
    }
}


