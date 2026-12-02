package com.example.pulsecheck

import android.content.Context
import android.content.SharedPreferences

/**
 * Main application settings manager for PulseCheck
 * 
 * OWNERSHIP BOUNDARIES:
 * - This SessionManager owns: app settings (dark mode, countdown seconds, video preferences),
 *   SOS state (active/inactive), path tracking data, onboarding/tutorial flags, user avatar
 * - API SessionManager (com.example.pulsecheck.api.client.SessionManager) owns: 
 *   authentication tokens, encrypted session storage, user profile from server (name, phone, email)
 * 
 * DELEGATION PATTERN:
 * This class delegates authentication state (isLoggedIn) and user profile data (name, phone, email)
 * to the API SessionManager with local fallbacks for offline scenarios. When both SessionManagers
 * have data, API SessionManager takes precedence as the source of truth for server-synced data.
 * 
 * CLEARING SESSIONS:
 * Always call clearSession() on this class, which cascades to API SessionManager.
 * Never clear only one SessionManager, as this creates inconsistent state.
 */
class SessionManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val editor = prefs.edit()
    
    // Use the API SessionManager for authentication
    private val apiSessionManager = com.example.pulsecheck.api.client.SessionManager.getInstance(context)

    fun setLoggedIn(loggedIn: Boolean) = editor.putBoolean(KEY_LOGGED_IN, loggedIn).apply()
    fun isLoggedIn() = prefs.getBoolean(KEY_LOGGED_IN, false) || apiSessionManager.isLoggedIn()
    fun setDarkMode(enabled: Boolean) = editor.putBoolean(KEY_DARK_MODE, enabled).apply()
    fun isDarkMode() = prefs.getBoolean(KEY_DARK_MODE, false)
    
    fun saveUserName(name: String) = editor.putString(KEY_USER_NAME, name).apply()
    fun getUserName() = prefs.getString(KEY_USER_NAME, null) ?: apiSessionManager.getFullName() ?: "User"
    
    fun saveUserPhone(phone: String) = editor.putString(KEY_USER_PHONE, phone).apply()
    fun getUserPhone() = prefs.getString(KEY_USER_PHONE, null) ?: apiSessionManager.getPhone() ?: ""
    
    fun saveUserEmail(email: String) = editor.putString(KEY_USER_EMAIL, email).apply()
    fun getUserEmail() = prefs.getString(KEY_USER_EMAIL, null) ?: apiSessionManager.getEmail() ?: ""
    
    fun getUserId(): Int = apiSessionManager.getUserId()

    fun setCountdownSeconds(seconds: Int) =
        editor.putInt(KEY_COUNTDOWN_SECONDS, seconds.coerceIn(3, 10)).apply()

    fun getCountdownSeconds() = prefs.getInt(KEY_COUNTDOWN_SECONDS, 3)
    fun setOnboardingDone(done: Boolean) = editor.putBoolean(KEY_ONBOARDING_DONE, done).apply()
    fun isOnboardingDone() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
    fun setTutorialSeen(seen: Boolean) = editor.putBoolean(KEY_TUTORIAL_SEEN, seen).apply()
    fun isTutorialSeen() = prefs.getBoolean(KEY_TUTORIAL_SEEN, false)
    fun saveUserAvatar(drawableRes: Int) = editor.putInt(KEY_USER_AVATAR, drawableRes).apply()
    fun getUserAvatar() = prefs.getInt(KEY_USER_AVATAR, R.drawable.profile)
    fun setBiometricEnabled(enabled: Boolean) = editor.putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
    fun isBiometricEnabled() = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)

    fun clearSession() {
        editor.remove(KEY_LOGGED_IN).remove(KEY_USER_NAME).apply()
        apiSessionManager.clearSession()
    }

    fun setSosActive(active: Boolean) {
        editor.putBoolean(KEY_SOS_ACTIVE, active)
        if (active) editor.putLong(KEY_SOS_START_TIME, System.currentTimeMillis())
        else editor.remove(KEY_SOS_START_TIME)
        editor.apply()
    }

    fun isSosActive() = prefs.getBoolean(KEY_SOS_ACTIVE, false)
    fun getSosStartTime() = prefs.getLong(KEY_SOS_START_TIME, 0)

    fun savePathData(distance: Double, duration: Long, points: Int) {
        editor.putFloat(KEY_PATH_DISTANCE, distance.toFloat())
            .putLong(KEY_PATH_DURATION, duration)
            .putInt(KEY_PATH_POINTS, points)
            .apply()
    }

    fun getPathDistance() = prefs.getFloat(KEY_PATH_DISTANCE, 0f).toDouble()
    fun getPathDuration() = prefs.getLong(KEY_PATH_DURATION, 0)
    fun getPathPoints() = prefs.getInt(KEY_PATH_POINTS, 0)
    fun clearPathData() {
        editor.remove(KEY_PATH_DISTANCE).remove(KEY_PATH_DURATION).remove(KEY_PATH_POINTS).apply()
    }

    // ── Video Compilation Settings ──────────────────────────────────────────
    
    /**
     * Enable/disable automatic video compilation after SOS
     * Default: true
     * ENFORCED: Checked in HomeViewModel.onRecordingStopped() before triggering compilation
     */
    fun setAutoCompilationEnabled(enabled: Boolean) = 
        editor.putBoolean(KEY_AUTO_COMPILATION, enabled).apply()
    
    fun isAutoCompilationEnabled() = 
        prefs.getBoolean(KEY_AUTO_COMPILATION, true)
    
    /**
     * Enable/disable automatic cloud upload of compilations and segments
     * Default: true
     * ENFORCED: Checked before scheduling WorkManager uploads in:
     *   - HomeViewModel.uploadCompilationToCloud() for compilation uploads
     *   - RecordVideoActivity.uploadToGallery() for segment uploads  
     *   - HomeViewModel.saveSegmentToGallery() for direct segment uploads
     */
    fun setAutoUploadEnabled(enabled: Boolean) = 
        editor.putBoolean(KEY_AUTO_UPLOAD, enabled).apply()
    
    fun isAutoUploadEnabled() = 
        prefs.getBoolean(KEY_AUTO_UPLOAD, true)
    
    /**
     * Enable/disable automatic sending compilations to contacts
     * Default: true
     * NOT ENFORCED: Setting exists for future feature. Currently all compilations
     * are saved locally; contact sharing is manual via SharedGalleryActivity.
     * TODO: Implement auto-send logic when server-side sharing API is ready.
     */
    fun setAutoSendEnabled(enabled: Boolean) = 
        editor.putBoolean(KEY_AUTO_SEND, enabled).apply()
    
    fun isAutoSendEnabled() = 
        prefs.getBoolean(KEY_AUTO_SEND, true)
    
    /**
     * Upload on WiFi only (don't use mobile data)
     * Default: false (upload on any network)
     * ENFORCED: Passed to VideoUploadScheduler.scheduleUpload() to set WorkManager
     * network constraints (NetworkType.UNMETERED vs NetworkType.CONNECTED)
     */
    fun setWifiOnlyUpload(enabled: Boolean) = 
        editor.putBoolean(KEY_WIFI_ONLY, enabled).apply()
    
    fun isWifiOnlyUpload() = 
        prefs.getBoolean(KEY_WIFI_ONLY, false)
    
    /**
     * Keep individual 5-second clips after compilation
     * Default: true (keep both)
     * NOT ENFORCED: Setting exists for future storage management feature.
     * Currently all segments are preserved after compilation for debugging.
     * TODO: Implement cleanup logic in VideoCompilationService when storage optimization is needed.
     */
    fun setKeepIndividualClips(enabled: Boolean) = 
        editor.putBoolean(KEY_KEEP_CLIPS, enabled).apply()
    
    fun shouldKeepIndividualClips() = 
        prefs.getBoolean(KEY_KEEP_CLIPS, true)

    companion object {
        private const val PREF_NAME = "PulseCheckPrefs"
        private const val KEY_LOGGED_IN = "logged_in"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_PHONE = "user_phone"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_COUNTDOWN_SECONDS = "countdown_seconds"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_TUTORIAL_SEEN = "tutorial_seen"
        private const val KEY_USER_AVATAR = "user_avatar_res"
        private const val KEY_SOS_ACTIVE = "sos_active"
        private const val KEY_SOS_START_TIME = "sos_start_time"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_PATH_DISTANCE = "path_distance"
        private const val KEY_PATH_DURATION = "path_duration"
        private const val KEY_PATH_POINTS = "path_points"
        
        // Video compilation settings
        private const val KEY_AUTO_COMPILATION = "auto_compilation_enabled"
        private const val KEY_AUTO_UPLOAD = "auto_upload_enabled"
        private const val KEY_AUTO_SEND = "auto_send_enabled"
        private const val KEY_WIFI_ONLY = "wifi_only_upload"
        private const val KEY_KEEP_CLIPS = "keep_individual_clips"
    }
}
