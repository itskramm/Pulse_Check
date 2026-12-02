package com.example.pulsecheck

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.cardview.widget.CardView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class home : AppCompatActivity() {

    private lateinit var settingsCard: CardView
    private lateinit var notificationsCard: CardView
    private lateinit var btnSettings: ImageView
    private lateinit var btnNotifications: ImageView
    private lateinit var btnDeadMansSwitch: ImageView
    private lateinit var tvSosStatus: TextView
    private lateinit var switchDarkMode: SwitchCompat

    private lateinit var session: SessionManager
    private lateinit var viewModel: HomeViewModel
    private var pulseAnimation: PulseAnimationHelper? = null
    private var countdownDialog: AlertDialog? = null
    private var videoRecorder: VideoRecorderHelper? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        session = SessionManager(this)
        
        // Initialize ViewModel with factory
        val factory = HomeViewModelFactory(
            application,
            session,
            ContactDatabaseHelper(this),
            AlertHistoryDatabaseHelper(this)
        )
        viewModel = ViewModelProvider(this, factory)[HomeViewModel::class.java]

        initViews()
        setupMenus()
        setupDarkMode()
        setupNavigation()
        setupDeadMansSwitch()
        observeViewModel()
        requestPermissionsIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshProfile()
        viewModel.refreshContactCount()
        viewModel.refreshContactsPreview()
        if (!viewModel.uiState.value.isCounting && !viewModel.uiState.value.switchArmed) {
            pulseAnimation?.startIdlePulse()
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
        val contactsBar = findViewById<View>(R.id.contactsSearchBar)
        val sosRing = findViewById<View>(R.id.ivCenterBlob)
        val sosStatus = tvSosStatus
        val bottomNav = findViewById<View>(R.id.bottomNav)

        AnimationHelper.slideDownFadeIn(btnSettings, 0)
        AnimationHelper.slideDownFadeIn(btnNotifications, 0)
        AnimationHelper.slideDownFadeIn(contactsBar, 100)
        AnimationHelper.scaleIn(sosRing, 300)
        AnimationHelper.slideUpFadeIn(sosStatus, 500)
        AnimationHelper.slideUpFadeIn(bottomNav, 400)

        AnimationHelper.animateButton(btnDeadMansSwitch)
        AnimationHelper.animateButton(btnSettings)
        AnimationHelper.animateButton(btnNotifications)
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                updateUI(state)
            }
        }
    }

    private fun updateUI(state: HomeUiState) {
        tvSosStatus.text = state.sosStatus
        tvSosStatus.setTextColor(getColor(state.sosStatusColor))
        
        findViewById<TextView>(R.id.tvProfileName).text = state.userName
        findViewById<ImageView>(R.id.profile).setImageResource(state.userAvatar)
        
        updateContactsPreview(state.contactsPreview)
        
        // Update pulse animation based on state
        if (state.isCounting) {
            pulseAnimation?.startAlertPulse()
            showCountdownDialog(state.sosStatus)
        } else if (!state.switchArmed) {
            pulseAnimation?.startIdlePulse()
            countdownDialog?.dismiss()
            countdownDialog = null
        }
        
        if (state.switchArmed) {
            pulseAnimation?.onPressed()
        } else {
            pulseAnimation?.onReleased()
        }
        
        // Handle video recording based on state
        if (state.isRecording && videoRecorder == null) {
            startContinuousVideoRecording()
        } else if (!state.isRecording && videoRecorder != null) {
            stopContinuousVideoRecording()
        }
    }

    private fun showCountdownDialog(message: String) {
        if (countdownDialog == null || !countdownDialog!!.isShowing) {
            countdownDialog = AlertDialog.Builder(this)
                .setTitle("SOS Countdown")
                .setMessage(message)
                .setPositiveButton("Cancel SOS") { _, _ -> 
                    viewModel.cancelCountdown()
                    countdownDialog = null
                }
                .setCancelable(false)
                .show()
        } else {
            countdownDialog?.setMessage(message)
        }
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
                    viewModel.onSosButtonPressed()
                    btnDeadMansSwitch.alpha = 0.6f
                }
                MotionEvent.ACTION_UP -> {
                    viewModel.onSosButtonReleased()
                    btnDeadMansSwitch.alpha = 1f
                }
                MotionEvent.ACTION_CANCEL -> {
                    viewModel.onSosButtonCancelled()
                    btnDeadMansSwitch.alpha = 1f
                }
            }
            true
        }
    }

    private fun updateContactsPreview(contacts: List<contact>) {
        val placeholder = findViewById<TextView>(R.id.tvContactsPlaceholder)
        val scroll = findViewById<View>(R.id.contactsPreviewScroll)
        val list = findViewById<LinearLayout>(R.id.contactsPreviewList)
        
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
                val sizeDp = (64 * resources.displayMetrics.density).toInt()  // Convert 64dp to pixels
                layoutParams = LinearLayout.LayoutParams(sizeDp, sizeDp)
                setImageResource(contact.getImageResource())
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundResource(R.drawable.bg_avatar_circle)  // Add circular bg
                clipToOutline = true  // Enable circular clipping
                outlineProvider = android.view.ViewOutlineProvider.BACKGROUND  // Set outline from background
                val paddingDp = (4 * resources.displayMetrics.density).toInt()  // Convert 4dp to pixels
                setPadding(paddingDp, paddingDp, paddingDp, paddingDp)
            }
            val name = TextView(this).apply {
                text = contact.getName().substringBefore(" ")
                textSize = 11f
                maxLines = 1
                setTextColor(resources.getColor(R.color.pulse_text_primary, null))  // Add color
                gravity = android.view.Gravity.CENTER  // Center text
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
            if (ContextCompat.checkSelfPermission(this@home, Manifest.permission.SEND_SMS) != 
                PackageManager.PERMISSION_GRANTED) add(Manifest.permission.SEND_SMS)
            if (ContextCompat.checkSelfPermission(this@home, Manifest.permission.ACCESS_FINE_LOCATION) != 
                PackageManager.PERMISSION_GRANTED) add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (ContextCompat.checkSelfPermission(this@home, Manifest.permission.CAMERA) != 
                PackageManager.PERMISSION_GRANTED) add(Manifest.permission.CAMERA)
            if (ContextCompat.checkSelfPermission(this@home, Manifest.permission.CALL_PHONE) != 
                PackageManager.PERMISSION_GRANTED) add(Manifest.permission.CALL_PHONE)
            if (ContextCompat.checkSelfPermission(this@home, Manifest.permission.READ_PHONE_STATE) != 
                PackageManager.PERMISSION_GRANTED) add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this@home, Manifest.permission.READ_MEDIA_VIDEO) !=
                PackageManager.PERMISSION_GRANTED) add(Manifest.permission.READ_MEDIA_VIDEO)
        }
        if (permissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, permissions.toTypedArray(), 100)
        }
    }

    private fun showAbsenceDurationDialog() {
        val options = arrayOf("3 seconds", "5 seconds", "10 seconds")
        val values = intArrayOf(3, 5, 10)
        AlertDialog.Builder(this)
            .setTitle("SOS countdown duration")
            .setItems(options) { _, which -> 
                session.setCountdownSeconds(values[which])
            }
            .show()
    }

    private fun showEmailSetupDialog() {
        Toast.makeText(this, "Email SOS setup is available in settings.", Toast.LENGTH_SHORT).show()
    }

    private fun showVideoSettingsDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 40, 60, 20)
        }

        val switchAutoCompile = SwitchCompat(this).apply {
            text = "Auto-create compilation"
            isChecked = session.isAutoCompilationEnabled()
            setPadding(0, 20, 0, 20)
        }

        val switchAutoUpload = SwitchCompat(this).apply {
            text = "Auto-upload to cloud"
            isChecked = session.isAutoUploadEnabled()
            setPadding(0, 20, 0, 20)
        }

        val switchAutoSend = SwitchCompat(this).apply {
            text = "Auto-send to contacts"
            isChecked = session.isAutoSendEnabled()
            setPadding(0, 20, 0, 20)
        }

        val switchWifiOnly = SwitchCompat(this).apply {
            text = "Upload on WiFi only"
            isChecked = session.isWifiOnlyUpload()
            setPadding(0, 20, 0, 20)
        }

        val switchKeepClips = SwitchCompat(this).apply {
            text = "Keep individual clips"
            isChecked = session.shouldKeepIndividualClips()
            setPadding(0, 20, 0, 20)
        }

        layout.addView(switchAutoCompile)
        layout.addView(switchAutoUpload)
        layout.addView(switchAutoSend)
        layout.addView(switchWifiOnly)
        layout.addView(switchKeepClips)

        AlertDialog.Builder(this)
            .setTitle("📹 Video Compilation Settings")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                session.setAutoCompilationEnabled(switchAutoCompile.isChecked)
                session.setAutoUploadEnabled(switchAutoUpload.isChecked)
                session.setAutoSendEnabled(switchAutoSend.isChecked)
                session.setWifiOnlyUpload(switchWifiOnly.isChecked)
                session.setKeepIndividualClips(switchKeepClips.isChecked)
                Toast.makeText(this, "✅ Video settings saved", Toast.LENGTH_SHORT).show()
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

    private fun closeMenus() {
        settingsCard.visibility = View.GONE
        notificationsCard.visibility = View.GONE
    }

    private fun startContinuousVideoRecording() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        if (videoRecorder != null) return

        val sosAlertId = viewModel.currentSosAlertId

        videoRecorder = VideoRecorderHelper(this, this).also { recorder ->
            recorder.startRecording(object : VideoRecorderHelper.RecordingCallback {
                override fun onRecordingStarted() {
                    android.util.Log.d("PulseCheck", "Recording started — alert $sosAlertId")
                }

                override fun onSegmentComplete(file: java.io.File, segmentNumber: Int) {
                    android.util.Log.d("PulseCheck", "Segment $segmentNumber saved: ${file.absolutePath}")
                    viewModel.saveSegmentToGallery(file, segmentNumber, sosAlertId)
                }

                override fun onRecordingFailed(error: String) {
                    android.util.Log.w("PulseCheck", "Video recording failed: $error")
                }
            })
        }
    }

    private fun stopContinuousVideoRecording() {
        videoRecorder?.stopRecording()
        videoRecorder = null
        viewModel.onRecordingStopped()
    }

    override fun onDestroy() {
        countdownDialog?.dismiss()
        pulseAnimation?.stopAllAnimations()
        stopContinuousVideoRecording()
        super.onDestroy()
    }
}
