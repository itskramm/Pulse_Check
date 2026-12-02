package com.example.pulsecheck

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Looper
import android.telephony.SmsManager
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewStub
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.cardview.widget.CardView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class home : AppCompatActivity() {

    private lateinit var settingsCard: CardView
    private lateinit var notificationsCard: CardView
    private lateinit var btnSettings: ImageView
    private lateinit var btnNotifications: ImageView
    private lateinit var btnDeadMansSwitch: ImageView
    private lateinit var tvSosStatus: TextView
    private lateinit var switchDarkMode: SwitchCompat

    private lateinit var session: SessionManager
    private lateinit var dbHelper: ContactDatabaseHelper
    private lateinit var historyDb: AlertHistoryDatabaseHelper
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null
    private var lastKnownLocation: Location? = null
    private var countdownTimer: CountDownTimer? = null
    private var countdownDialog: AlertDialog? = null
    private var switchArmed = false
    private var isCountingDown = false
    private var pulseAnimation: PulseAnimationHelper? = null
    private var videoRecorder: VideoRecorderHelper? = null

    // SOS dispatch fields
    private var currentSosAlertId: String = ""
    private var locationPushJob: kotlinx.coroutines.Job? = null
    private var callJob: kotlinx.coroutines.Job? = null
    private var callingOverlay: android.view.View? = null
    private var pendingContacts: List<contact>? = null
    private var videoDb: VideoDatabaseHelper? = null
    private var phoneStateReceiver: SosPhoneStateReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        session = SessionManager(this)
        dbHelper = ContactDatabaseHelper(this)
        historyDb = AlertHistoryDatabaseHelper(this)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        initViews()
        setupMenus()
        setupDarkMode()
        setupNavigation()
        setupDeadMansSwitch()
        updateProfile()
        updateSosContactCount()
        updateContactsPreview()
        requestPermissionsIfNeeded()
        startLocationUpdates()
    }

    override fun onResume() {
        super.onResume()
        if (::session.isInitialized) {
            updateProfile()
            updateSosContactCount()
            updateContactsPreview()
            if (!isCountingDown && !switchArmed) {
                pulseAnimation?.startIdlePulse()
            }
        }
    }

    private fun initViews() {
        btnSettings = findViewById(R.id.btnSettings)
        btnNotifications = findViewById(R.id.btnNotifications)
        btnDeadMansSwitch = findViewById(R.id.btnDeadMansSwitch)
        settingsCard = findViewById(R.id.settings_menu_card)
        notificationsCard = findViewById(R.id.notifications_menu_card)
        tvSosStatus = findViewById(R.id.tvSosStatus)
        switchDarkMode = findViewById(R.id.switch_dark_mode)

        settingsCard.visibility = View.GONE
        notificationsCard.visibility = View.GONE

        pulseAnimation = PulseAnimationHelper(btnDeadMansSwitch)
        pulseAnimation?.startIdlePulse()

        // Screen entry animations
        val contactsBar = findViewById<android.view.View>(R.id.contactsSearchBar)
        val sosRing     = findViewById<android.view.View>(R.id.ivCenterBlob)
        val sosStatus   = tvSosStatus
        val bottomNav   = findViewById<android.view.View>(R.id.bottomNav)

        AnimationHelper.slideDownFadeIn(btnSettings,     0)
        AnimationHelper.slideDownFadeIn(btnNotifications, 0)
        AnimationHelper.slideDownFadeIn(contactsBar,     100)
        AnimationHelper.scaleIn(sosRing,                 300)
        AnimationHelper.slideUpFadeIn(sosStatus,         500)
        AnimationHelper.slideUpFadeIn(bottomNav,         400)

        // Button press-scale on SOS button
        AnimationHelper.animateButton(btnDeadMansSwitch)
        AnimationHelper.animateButton(btnSettings)
        AnimationHelper.animateButton(btnNotifications)
    }

    private fun setupMenus() {
        btnSettings.setOnClickListener {
            notificationsCard.visibility = View.GONE
            if (settingsCard.visibility == View.VISIBLE) {
                AnimationHelper.hideCard(settingsCard)
            } else {
                AnimationHelper.showCard(settingsCard)
            }
        }
        btnNotifications.setOnClickListener {
            settingsCard.visibility = View.GONE
            if (notificationsCard.visibility == View.VISIBLE) {
                AnimationHelper.hideCard(notificationsCard)
            } else {
                AnimationHelper.showCard(notificationsCard)
            }
        }

        settingsCard.findViewById<View>(R.id.btn_about_profile)?.setOnClickListener {
            closeMenus()
            startActivity(Intent(this, About_profile::class.java))
        }
        settingsCard.findViewById<View>(R.id.btn_absence_duration)?.setOnClickListener {
            closeMenus()
            showAbsenceDurationDialog()
        }
        settingsCard.findViewById<View>(R.id.btn_email_setup)?.setOnClickListener {
            closeMenus()
            showEmailSetupDialog()
        }
        settingsCard.findViewById<View>(R.id.btn_video_evidence)?.setOnClickListener {
            closeMenus()
            startActivity(Intent(this, SharedGalleryActivity::class.java).putExtra(SharedGalleryActivity.EXTRA_OWN_MODE, true))
        }
        settingsCard.findViewById<View>(R.id.btn_video_settings)?.setOnClickListener {
            closeMenus()
            showVideoSettingsDialog()
        }
        settingsCard.findViewById<View>(R.id.btn_logout)?.setOnClickListener {
            closeMenus()
            confirmLogout()
        }
        notificationsCard.findViewById<View>(R.id.btn_see_all_notifications)?.setOnClickListener {
            closeMenus()
            startActivity(Intent(this, Notification::class.java))
        }

        findViewById<View>(R.id.contactsSearchBar).setOnClickListener {
            closeMenus()
            startActivity(Intent(this, Contacts::class.java))
        }
        findViewById<View>(R.id.profileSection).setOnClickListener {
            closeMenus()
            startActivity(Intent(this, About_profile::class.java))
        }
    }

    private fun setupDarkMode() {
        switchDarkMode.isChecked = session.isDarkMode()
        switchDarkMode.setOnCheckedChangeListener { _, checked ->
            session.setDarkMode(checked)
            AppCompatDelegate.setDefaultNightMode(
                if (checked) AppCompatDelegate.MODE_NIGHT_YES
                else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
    }

    private fun setupNavigation() {
        NavHelper.setup(this, NavHelper.TAB_HOME)
    }

    private fun setupDeadMansSwitch() {
        btnDeadMansSwitch.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    switchArmed = true
                    cancelCountdown()
                    currentSosAlertId = "SOS_${System.currentTimeMillis()}"
                    pulseAnimation?.onPressed()
                    startContinuousVideoRecording()
                    btnDeadMansSwitch.alpha = 0.6f
                }
                MotionEvent.ACTION_UP -> {
                    if (switchArmed) {
                        switchArmed = false
                        stopContinuousVideoRecording()
                        pulseAnimation?.onReleased()
                        btnDeadMansSwitch.alpha = 1f
                        if (!isCountingDown) startDeadMansCountdown()
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    switchArmed = false
                    stopContinuousVideoRecording()
                    pulseAnimation?.onReleased()
                    btnDeadMansSwitch.alpha = 1f
                }
            }
            true
        }
    }

    private fun startDeadMansCountdown() {
        val seconds = session.getCountdownSeconds()
        isCountingDown = true
        pulseAnimation?.startAlertPulse()
        countdownDialog = AlertDialog.Builder(this)
            .setTitle("SOS Countdown")
            .setMessage("Sending SOS in $seconds seconds...")
            .setPositiveButton("Cancel SOS") { _, _ -> cancelCountdown() }
            .setCancelable(false)
            .show()

        countdownTimer = object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val remaining = (millisUntilFinished + 999L) / 1000L
                tvSosStatus.text = "SOS in ${remaining}s - Tap Cancel SOS to stop!"
                tvSosStatus.setTextColor(getColor(R.color.pulse_alert))
                countdownDialog?.setMessage("Sending SOS in $remaining seconds...")
            }

            override fun onFinish() {
                isCountingDown = false
                countdownDialog?.dismiss()
                countdownDialog = null
                triggerSOS("Dead Man's Switch released")
            }
        }.start()
    }

    private fun cancelCountdown() {
        countdownTimer?.cancel()
        countdownTimer = null
        countdownDialog?.dismiss()
        countdownDialog = null
        isCountingDown = false
        currentSosAlertId = ""   // clear so orphaned segments don't upload
        locationPushJob?.cancel()
        locationPushJob = null
        callJob?.cancel()
        callJob = null
        hideCallingOverlay()
        session.setSosActive(false)
        pulseAnimation?.startIdlePulse()
        if (::tvSosStatus.isInitialized) {
            tvSosStatus.setTextColor(getColor(R.color.text_primary))
            updateSosContactCount()
        }
    }

    private fun triggerSOS(reason: String) {
        // v1 trade-off: rotation cancels uploads — acceptable for now
        dispatchSOS(reason)
    }

    /**
     * Simultaneous SOS dispatch using coroutines.
     * SMS, Email, FCM push, live location updates, and auto-call all fire in parallel.
     */
    private fun dispatchSOS(reason: String) {
        lifecycleScope.launch(Dispatchers.Main) {
            val contacts = withContext(Dispatchers.IO) { dbHelper.getAllContacts() }

            if (contacts.isEmpty()) {
                withContext(Dispatchers.IO) {
                    historyDb.logAlert(reason, 0, "No Contacts", locationText(lastKnownLocation))
                }
                Toast.makeText(this@home, "No emergency contacts set.", Toast.LENGTH_LONG).show()
                session.setSosActive(false)
                updateSosContactCount()
                return@launch
            }

            // Snapshot state on Main thread
            val loc        = lastKnownLocation
            val locText    = locationText(loc)
            val mapsLink   = loc?.let { "https://maps.google.com/?q=${it.latitude},${it.longitude}" } ?: "GPS unavailable"
            val timestamp  = SimpleDateFormat("MMM dd, yyyy h:mm a", Locale.getDefault()).format(Date())
            val userName   = session.getUserName()
            val userId     = session.getUserPhone().ifBlank {
                android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ANDROID_ID)
            }
            // Deep link contacts can tap to open ContactMapViewActivity live tracking
            // Format: pulsecheck://live?uid=<userId>  — handled by NavHelper / intent filter
            // Also include static Google Maps as fallback for contacts without the app
            val liveTrackLink = "pulsecheck://live?uid=$userId"
            val message    = "🚨 EMERGENCY ALERT\n" +
                "$userName needs help!\n\n" +
                "📍 Location: $locText\n" +
                "🗺️ Map: $mapsLink\n" +
                "📡 Live tracking: $liveTrackLink\n\n" +
                "⏰ Time: $timestamp\n" +
                "Reason: $reason\n\n" +
                "Open PulseCheck app to see live location updates."

            // Log alert immediately with "Dispatched" status
            val alertRowId = withContext(Dispatchers.IO) {
                historyDb.logAlert(reason, contacts.size, "Dispatched", locText)
            }

            // Log SOS_SENT notification for this device (the sender's log)
            withContext(Dispatchers.IO) {
                val notifDb = NotificationDatabaseHelper(this@home)
                notifDb.addNotification(
                    NotificationDatabaseHelper.TYPE_SOS_SENT,
                    "🚨 SOS sent to ${contacts.size} contact(s). Location: $locText",
                    senderId = userId
                )
                notifDb.close()
            }

            // Update UI
            session.setSosActive(true)
            tvSosStatus.text = "SOS SENT!"
            tvSosStatus.setTextColor(getColor(R.color.pulse_primary))

            // ── Parallel jobs ──────────────────────────────────────────────
            // Job 1: SMS
            lifecycleScope.launch(Dispatchers.IO) {
                var sent = 0
                contacts.forEach { contact ->
                    if (contact.getNumber().isNotBlank()) {
                        try {
                            sendSms(formatPhoneNumber(contact.getNumber()), message)
                            sent++
                        } catch (e: Exception) {
                            android.util.Log.e("SOS_SMS", "SMS failed for ${contact.getName()}", e)
                        }
                    } else {
                        android.util.Log.d("SOS_SMS", "No phone number for ${contact.getName()}")
                    }
                }
                android.util.Log.d("SOS_SMS", "SMS sent to $sent contacts")
            }

            // Job 2: Email (SMTPfast with JavaMail fallback)
            lifecycleScope.launch(Dispatchers.IO) {
                contacts.filter { it.getEmail().isNotBlank() }.forEach { contact ->
                    // email is always String, never null — ContactDatabaseHelper defaults to ""
                    val sent = SmtpFastEmailSender.sendSosEmail(
                        toEmail       = contact.getEmail(),
                        toName        = contact.getName(),
                        senderName    = userName,
                        locationText  = locText,
                        mapsLink      = mapsLink,
                        timestamp     = timestamp,
                        triggerReason = reason
                    )
                    if (!sent) {
                        // Fall back to JavaMail
                        sendEmailsSuspend(contacts, locText, mapsLink, timestamp, reason)
                    }
                }
            }

            // Job 3: FCM push notification
            lifecycleScope.launch(Dispatchers.IO) {
                FcmNotificationSender.sendSosNotification(this@home, userId, userName, locText, mapsLink)
            }

            // Job 4: Live location push loop
            locationPushJob?.cancel()
            locationPushJob = lifecycleScope.launch(Dispatchers.IO) {
                while (isActive) {
                    val curLoc = lastKnownLocation
                    if (curLoc != null) {
                        SosSupabaseHelper.pushLocation(
                            this@home, userId,
                            curLoc.latitude, curLoc.longitude,
                            currentSosAlertId
                        )
                    }
                    kotlinx.coroutines.delay(10_000L)
                }
            }

            // Job 5: Auto call (on Main — uses Intent.ACTION_CALL)
            autoCallContacts(contacts)
        }
    }

    private suspend fun sendEmailsSuspend(
        contacts: List<contact>,
        locationText: String,
        mapsLink: String,
        timestamp: String,
        reason: String
    ) {
        kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
            SosEmailSender.sendSosEmails(
                ctx             = this@home,
                recipientEmails = contacts.filter { it.getEmail().isNotBlank() }.map { it.getEmail() },
                senderName      = session.getUserName(),
                locationText    = locationText,
                mapsLink        = mapsLink,
                timestamp       = timestamp,
                triggerReason   = reason,
                callback        = object : SosEmailSender.EmailCallback {
                    override fun onSuccess(sentCount: Int) {
                        if (cont.isActive) cont.resume(Unit) {}
                    }
                    override fun onFailure(error: String) {
                        android.util.Log.w("SOS_EMAIL", error)
                        if (cont.isActive) cont.resume(Unit) {}
                    }
                }
            )
        }
    }

    // ── Auto Call ────────────────────────────────────────────────────────────

    private fun autoCallContacts(contacts: List<contact>) {
        if (contacts.isEmpty()) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED) {
            pendingContacts = contacts
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE), 300)
            return
        }
        
        // Register phone state receiver to play emergency message when call connects
        registerPhoneStateReceiver()
        
        // Save SOS context for the receiver
        val locText = locationText(lastKnownLocation)
        SosPhoneStateReceiver.saveSosContext(this, session.getUserName(), locText)
        
        callJob = lifecycleScope.launch(Dispatchers.Main) {
            contacts.forEachIndexed { index, contact ->
                if (!isActive) return@launch
                if (contact.getNumber().isBlank()) return@forEachIndexed
                showCallingOverlay(contact.getName(), index, contacts.size)
                val dialIntent = Intent(Intent.ACTION_CALL,
                    android.net.Uri.parse("tel:${formatPhoneNumber(contact.getNumber())}"))
                try {
                    startActivity(dialIntent)
                } catch (e: Exception) {
                    android.util.Log.w("SOS_CALL", "Call failed for ${contact.getName()}", e)
                }
                // Wait 30s before calling next contact (enough time for message to play)
                if (index < contacts.size - 1) {
                    kotlinx.coroutines.delay(30_000L)
                }
            }
            hideCallingOverlay()
            unregisterPhoneStateReceiver()
            SosPhoneStateReceiver.clearSosContext(this@home)
        }
    }
    
    private fun registerPhoneStateReceiver() {
        if (phoneStateReceiver != null) return
        phoneStateReceiver = SosPhoneStateReceiver()
        val filter = android.content.IntentFilter(android.telephony.TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(phoneStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(phoneStateReceiver, filter)
        }
        android.util.Log.d("SOS_CALL", "Phone state receiver registered")
    }
    
    private fun unregisterPhoneStateReceiver() {
        phoneStateReceiver?.let {
            try {
                unregisterReceiver(it)
                phoneStateReceiver = null
                android.util.Log.d("SOS_CALL", "Phone state receiver unregistered")
            } catch (e: Exception) {
                android.util.Log.w("SOS_CALL", "Failed to unregister receiver", e)
            }
        }
    }

    private fun showCallingOverlay(name: String, index: Int, total: Int) {
        if (callingOverlay == null) {
            val stub = findViewById<ViewStub>(R.id.callingOverlayStub)
            callingOverlay = stub.inflate()
        }
        callingOverlay?.visibility = View.VISIBLE
        callingOverlay?.findViewById<TextView>(R.id.calling_name)?.text = name
        callingOverlay?.findViewById<TextView>(R.id.calling_status)?.text = "📞 Calling..."
        callingOverlay?.findViewById<TextView>(R.id.calling_countdown)?.text =
            if (total > 1) "Contact ${index + 1} of $total" else ""
        callingOverlay?.findViewById<View>(R.id.calling_cancel)?.setOnClickListener {
            callJob?.cancel()
            hideCallingOverlay()
        }
    }

    private fun hideCallingOverlay() {
        callingOverlay?.visibility = View.GONE
    }

    // ── Location push helpers ────────────────────────────────────────────────

    private fun startSosLocationUpdates(sosAlertId: String) {
        val userId = session.getUserPhone().ifBlank {
            android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ANDROID_ID)
        }
        locationPushJob?.cancel()
        locationPushJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                val loc = lastKnownLocation
                if (loc != null) {
                    SosSupabaseHelper.pushLocation(this@home, userId, loc.latitude, loc.longitude, sosAlertId)
                }
                kotlinx.coroutines.delay(10_000L)
            }
        }
    }

    private fun buildSosMessage(reason: String, location: Location?): String {
        val time = SimpleDateFormat("MMM dd, yyyy h:mm a", Locale.getDefault()).format(Date())
        val locationValue = locationText(location)
        val mapsLink = location?.let {
            "https://maps.google.com/?q=${it.latitude},${it.longitude}"
        } ?: "GPS unavailable"
        return "EMERGENCY ALERT\n${session.getUserName()} needs help.\n" +
            "Location: $locationValue\nMap: $mapsLink\nTime: $time\nReason: $reason"
    }

    private fun sendSms(phone: String, message: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("SMS permission not granted")
        }
        SmsManager.getDefault().sendTextMessage(phone, null, message, null, null)
    }

    private fun formatPhoneNumber(phone: String): String {
        val normalized = phone.trim().replace(" ", "").replace("-", "")
        return if (normalized.startsWith("09")) "+63${normalized.substring(1)}" else normalized
    }

    private fun locationText(location: Location?): String =
        location?.let { "${it.latitude},${it.longitude}" } ?: "Unknown"

    private fun updateProfile() {
        findViewById<TextView>(R.id.tvProfileName).text = session.getUserName()
        findViewById<ImageView>(R.id.profile).setImageResource(session.getUserAvatar())
    }

    private fun updateSosContactCount() {
        if (::tvSosStatus.isInitialized) {
            val count = dbHelper.getContactCount()
            val label = if (count == 1) "person" else "people"
            tvSosStatus.text = "Your SOS will be sent to $count $label"
        }
    }

    private fun updateContactsPreview() {
        val placeholder = findViewById<TextView>(R.id.tvContactsPlaceholder)
        val scroll = findViewById<View>(R.id.contactsPreviewScroll)
        val list = findViewById<LinearLayout>(R.id.contactsPreviewList)
        val contacts = dbHelper.getAllContacts()
        if (contacts.isEmpty()) {
            placeholder.visibility = View.VISIBLE
            scroll.visibility = View.GONE
            return
        }

        placeholder.visibility = View.GONE
        scroll.visibility = View.VISIBLE
        list.removeAllViews()
        contacts.forEach { contact ->
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setPadding(12, 0, 12, 0)
            }
            val avatar = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(52, 52)
                setImageResource(contact.getImageResource())
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            val name = TextView(this).apply {
                text = contact.getName().substringBefore(" ")
                textSize = 11f
                maxLines = 1
            }
            chip.addView(avatar)
            chip.addView(name)
            chip.setOnClickListener {
                startActivity(Intent(this, Contacts::class.java))
            }
            list.addView(chip)
        }
    }

    private fun requestPermissionsIfNeeded() {
        val permissions = buildList {
            if (ContextCompat.checkSelfPermission(
                    this@home,
                    Manifest.permission.SEND_SMS
                ) != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.SEND_SMS)
            if (ContextCompat.checkSelfPermission(
                    this@home,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (ContextCompat.checkSelfPermission(
                    this@home,
                    Manifest.permission.CAMERA
                ) != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    this@home,
                    Manifest.permission.READ_MEDIA_VIDEO
                ) != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.READ_MEDIA_VIDEO)
        }
        if (permissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, permissions.toTypedArray(), 100)
        }
    }

    private fun startLocationUpdates() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val request = LocationRequest.create().apply {
            priority = LocationRequest.PRIORITY_HIGH_ACCURACY
            interval = 10_000L
            fastestInterval = 5_000L
        }
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                lastKnownLocation = result.lastLocation
            }
        }
        fusedLocationClient.requestLocationUpdates(
            request,
            locationCallback!!,
            Looper.getMainLooper()
        )
    }

    private fun showAbsenceDurationDialog() {
        val options = arrayOf("3 seconds", "5 seconds", "10 seconds")
        val values = intArrayOf(3, 5, 10)
        AlertDialog.Builder(this)
            .setTitle("SOS countdown duration")
            .setItems(options) { _, which -> session.setCountdownSeconds(values[which]) }
            .show()
    }

    private fun showEmailSetupDialog() {
        Toast.makeText(this, "Email SOS setup is available in settings.", Toast.LENGTH_SHORT).show()
    }
    
    /**
     * Show video compilation settings dialog
     */
    private fun showVideoSettingsDialog() {
        // Create switches programmatically for the dialog
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 40, 60, 20)
        }
        
        // Auto-compile switch
        val switchAutoCompile = SwitchCompat(this).apply {
            text = "Auto-create compilation"
            isChecked = session.isAutoCompilationEnabled()
            setPadding(0, 20, 0, 20)
        }
        
        // Auto-upload switch
        val switchAutoUpload = SwitchCompat(this).apply {
            text = "Auto-upload to cloud"
            isChecked = session.isAutoUploadEnabled()
            setPadding(0, 20, 0, 20)
        }
        
        // Auto-send switch
        val switchAutoSend = SwitchCompat(this).apply {
            text = "Auto-send to contacts"
            isChecked = session.isAutoSendEnabled()
            setPadding(0, 20, 0, 20)
        }
        
        // WiFi-only switch
        val switchWifiOnly = SwitchCompat(this).apply {
            text = "Upload on WiFi only"
            isChecked = session.isWifiOnlyUpload()
            setPadding(0, 20, 0, 20)
        }
        
        // Keep clips switch
        val switchKeepClips = SwitchCompat(this).apply {
            text = "Keep individual clips"
            isChecked = session.shouldKeepIndividualClips()
            setPadding(0, 20, 0, 20)
        }
        
        // Add all switches to layout
        layout.addView(switchAutoCompile)
        layout.addView(switchAutoUpload)
        layout.addView(switchAutoSend)
        layout.addView(switchWifiOnly)
        layout.addView(switchKeepClips)
        
        // Build dialog
        AlertDialog.Builder(this)
            .setTitle("📹 Video Compilation Settings")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                // Save all settings
                session.setAutoCompilationEnabled(switchAutoCompile.isChecked)
                session.setAutoUploadEnabled(switchAutoUpload.isChecked)
                session.setAutoSendEnabled(switchAutoSend.isChecked)
                session.setWifiOnlyUpload(switchWifiOnly.isChecked)
                session.setKeepIndividualClips(switchKeepClips.isChecked)
                
                Toast.makeText(this, "✅ Video settings saved", Toast.LENGTH_SHORT).show()
                
                Log.d("PulseCheck", "Video settings updated: " +
                    "AutoCompile=${switchAutoCompile.isChecked}, " +
                    "AutoUpload=${switchAutoUpload.isChecked}, " +
                    "AutoSend=${switchAutoSend.isChecked}, " +
                    "WiFiOnly=${switchWifiOnly.isChecked}, " +
                    "KeepClips=${switchKeepClips.isChecked}")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmLogout() {
        AlertDialog.Builder(this)
            .setTitle("Log out")
            .setMessage("Are you sure you want to log out?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Log out") { _, _ ->
                session.clearSession()
                session.setLoggedIn(false)
                startActivity(Intent(this, Login::class.java))
                finish()
            }
            .show()
    }

    private fun toggleCard(card: CardView) {
        card.visibility = if (card.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    private fun closeMenus() {
        settingsCard.visibility = View.GONE
        notificationsCard.visibility = View.GONE
    }

    private fun startContinuousVideoRecording() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED) return
        if (videoRecorder != null) return

        // Generate a session-level alert ID shared across all segments this hold
        val sosAlertId = currentSosAlertId

        videoRecorder = VideoRecorderHelper(this).also { recorder ->
            recorder.startRecording(object : VideoRecorderHelper.RecordingCallback {

                override fun onRecordingStarted() {
                    android.util.Log.d("PulseCheck", "Recording started — alert $sosAlertId")
                }

                override fun onSegmentComplete(file: java.io.File, segmentNumber: Int) {
                    android.util.Log.d("PulseCheck", "Segment $segmentNumber saved: ${file.absolutePath}")
                    saveSegmentToGallery(file, segmentNumber, sosAlertId)
                }

                override fun onRecordingFailed(error: String) {
                    android.util.Log.w("PulseCheck", "Video recording failed: $error")
                }
            })
        }
    }

    /**
     * Saves a completed 5-second segment to the local DB
     * and marks it as viewable so contacts can see it in SharedGalleryActivity.
     */
    private fun saveSegmentToGallery(file: java.io.File, segmentNumber: Int, alertId: String) {
        Thread {
            try {
                val videoDb = VideoDatabaseHelper(this)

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
                    sessionId = alertId,  // Use alertId as sessionId
                    isCompilation = false,
                    segmentNumber = segmentNumber,
                    viewableByUser = true
                )
                if (id > 0) videoDb.linkVideoToAlert(id, alertId)
                videoDb.close()
                if (id > 0) {
                    val upload = CloudVideoUploader.upload(applicationContext, id, file.absolutePath, file.name,
                        android.media.MediaMetadataRetriever().let { retriever ->
                            try { retriever.setDataSource(file.absolutePath); retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L }
                            finally { retriever.release() }
                        }, alertId)
                    upload.onFailure { android.util.Log.w("PulseCheck", "Video saved locally; cloud upload failed", it) }
                }

                android.util.Log.d("PulseCheck",
                    "✅ Segment $segmentNumber saved to gallery (Session: $alertId): ${file.absolutePath}")

            } catch (e: Exception) {
                android.util.Log.e("PulseCheck", "Failed to save segment to gallery: ${e.message}")
            }
        }.start()
    }

    private fun stopContinuousVideoRecording() {
        videoRecorder?.stopRecording()
        videoRecorder = null
        
        // Check if auto-compilation is enabled before triggering
        if (currentSosAlertId.isNotBlank() && session.isAutoCompilationEnabled()) {
            triggerAutomaticCompilation(currentSosAlertId)
        } else if (currentSosAlertId.isNotBlank()) {
            Log.d("PulseCheck", "Auto-compilation disabled - segments saved individually")
            Toast.makeText(this, "Video segments saved", Toast.LENGTH_SHORT).show()
        }
    }
    
    /**
     * Automatically compile video segments after SOS recording ends
     */
    private fun triggerAutomaticCompilation(sessionId: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                Log.d("PulseCheck", "🎬 Starting automatic compilation for session: $sessionId")
                
                // Edge case 1: Check available storage before compilation
                val availableStorageMB = getAvailableStorageMB()
                if (availableStorageMB < 100) {
                    Log.w("PulseCheck", "Low storage: ${availableStorageMB}MB available")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@home,
                            "Low storage (${availableStorageMB}MB). Individual clips saved.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    return@launch
                }
                
                // Check if compilation is needed
                val needs = VideoCompilationService.needsCompilation(applicationContext, sessionId)
                if (!needs) {
                    Log.d("PulseCheck", "Compilation not needed for session $sessionId")
                    
                    // Edge case 2: Handle single segment (mark as compilation)
                    val videoDb = VideoDatabaseHelper(applicationContext)
                    val segments = videoDb.getSessionSegments(sessionId)
                    videoDb.close()
                    
                    if (segments.size == 1) {
                        Log.d("PulseCheck", "Single segment - marking as compilation")
                        // Single segment is already marked as compilation by VideoCompilationService
                    }
                    return@launch
                }
                
                // Show notification that compilation is starting
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@home,
                        "Creating video compilation...",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                
                // Perform compilation
                val result = VideoCompilationService.compileSessionVideos(applicationContext, sessionId)
                
                result.onSuccess { compiledFile ->
                    Log.d("PulseCheck", "✅ Compilation successful: ${compiledFile.absolutePath}")
                    
                    // Show success notification
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@home,
                            "Video compilation ready!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    
                    // Task 4: Upload compilation to cloud
                    uploadCompilationToCloud(sessionId, compiledFile)
                    
                }.onFailure { error ->
                    Log.e("PulseCheck", "❌ Compilation failed for session $sessionId", error)
                    
                    // Edge case 3: Compilation failure - segments still accessible
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@home,
                            "Individual clips saved (compilation failed)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                
            } catch (e: Exception) {
                Log.e("PulseCheck", "Error in automatic compilation", e)
            }
        }
    }
    
    /**
     * Get available storage in megabytes
     */
    private fun getAvailableStorageMB(): Long {
        return try {
            val statFs = android.os.StatFs(applicationContext.filesDir.absolutePath)
            val availableBytes = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.JELLY_BEAN_MR2) {
                statFs.availableBlocksLong * statFs.blockSizeLong
            } else {
                @Suppress("DEPRECATION")
                statFs.availableBlocks.toLong() * statFs.blockSize.toLong()
            }
            availableBytes / (1024 * 1024) // Convert to MB
        } catch (e: Exception) {
            Log.e("PulseCheck", "Error checking storage", e)
            1000L // Return safe default if check fails
        }
    }
    
    /**
     * Upload compiled video to cloud storage
     */
    private suspend fun uploadCompilationToCloud(sessionId: String, compiledFile: File) {
        try {
            Log.d("PulseCheck", "☁️ Checking upload settings for compilation")
            
            // Respect auto-upload setting
            if (!session.isAutoUploadEnabled()) {
                Log.d("PulseCheck", "Auto-upload disabled - compilation saved locally only")
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@home,
                        "Compilation saved locally (auto-upload off)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return
            }
            
            // Edge case 4: Check network availability
            if (!CompilationUploader.isNetworkAvailable(applicationContext)) {
                Log.w("PulseCheck", "No network connection - compilation saved locally")
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@home,
                        "Compilation saved locally (no internet)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                // Queue for later upload when network is available
                // TODO: Implement background upload queue
                return
            }
            
            // Edge case 5: WiFi-only setting check
            if (session.isWifiOnlyUpload() && !CompilationUploader.isWiFiConnected(applicationContext)) {
                Log.d("PulseCheck", "WiFi-only enabled but not on WiFi - compilation saved locally")
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@home,
                        "Compilation saved (waiting for WiFi)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                // TODO: Queue for upload when WiFi is available
                return
            }
            
            Log.d("PulseCheck", "☁️ Starting cloud upload for compilation")
            
            // Get video ID from database
            val videoDb = VideoDatabaseHelper(applicationContext)
            val compilation = videoDb.getSessionCompilation(sessionId)
            videoDb.close()
            
            if (compilation == null) {
                Log.e("PulseCheck", "Could not find compilation in database")
                return
            }
            
            // Upload to cloud with retry logic
            val uploadResult = CompilationUploader.uploadCompilation(
                applicationContext,
                compilation.id,
                compiledFile,
                sessionId
            )
            
            uploadResult.onSuccess { cloudUrl ->
                Log.d("PulseCheck", "✅ Upload successful: $cloudUrl")
                
                // Respect auto-send setting before sending to contacts
                if (session.isAutoSendEnabled()) {
                    sendCompilationToContacts(sessionId, cloudUrl)
                } else {
                    Log.d("PulseCheck", "Auto-send disabled - compilation uploaded but not sent")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@home,
                            "Compilation uploaded (auto-send off)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                
            }.onFailure { error ->
                Log.e("PulseCheck", "❌ Upload failed", error)
                
                // Edge case 6: Upload failed but compilation is saved locally
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@home,
                        "Compilation saved locally (upload failed)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                
                // Keep compilation available locally
                // TODO: Retry upload in background when network improves
            }
            
        } catch (e: Exception) {
            Log.e("PulseCheck", "Error uploading compilation", e)
        }
    }
    
    /**
     * Send compilation notification to emergency contacts
     */
    private suspend fun sendCompilationToContacts(sessionId: String, cloudUrl: String) {
        try {
            Log.d("PulseCheck", "📧 Sending compilation to emergency contacts")
            
            // Get contacts
            val contacts = withContext(Dispatchers.IO) {
                dbHelper.getAllContacts()
            }
            
            if (contacts.isEmpty()) {
                Log.w("PulseCheck", "No contacts to send compilation to")
                return
            }
            
            // Get user info
            val senderName = session.getUserName()
            val location = locationText(lastKnownLocation)
            
            // Send to all contacts
            val result = CompilationNotificationSender.sendToContacts(
                context = applicationContext,
                contacts = contacts,
                videoUrl = cloudUrl,
                sessionId = sessionId,
                location = location,
                senderName = senderName
            )
            
            result.onSuccess { count ->
                Log.d("PulseCheck", "✅ Compilation sent to $count contacts")
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@home,
                        "Video sent to $count contact(s)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }.onFailure { error ->
                Log.e("PulseCheck", "❌ Failed to send compilation to contacts", error)
            }
            
        } catch (e: Exception) {
            Log.e("PulseCheck", "Error sending compilation to contacts", e)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        when (requestCode) {
            300 -> { // CALL_PHONE permission
                if (grantResults.isNotEmpty() && 
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    // Permission granted → retry auto-call with pending contacts
                    pendingContacts?.let { contacts ->
                        autoCallContacts(contacts)
                        pendingContacts = null
                    }
                } else {
                    // Permission denied → notify user
                    Toast.makeText(this, 
                        "Call permission denied. Cannot auto-call contacts.", 
                        Toast.LENGTH_LONG).show()
                    pendingContacts = null
                }
            }
        }
    }

    override fun onDestroy() {
        countdownTimer?.cancel()
        countdownDialog?.dismiss()
        pulseAnimation?.stopAllAnimations()
        stopContinuousVideoRecording()
        locationPushJob?.cancel()
        callJob?.cancel()
        unregisterPhoneStateReceiver()
        SosPhoneStateReceiver.clearSosContext(this)
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        if (::dbHelper.isInitialized) dbHelper.close()
        if (::historyDb.isInitialized) historyDb.close()
        super.onDestroy()
    }
}
