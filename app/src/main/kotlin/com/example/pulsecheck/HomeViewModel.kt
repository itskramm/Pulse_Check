package com.example.pulsecheck

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.telephony.PhoneStateListener
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.example.pulsecheck.api.client.NetworkHelper
import com.example.pulsecheck.api.client.RetrofitClient
import com.example.pulsecheck.api.models.AlertRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HomeUiState(
    val sosStatus: String = "",
    val sosStatusColor: Int = R.color.text_primary,
    val contactCount: Int = 0,
    val isRecording: Boolean = false,
    val isCounting: Boolean = false,
    val switchArmed: Boolean = false,
    val userName: String = "User",
    val userAvatar: Int = R.drawable.profile,
    val contactsPreview: List<contact> = emptyList(),
    val lastKnownLocation: Location? = null
)

/**
 * Tracks call completion state for sequential calling.
 */
private data class CallCompletionTracker(
    var isComplete: Boolean = false,
    var wasConnected: Boolean = false
)

class HomeViewModel(
    application: Application,
    private val sessionManager: SessionManager,
    private val dbHelper: ContactDatabaseHelper,
    private val historyDb: AlertHistoryDatabaseHelper
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(application)
    
    private var locationCallback: LocationCallback? = null
    private var countdownTimer: CountDownTimer? = null
    var currentSosAlertId: String = ""
        private set
    @Volatile private var serverSosAlertId: Int? = null
    private var locationPushJob: Job? = null
    private var callJob: Job? = null
    
    // Call handler resource management (BLOCKER 2 fix)
    private var currentCallHandler: SosCallHandler? = null
    private var currentPhoneStateListener: PhoneStateListener? = null
    private var currentTelephonyManager: TelephonyManager? = null
    
    // Call state filtering flag (BLOCKER 3 fix)
    private var expectingCallConnection = false
    private var expectingCallTimestamp = 0L

    init {
        startLocationUpdates()
        refreshProfile()
        refreshContactCount()
        refreshContactsPreview()
        viewModelScope.launch(Dispatchers.IO) {
            dbHelper.syncWithServer()
            withContext(Dispatchers.Main) {
                refreshContactCount()
                refreshContactsPreview()
            }
        }
    }

    fun refreshProfile() {
        _uiState.update { it.copy(
            userName = sessionManager.getUserName(),
            userAvatar = sessionManager.getUserAvatar()
        )}
    }

    fun refreshContactCount() {
        val count = dbHelper.getContactCount()
        val label = if (count == 1) "person" else "people"
        _uiState.update { it.copy(
            contactCount = count,
            sosStatus = "Your SOS will be sent to $count $label"
        )}
    }

    fun refreshContactsPreview() {
        val contacts = dbHelper.getAllContacts()
        _uiState.update { it.copy(contactsPreview = contacts) }
    }

    private fun startLocationUpdates() {
        val context = getApplication<Application>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val request = LocationRequest.create().apply {
            priority = LocationRequest.PRIORITY_HIGH_ACCURACY
            interval = 180_000L  // 3 minutes (as per lead dev requirement)
            fastestInterval = 120_000L  // 2 minutes
        }
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                _uiState.update { it.copy(lastKnownLocation = result.lastLocation) }
            }
        }
        fusedLocationClient.requestLocationUpdates(
            request,
            locationCallback!!,
            android.os.Looper.getMainLooper()
        )
    }

    fun onSosButtonPressed() {
        _uiState.update { it.copy(switchArmed = true, isRecording = true) }
        cancelCountdown()
        currentSosAlertId = "SOS_${System.currentTimeMillis()}"
        serverSosAlertId = null
    }

    fun onSosButtonReleased() {
        if (_uiState.value.switchArmed) {
            _uiState.update { it.copy(switchArmed = false, isRecording = false) }
            if (!_uiState.value.isCounting) startDeadMansCountdown()
        }
    }

    fun onSosButtonCancelled() {
        _uiState.update { it.copy(switchArmed = false, isRecording = false) }
    }

    fun startDeadMansCountdown() {
        val seconds = sessionManager.getCountdownSeconds()
        _uiState.update { it.copy(isCounting = true) }

        countdownTimer = object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val remaining = (millisUntilFinished + 999L) / 1000L
                _uiState.update { it.copy(
                    sosStatus = "SOS in ${remaining}s - Tap Cancel SOS to stop!",
                    sosStatusColor = R.color.pulse_alert
                )}
            }

            override fun onFinish() {
                _uiState.update { it.copy(isCounting = false) }
                triggerSOS("Dead Man's Switch released")
            }
        }.start()
    }

    fun cancelCountdown() {
        countdownTimer?.cancel()
        countdownTimer = null
        currentSosAlertId = ""
        serverSosAlertId = null
        locationPushJob?.cancel()
        locationPushJob = null
        callJob?.cancel()
        callJob = null
        
        // Cleanup call handler resources (BLOCKER 2 fix)
        cleanupCallResources()
        
        sessionManager.setSosActive(false)
        _uiState.update { it.copy(
            isCounting = false,
            sosStatusColor = R.color.text_primary
        )}
        refreshContactCount()
    }
    
    /**
     * Cleanup call handler and phone state listener resources.
     * Prevents memory leaks and resource exhaustion.
     */
    private fun cleanupCallResources() {
        currentPhoneStateListener?.let { listener ->
            currentTelephonyManager?.listen(listener, PhoneStateListener.LISTEN_NONE)
            Log.d("SOS_CALL", "Phone state listener unregistered")
        }
        currentPhoneStateListener = null
        currentTelephonyManager = null
        
        currentCallHandler?.shutdown()
        currentCallHandler = null
        
        expectingCallConnection = false
        expectingCallTimestamp = 0L
    }

    private fun triggerSOS(reason: String) {
        dispatchSOS(reason)
    }

    /**
     * Initiates an automated call to a contact and plays emergency message when connected.
     * 
     * IMPORTANT LIMITATIONS (BLOCKER 4):
     * - Calls CANNOT be terminated programmatically by the app (Android API restriction)
     * - User must manually hang up each call
     * - If user is incapacitated, calls will remain active, blocking the phone line
     * - Sequential calling requires previous call to end before next call can connect
     * 
     * @param completionTracker Tracks when call completes for sequential calling (BLOCKER 5 fix)
     */
    private suspend fun initiateAutomatedCall(
        context: Context,
        contact: contact,
        userName: String,
        locationText: String,
        completionTracker: CallCompletionTracker
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w("SOS_CALL", "CALL_PHONE permission not granted")
            completionTracker.isComplete = true
            return
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w("SOS_CALL", "READ_PHONE_STATE permission not granted")
            completionTracker.isComplete = true
            return
        }

        val phoneNumber = formatPhoneNumber(contact.getNumber())
        Log.d("SOS_CALL", "Initiating call to ${contact.getName()} at $phoneNumber")

        // Cleanup previous call resources before starting new call (BLOCKER 2 fix)
        cleanupCallResources()

        try {
            // Create new SOS call handler
            val callHandler = SosCallHandler(context, userName, locationText)
            currentCallHandler = callHandler
            
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            currentTelephonyManager = telephonyManager
            
            // Set expectingCallConnection flag to filter call state events (BLOCKER 3 fix)
            expectingCallConnection = true
            expectingCallTimestamp = System.currentTimeMillis()
            
            // Set up phone state listener
            val phoneStateListener = object : PhoneStateListener() {
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    // Filter: only process if we're expecting a connection and within timeout (BLOCKER 3 fix)
                    val isExpected = expectingCallConnection && 
                                   (System.currentTimeMillis() - expectingCallTimestamp) < 10000
                    
                    when (state) {
                        TelephonyManager.CALL_STATE_IDLE -> {
                            Log.d("SOS_CALL", "Call state IDLE")
                            // Only mark complete if we had connected (BLOCKER 5 fix)
                            if (completionTracker.wasConnected) {
                                Log.d("SOS_CALL", "Call ended after connection")
                                completionTracker.isComplete = true
                                
                                // Cleanup after brief delay (BLOCKER 1 fix)
                                Handler(Looper.getMainLooper()).postDelayed({
                                    telephonyManager.listen(this, PhoneStateListener.LISTEN_NONE)
                                    callHandler.shutdown()
                                    expectingCallConnection = false
                                    Log.d("SOS_CALL", "Resources cleaned up after call ended")
                                }, 1000)
                            }
                        }
                        TelephonyManager.CALL_STATE_RINGING -> {
                            if (isExpected) {
                                Log.d("SOS_CALL", "Call ringing...")
                            }
                        }
                        TelephonyManager.CALL_STATE_OFFHOOK -> {
                            // Only play message if this is our expected SOS call (BLOCKER 3 fix)
                            if (isExpected) {
                                Log.d("SOS_CALL", "Call connected - playing emergency message")
                                expectingCallConnection = false // Clear flag immediately
                                completionTracker.wasConnected = true
                                
                                // Play voice message with retry logic (BLOCKER 6 fix)
                                Handler(Looper.getMainLooper()).postDelayed({
                                    callHandler.playEmergencyMessage(retriesRemaining = 5)
                                }, 2000) // Wait 2 seconds for call to stabilize
                                
                                // Shutdown handler after 30 seconds (call remains active - BLOCKER 4)
                                Handler(Looper.getMainLooper()).postDelayed({
                                    callHandler.shutdown()
                                    Log.d("SOS_CALL", "Call handler shutdown (call still active - user must hang up)")
                                }, 30000)
                            } else {
                                Log.d("SOS_CALL", "Call state OFFHOOK but not expected SOS call - ignoring")
                            }
                        }
                    }
                }
            }
            
            currentPhoneStateListener = phoneStateListener

            // Register listener (BLOCKER 1 fix: will be unregistered in all paths)
            telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
            
            // Safety timeout to unregister listener if call never connects (BLOCKER 1 fix)
            Handler(Looper.getMainLooper()).postDelayed({
                if (!completionTracker.isComplete && !completionTracker.wasConnected) {
                    Log.d("SOS_CALL", "Call timeout - no connection established")
                    telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
                    callHandler.shutdown()
                    expectingCallConnection = false
                    completionTracker.isComplete = true
                }
            }, 60000) // 60 second timeout

            // Place the call
            val callIntent = Intent(Intent.ACTION_CALL).apply {
                data = Uri.parse("tel:$phoneNumber")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(callIntent)
            
            Log.d("SOS_CALL", "Call initiated to ${contact.getName()}")
            
        } catch (e: SecurityException) {
            Log.e("SOS_CALL", "Permission denied for call to ${contact.getName()}", e)
            // Cleanup on exception (BLOCKER 1 fix)
            cleanupCallResources()
            completionTracker.isComplete = true
        } catch (e: Exception) {
            Log.e("SOS_CALL", "Failed to initiate call to ${contact.getName()}", e)
            // Cleanup on exception (BLOCKER 1 fix)
            cleanupCallResources()
            completionTracker.isComplete = true
        }
    }

    private fun dispatchSOS(reason: String) {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.Main) {
            val contacts = withContext(Dispatchers.IO) { dbHelper.getAllContacts() }

            if (contacts.isEmpty()) {
                withContext(Dispatchers.IO) {
                    historyDb.logAlert(reason, 0, "No Contacts", locationText(_uiState.value.lastKnownLocation))
                }
                android.widget.Toast.makeText(context, "No emergency contacts set.", android.widget.Toast.LENGTH_LONG).show()
                sessionManager.setSosActive(false)
                refreshContactCount()
                return@launch
            }

            val loc = _uiState.value.lastKnownLocation
            val locText = locationText(loc)
            val mapsLink = loc?.let { "https://maps.google.com/?q=${it.latitude},${it.longitude}" } ?: "GPS unavailable"
            val timestamp = SimpleDateFormat("MMM dd, yyyy h:mm a", Locale.getDefault()).format(Date())
            val userName = sessionManager.getUserName()
            val userId = sessionManager.getUserPhone().ifBlank {
                android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
            }
            val liveTrackLink = "pulsecheck://live?uid=$userId"
            val message = "🚨 EMERGENCY ALERT\n" +
                "$userName needs help!\n\n" +
                "📍 Location: $locText\n" +
                "🗺️ Map: $mapsLink\n" +
                "📡 Live tracking: $liveTrackLink\n\n" +
                "⏰ Time: $timestamp\n" +
                "Reason: $reason\n\n" +
                "Open PulseCheck app to see live location updates."

            val localAlertId = withContext(Dispatchers.IO) {
                historyDb.logAlert(reason, contacts.size, "Dispatched", locText)
            }

            withContext(Dispatchers.IO) {
                val notifDb = NotificationDatabaseHelper(context)
                notifDb.addNotification(
                    NotificationDatabaseHelper.TYPE_SOS_SENT,
                    "🚨 SOS sent to ${contacts.size} contact(s). Location: $locText",
                    senderId = userId
                )
                notifDb.close()
            }

            sessionManager.setSosActive(true)
            _uiState.update { it.copy(
                sosStatus = "SOS SENT!",
                sosStatusColor = R.color.pulse_primary
            )}

            val sosSessionId = currentSosAlertId
            viewModelScope.launch(Dispatchers.IO) {
                val result = NetworkHelper.executeApiCall {
                    RetrofitClient.alertService.createAlert(
                        AlertRequest(
                            triggerType = reason,
                            contactsSent = contacts.joinToString(", ") { it.getNumber() },
                            location = locText
                        )
                    )
                }
                when (result) {
                    is NetworkHelper.ApiResult.Success -> {
                        val alert = result.data.data
                        if (result.data.success && alert != null && currentSosAlertId == sosSessionId) {
                            serverSosAlertId = alert.id
                            historyDb.attachServerAlert(localAlertId, alert.id.toInt())
                            Log.d("PulseCheck", "SOS alert synced to Railway: ${alert.id}")
                        }
                    }
                    is NetworkHelper.ApiResult.Error -> Log.w("PulseCheck", "SOS alert cloud sync failed: ${result.message}")
                }
            }

            // Job 1: SMS
            viewModelScope.launch(Dispatchers.IO) {
                var queued = 0
                var failed = 0
                var attempted = 0
                contacts.forEach { contact ->
                    if (contact.getNumber().isNotBlank()) {
                        attempted++
                        try {
                            sendSms(context, formatPhoneNumber(contact.getNumber()), message)
                            queued++
                        } catch (e: Exception) {
                            failed++
                            Log.e("SOS_SMS", "SMS failed for ${contact.getName()}", e)
                        }
                    }
                }
                Log.d("SOS_SMS", "SMS queued for $queued of $attempted contacts; $failed failed")
                val status = when {
                    attempted == 0 -> "No phone numbers are saved for emergency contacts."
                    queued == 0 -> "SMS could not be queued. Check SMS permission, SIM, and carrier service."
                    failed > 0 -> "SMS queued for $queued contact(s); $failed failed."
                    else -> "SMS queued for $queued contact(s). Carrier delivery is not confirmed."
                }
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, status, android.widget.Toast.LENGTH_LONG).show()
                }
            }

            // Job 2: Email
            viewModelScope.launch(Dispatchers.IO) {
                val emailContacts = contacts.filter { it.getEmail().isNotBlank() }
                var sentCount = 0
                emailContacts.forEach { contact ->
                    val smtpSent = SmtpFastEmailSender.sendSosEmail(
                        toEmail = contact.getEmail(),
                        toName = contact.getName(),
                        senderName = userName,
                        locationText = locText,
                        mapsLink = mapsLink,
                        timestamp = timestamp,
                        triggerReason = reason
                    )
                    val gmailSent = if (smtpSent) false else SosEmailSender.sendCustomEmail(
                        context,
                        contact.getEmail(),
                        userName,
                        "SOS ALERT - $userName needs help!",
                        "<p>${userName.emailHtmlEscape()} needs immediate help.</p>" +
                            "<p>Time: ${timestamp.emailHtmlEscape()}<br>Location: ${locText.emailHtmlEscape()}</p>" +
                            "<p><a href=\"${mapsLink.emailHtmlEscape()}\">View location on map</a></p>" +
                            "<p>Reason: ${reason.emailHtmlEscape()}</p>"
                    )
                    if (smtpSent || gmailSent) {
                        sentCount++
                    } else {
                        Log.w("SOS_EMAIL", "Email was not sent to ${contact.getEmail()}; check sender credentials and network")
                    }
                }
                Log.d("SOS_EMAIL", "Email accepted for $sentCount of ${emailContacts.size} contacts")
                if (emailContacts.isNotEmpty() && sentCount == 0) {
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(
                            context,
                            "Email failed. Set up a Gmail App Password in Settings and check your connection.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

            // Job 4: Live location push
            locationPushJob?.cancel()
            locationPushJob = viewModelScope.launch(Dispatchers.IO) {
                while (isActive) {
                    val curLoc = _uiState.value.lastKnownLocation
                    if (curLoc != null) {
                        SosSupabaseHelper.pushLocation(
                            context,
                            curLoc.latitude, curLoc.longitude,
                            serverSosAlertId
                        )
                    }
                    kotlinx.coroutines.delay(10_000L)
                }
            }

            // Job 5: Automated Calls
            callJob?.cancel()
            callJob = viewModelScope.launch(Dispatchers.IO) {
                kotlinx.coroutines.delay(2000) // Wait 2 seconds before starting calls
                
                Log.d("SOS_CALL", "Starting automated calls to ${contacts.size} contacts")
                
                contacts.forEach { contact ->
                    if (contact.getNumber().isNotBlank()) {
                        try {
                            // Create completion tracker for this call (BLOCKER 5 fix)
                            val tracker = CallCompletionTracker()
                            
                            withContext(Dispatchers.Main) {
                                initiateAutomatedCall(context, contact, userName, locText, tracker)
                            }
                            
                            // Wait for call to actually complete, not just initiate (BLOCKER 5 fix)
                            var elapsed = 0L
                            while (!tracker.isComplete && elapsed < 60000) {
                                kotlinx.coroutines.delay(1000)
                                elapsed += 1000
                            }
                            
                            if (tracker.isComplete) {
                                if (tracker.wasConnected) {
                                    Log.d("SOS_CALL", "Call to ${contact.getName()} completed successfully")
                                } else {
                                    Log.d("SOS_CALL", "Call to ${contact.getName()} did not connect (timeout/no answer)")
                                }
                            } else {
                                Log.w("SOS_CALL", "Call to ${contact.getName()} timeout - moving to next contact")
                            }
                            
                            // Brief delay between calls
                            kotlinx.coroutines.delay(5000)
                            
                        } catch (e: Exception) {
                            Log.e("SOS_CALL", "Call failed for ${contact.getName()}", e)
                            // Brief delay before next contact even on error
                            kotlinx.coroutines.delay(5000)
                        }
                    } else {
                        Log.d("SOS_CALL", "Skipping ${contact.getName()} - no phone number")
                    }
                }
                
                Log.d("SOS_CALL", "Automated calls sequence completed")
            }
        }
    }

    private fun sendSms(context: Context, phone: String, message: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("SMS permission not granted")
        }
        val smsManager = SmsManager.getDefault()
        smsManager.sendMultipartTextMessage(phone, null, smsManager.divideMessage(message), null, null)
    }

    private fun formatPhoneNumber(phone: String): String {
        val normalized = phone.trim().filter { it.isDigit() || it == '+' }
        val digits = normalized.filter(Char::isDigit)
        return when {
            digits.startsWith("09") && digits.length == 11 -> "+63${digits.substring(1)}"
            !normalized.startsWith("+") && digits.startsWith("639") && digits.length == 12 -> "+$digits"
            normalized.startsWith("+") -> "+$digits"
            else -> normalized
        }
    }

    private fun String.emailHtmlEscape(): String = replace("&", "&amp;")
        .replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

    private fun locationText(location: Location?): String =
        location?.let { "${it.latitude},${it.longitude}" } ?: "Unknown"

    fun saveSegmentToGallery(file: File, segmentNumber: Int, alertId: String) {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val videoDb = VideoDatabaseHelper(context)
                val id = videoDb.addVideo(
                    filePath = file.absolutePath,
                    fileName = file.name,
                    durationMs = android.media.MediaMetadataRetriever().let { retriever ->
                        try {
                            retriever.setDataSource(file.absolutePath)
                            retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        } finally { retriever.release() }
                    },
                    fileSizeBytes = file.length(),
                    sessionId = alertId,
                    isCompilation = false,
                    segmentNumber = segmentNumber,
                    viewableByUser = true
                )
                if (id > 0) videoDb.linkVideoToAlert(id, alertId)
                videoDb.close()
                
                // Check auto-upload setting before uploading
                if (id > 0 && sessionManager.isAutoUploadEnabled()) {
                    val upload = CloudVideoUploader.upload(context, id, file.absolutePath, file.name,
                        android.media.MediaMetadataRetriever().let { retriever ->
                            try { retriever.setDataSource(file.absolutePath); retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L }
                            finally { retriever.release() }
                        }, alertId)
                    upload.onFailure { Log.w("PulseCheck", "Video saved locally; cloud upload failed", it) }
                } else if (id > 0) {
                    Log.d("PulseCheck", "Segment $segmentNumber saved locally (auto-upload disabled)")
                }
                Log.d("PulseCheck", "✅ Segment $segmentNumber saved to gallery (Session: $alertId): ${file.absolutePath}")
            } catch (e: Exception) {
                Log.e("PulseCheck", "Failed to save segment to gallery: ${e.message}")
            }
        }
    }

    fun onRecordingStopped() {
        if (currentSosAlertId.isNotBlank() && sessionManager.isAutoCompilationEnabled()) {
            triggerAutomaticCompilation(currentSosAlertId)
        } else if (currentSosAlertId.isNotBlank()) {
            Log.d("PulseCheck", "Auto-compilation disabled - segments saved individually")
        }
    }

    fun triggerAutomaticCompilation(sessionId: String) {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                Log.d("PulseCheck", "🎬 Starting automatic compilation for session: $sessionId")

                val availableStorageMB = getAvailableStorageMB(context)
                if (availableStorageMB < 100) {
                    Log.w("PulseCheck", "Low storage: ${availableStorageMB}MB available")
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(
                            context,
                            "Low storage (${availableStorageMB}MB). Individual clips saved.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                    return@launch
                }

                val needs = VideoCompilationService.needsCompilation(context, sessionId)
                if (!needs) {
                    Log.d("PulseCheck", "Compilation not needed for session $sessionId")
                    return@launch
                }

                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, "Creating video compilation...", android.widget.Toast.LENGTH_SHORT).show()
                }

                val result = VideoCompilationService.compileSessionVideos(context, sessionId)
                result.onSuccess { compiledFile ->
                    Log.d("PulseCheck", "✅ Compilation successful: ${compiledFile.absolutePath}")
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(context, "Video compilation ready!", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    uploadCompilationToCloud(sessionId, compiledFile)
                }.onFailure { error ->
                    Log.e("PulseCheck", "❌ Compilation failed for session $sessionId", error)
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(context, "Individual clips saved (compilation failed)", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                Log.e("PulseCheck", "Error in automatic compilation", e)
            }
        }
    }

    private fun getAvailableStorageMB(context: Context): Long {
        return try {
            val statFs = android.os.StatFs(context.filesDir.absolutePath)
            val availableBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
                statFs.availableBlocksLong * statFs.blockSizeLong
            } else {
                @Suppress("DEPRECATION")
                statFs.availableBlocks.toLong() * statFs.blockSize.toLong()
            }
            availableBytes / (1024 * 1024)
        } catch (e: Exception) {
            Log.e("PulseCheck", "Error checking storage", e)
            1000L
        }
    }

    private suspend fun uploadCompilationToCloud(sessionId: String, compiledFile: File) {
        val context = getApplication<Application>()
        try {
            Log.d("PulseCheck", "☁️ Checking upload settings for compilation")

            if (!sessionManager.isAutoUploadEnabled()) {
                Log.d("PulseCheck", "Auto-upload disabled - compilation saved locally only")
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, "Compilation saved locally (auto-upload off)", android.widget.Toast.LENGTH_SHORT).show()
                }
                return
            }

            val videoDb = VideoDatabaseHelper(context)
            val compilation = videoDb.getSessionCompilation(sessionId)
            videoDb.close()

            if (compilation == null) {
                Log.e("PulseCheck", "Could not find compilation in database")
                return
            }

            VideoUploadScheduler.scheduleUpload(
                context = context,
                videoId = compilation.id,
                sessionId = sessionId,
                filePath = compiledFile.absolutePath,
                wifiOnly = sessionManager.isWifiOnlyUpload()
            )

            Log.d("PulseCheck", "✅ Upload scheduled for compilation (video ID: ${compilation.id})")

            withContext(Dispatchers.Main) {
                val message = if (sessionManager.isWifiOnlyUpload()) {
                    "Upload queued (WiFi-only enabled)"
                } else {
                    "Upload queued for background"
                }
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Log.e("PulseCheck", "Error scheduling compilation upload", e)
            withContext(Dispatchers.Main) {
                android.widget.Toast.makeText(context, "Compilation saved locally", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        
        // CRITICAL: Don't cancel SOS operations if SOS is active
        // SOS background tasks (location push, emergency dispatch) must continue
        // even if user backs out of home screen or the ViewModel is destroyed
        if (sessionManager.isSosActive()) {
            Log.d("PulseCheck", "HomeViewModel cleared but SOS active - preserving background tasks")
            // Keep location push job and other SOS tasks alive
            // Note: countdownTimer is safe to cancel as SOS is already dispatched
            countdownTimer?.cancel()
            locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
            return
        }
        
        // Normal cleanup when no SOS is active
        countdownTimer?.cancel()
        locationPushJob?.cancel()
        callJob?.cancel()
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        
        // Cleanup call resources to prevent leaks
        cleanupCallResources()
    }
}
