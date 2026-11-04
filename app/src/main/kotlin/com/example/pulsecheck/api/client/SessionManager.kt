package com.example.pulsecheck.api.client

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Thread-safe session manager using encrypted SharedPreferences
 * Stores session token, user ID, and basic user info
 */
class SessionManager private constructor(context: Context) {
    
    private val prefs: SharedPreferences
    
    init {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        
        prefs = try {
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            // Fallback to regular SharedPreferences if encryption fails
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }
    
    /**
     * Save complete session information after login
     */
    @Synchronized
    fun saveSession(
        sessionToken: String,
        userId: Int,
        fullName: String,
        phone: String,
        email: String? = null
    ) {
        prefs.edit().apply {
            putString(KEY_SESSION_TOKEN, sessionToken)
            putInt(KEY_USER_ID, userId)
            putString(KEY_FULL_NAME, fullName)
            putString(KEY_PHONE, phone)
            putString(KEY_EMAIL, email)
            apply()
        }
    }
    
    /**
     * Get session token for API authentication
     */
    @Synchronized
    fun getSessionToken(): String? {
        return prefs.getString(KEY_SESSION_TOKEN, null)
    }
    
    /**
     * Get current user ID
     */
    @Synchronized
    fun getUserId(): Int {
        return prefs.getInt(KEY_USER_ID, -1)
    }
    
    /**
     * Get user's full name
     */
    @Synchronized
    fun getFullName(): String? {
        return prefs.getString(KEY_FULL_NAME, null)
    }
    
    /**
     * Get user's phone number
     */
    @Synchronized
    fun getPhone(): String? {
        return prefs.getString(KEY_PHONE, null)
    }
    
    /**
     * Get user's email
     */
    @Synchronized
    fun getEmail(): String? {
        return prefs.getString(KEY_EMAIL, null)
    }
    
    /**
     * Check if user is logged in
     */
    @Synchronized
    fun isLoggedIn(): Boolean {
        return !getSessionToken().isNullOrEmpty() && getUserId() != -1
    }
    
    /**
     * Update user profile information
     */
    @Synchronized
    fun updateProfile(fullName: String?, email: String?) {
        prefs.edit().apply {
            fullName?.let { putString(KEY_FULL_NAME, it) }
            email?.let { putString(KEY_EMAIL, it) }
            apply()
        }
    }
    
    /**
     * Clear all session data (logout)
     */
    @Synchronized
    fun clearSession() {
        prefs.edit().clear().apply()
    }
    
    companion object {
        private const val PREFS_NAME = "pulsecheck_session"
        private const val KEY_SESSION_TOKEN = "session_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_FULL_NAME = "full_name"
        private const val KEY_PHONE = "phone"
        private const val KEY_EMAIL = "email"
        
        @Volatile
        private var instance: SessionManager? = null
        
        fun getInstance(context: Context): SessionManager {
            return instance ?: synchronized(this) {
                instance ?: SessionManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
