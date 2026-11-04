package com.example.pulsecheck

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.example.pulsecheck.api.client.NetworkHelper
import com.example.pulsecheck.api.client.RetrofitClient
import com.example.pulsecheck.api.client.SessionManager
import com.example.pulsecheck.api.models.LoginRequest
import com.example.pulsecheck.api.models.RegisterRequest
import com.example.pulsecheck.api.models.UpdateProfileRequest
import kotlinx.coroutines.runBlocking
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

class UserDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
    
    private val context: Context = context.applicationContext
    private val sessionManager = SessionManager.getInstance(context)
    
    override fun onCreate(db: SQLiteDatabase) = db.execSQL(CREATE_TABLE)

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_GENDER TEXT DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_PERM_ADDRESS TEXT DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_WORK_ADDRESS TEXT DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_OTHER_ADDRESSES TEXT DEFAULT ''")
        }
        if (oldVersion < 3) db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_EMAIL TEXT DEFAULT ''")
    }

    /**
     * Register user via API with local fallback
     */
    fun registerUser(fullName: String, phone: String, email: String, password: String): Boolean {
        // Check network availability
        if (!NetworkHelper.isNetworkAvailable(context)) {
            Log.w(TAG, "No network - using local registration")
            return registerUserLocal(fullName, phone, email, password)
        }
        
        return try {
            runBlocking {
                val request = RegisterRequest(fullName, phone, email, password)
                val result = NetworkHelper.executeApiCall {
                    RetrofitClient.userService.register(request)
                }
                
                when (result) {
                    is NetworkHelper.ApiResult.Success -> {
                        val response = result.data
                        if (response.success && response.data != null) {
                            val loginData = response.data
                            // Save session
                            sessionManager.saveSession(
                                loginData.sessionToken,
                                loginData.user.id,
                                loginData.user.fullName,
                                loginData.user.phone,
                                loginData.user.email
                            )
                            // Cache locally
                            registerUserLocal(fullName, phone, email, password)
                            Log.d(TAG, "User registered successfully via API")
                            true
                        } else {
                            Log.w(TAG, "API registration failed: ${response.error}")
                            false
                        }
                    }
                    is NetworkHelper.ApiResult.Error -> {
                        Log.e(TAG, "API registration error: ${result.message}")
                        // Fallback to local registration
                        registerUserLocal(fullName, phone, email, password)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Registration exception", e)
            registerUserLocal(fullName, phone, email, password)
        }
    }

    /**
     * Login user via API with local fallback
     */
    fun loginUser(phone: String, password: String): String? {
        // Check network availability
        if (!NetworkHelper.isNetworkAvailable(context)) {
            Log.w(TAG, "No network - using local login")
            return loginUserLocal(phone, password)
        }
        
        return try {
            runBlocking {
                val request = LoginRequest(phone, password)
                val result = NetworkHelper.executeApiCall {
                    RetrofitClient.userService.login(request)
                }
                
                when (result) {
                    is NetworkHelper.ApiResult.Success -> {
                        val response = result.data
                        if (response.success && response.data != null) {
                            val loginData = response.data
                            // Save session
                            sessionManager.saveSession(
                                loginData.sessionToken,
                                loginData.user.id,
                                loginData.user.fullName,
                                loginData.user.phone,
                                loginData.user.email
                            )
                            Log.d(TAG, "User logged in successfully via API")
                            loginData.user.fullName
                        } else {
                            Log.w(TAG, "API login failed: ${response.error}")
                            // Fallback to local
                            loginUserLocal(phone, password)
                        }
                    }
                    is NetworkHelper.ApiResult.Error -> {
                        Log.e(TAG, "API login error: ${result.message}")
                        // Fallback to local
                        loginUserLocal(phone, password)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Login exception", e)
            loginUserLocal(phone, password)
        }
    }
    
    /**
     * Local registration (offline fallback)
     */
    private fun registerUserLocal(fullName: String, phone: String, email: String, password: String): Boolean {
        if (phoneExists(phone)) return false
        val salt = generateSalt()
        val values = ContentValues().apply {
            put(COL_FULL_NAME, fullName)
            put(COL_PHONE, phone)
            put(COL_EMAIL, email)
            put(COL_PASSWORD_HASH, hashPassword(password, salt))
            put(COL_SALT, salt)
        }
        return getWritableDatabase().use { it.insert(TABLE_USERS, null, values) != -1L }
    }

    /**
     * Local login (offline fallback)
     */
    private fun loginUserLocal(phone: String, password: String): String? {
        getReadableDatabase().use { db ->
            db.query(TABLE_USERS, arrayOf(COL_FULL_NAME, COL_PASSWORD_HASH, COL_SALT),
                "$COL_PHONE=?", arrayOf(phone), null, null, null).use { cursor ->
                if (cursor.moveToFirst()) {
                    val stored = cursor.getString(cursor.getColumnIndexOrThrow(COL_PASSWORD_HASH))
                    val salt = cursor.getString(cursor.getColumnIndexOrThrow(COL_SALT))
                    return cursor.getString(cursor.getColumnIndexOrThrow(COL_FULL_NAME))
                        .takeIf { hashPassword(password, salt) == stored }
                }
            }
        }
        return null
    }

    /**
     * Update user profile via API with local fallback
     */
    fun updateProfile(
        phone: String, displayName: String?, email: String?, gender: String?,
        permAddress: String?, workAddress: String?, otherAddresses: String?
    ): Boolean {
        val userId = sessionManager.getUserId()
        
        // Check network availability
        if (!NetworkHelper.isNetworkAvailable(context) || userId == -1) {
            Log.w(TAG, "No network or no session - using local update")
            return updateProfileLocal(phone, displayName, email, gender, permAddress, workAddress, otherAddresses)
        }
        
        return try {
            runBlocking {
                val request = UpdateProfileRequest(displayName, email, gender, permAddress, workAddress, otherAddresses)
                val result = NetworkHelper.executeApiCall {
                    RetrofitClient.userService.updateProfile(userId, request)
                }
                
                when (result) {
                    is NetworkHelper.ApiResult.Success -> {
                        val response = result.data
                        if (response.success && response.data != null) {
                            val user = response.data
                            // Update session
                            sessionManager.updateProfile(user.fullName, user.email)
                            // Update local cache
                            updateProfileLocal(phone, displayName, email, gender, permAddress, workAddress, otherAddresses)
                            Log.d(TAG, "Profile updated successfully via API")
                            true
                        } else {
                            Log.w(TAG, "API profile update failed: ${response.error}")
                            updateProfileLocal(phone, displayName, email, gender, permAddress, workAddress, otherAddresses)
                        }
                    }
                    is NetworkHelper.ApiResult.Error -> {
                        Log.e(TAG, "API profile update error: ${result.message}")
                        updateProfileLocal(phone, displayName, email, gender, permAddress, workAddress, otherAddresses)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Profile update exception", e)
            updateProfileLocal(phone, displayName, email, gender, permAddress, workAddress, otherAddresses)
        }
    }

    /**
     * Get user profile (uses local cache)
     */
    fun getProfile(phone: String): Array<String> {
        val result = arrayOf("", "", "", "", "", "")
        getReadableDatabase().use { db ->
            db.query(TABLE_USERS, arrayOf(COL_FULL_NAME, COL_EMAIL, COL_GENDER, COL_PERM_ADDRESS, COL_WORK_ADDRESS, COL_OTHER_ADDRESSES),
                "$COL_PHONE=?", arrayOf(phone), null, null, null).use { cursor ->
                if (cursor.moveToFirst()) for (i in result.indices) result[i] = cursor.getString(i) ?: ""
            }
        }
        return result
    }

    fun phoneExists(phone: String): Boolean =
        getReadableDatabase().use { db ->
            db.query(TABLE_USERS, arrayOf(COL_ID), "$COL_PHONE=?", arrayOf(phone), null, null, null).use {
                it.count > 0
            }
        }

    fun updateDisplayName(phone: String, newName: String): Boolean {
        val values = ContentValues().apply { put(COL_FULL_NAME, newName) }
        return getWritableDatabase().use { it.update(TABLE_USERS, values, "$COL_PHONE=?", arrayOf(phone)) > 0 }
    }

    private fun updateProfileLocal(
        phone: String, displayName: String?, email: String?, gender: String?,
        permAddress: String?, workAddress: String?, otherAddresses: String?
    ): Boolean {
        val values = ContentValues().apply {
            put(COL_FULL_NAME, displayName ?: "")
            put(COL_EMAIL, email ?: "")
            put(COL_GENDER, gender ?: "")
            put(COL_PERM_ADDRESS, permAddress ?: "")
            put(COL_WORK_ADDRESS, workAddress ?: "")
            put(COL_OTHER_ADDRESSES, otherAddresses ?: "")
        }
        return getWritableDatabase().use { it.update(TABLE_USERS, values, "$COL_PHONE=?", arrayOf(phone)) > 0 }
    }

    fun getFullName(phone: String): String =
        getReadableDatabase().use { db ->
            db.query(TABLE_USERS, arrayOf(COL_FULL_NAME), "$COL_PHONE=?", arrayOf(phone), null, null, null).use {
                if (it.moveToFirst()) it.getString(0) else "User"
            }
        }

    fun resetPassword(phone: String, newPassword: String): Boolean {
        val salt = generateSalt()
        val values = ContentValues().apply {
            put(COL_PASSWORD_HASH, hashPassword(newPassword, salt))
            put(COL_SALT, salt)
        }
        return getWritableDatabase().use { it.update(TABLE_USERS, values, "$COL_PHONE=?", arrayOf(phone)) > 0 }
    }

    private fun generateSalt(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
    private fun hashPassword(password: String, salt: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + password).toByteArray(StandardCharsets.UTF_8)).toHex()
    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    companion object {
        private const val TAG = "UserDatabaseHelper"
        private const val DATABASE_NAME = "pulsecheck_users.db"
        private const val DATABASE_VERSION = 3
        const val TABLE_USERS = "users"
        const val COL_ID = "_id"
        const val COL_FULL_NAME = "full_name"
        const val COL_PHONE = "phone"
        const val COL_EMAIL = "email"
        const val COL_PASSWORD_HASH = "password_hash"
        const val COL_SALT = "salt"
        const val COL_GENDER = "gender"
        const val COL_PERM_ADDRESS = "permanent_address"
        const val COL_WORK_ADDRESS = "work_address"
        const val COL_OTHER_ADDRESSES = "other_addresses"
        private val CREATE_TABLE = "CREATE TABLE $TABLE_USERS (" +
            "$COL_ID INTEGER PRIMARY KEY AUTOINCREMENT, $COL_FULL_NAME TEXT NOT NULL, " +
            "$COL_PHONE TEXT NOT NULL UNIQUE, $COL_EMAIL TEXT DEFAULT '', " +
            "$COL_PASSWORD_HASH TEXT NOT NULL, $COL_SALT TEXT NOT NULL, $COL_GENDER TEXT DEFAULT '', " +
            "$COL_PERM_ADDRESS TEXT DEFAULT '', $COL_WORK_ADDRESS TEXT DEFAULT '', " +
            "$COL_OTHER_ADDRESSES TEXT DEFAULT '');"
    }
}
