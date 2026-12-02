package com.example.pulsecheck

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shows a live-updating map pin of an SOS user's location.
 * Used by emergency contacts to track the user in real-time during an active SOS.
 *
 * Intent extras:
 *   EXTRA_USER_ID — the user's phone number (used as Supabase user_id)
 */
class ContactMapViewActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_USER_ID = "extra_user_id"
        private const val MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"
    }

    private lateinit var mapView: MapView
    private var mapLibreMap: MapLibreMap? = null
    private var locationPollJob: Job? = null
    private var liveMarker: org.maplibre.android.annotations.Marker? = null
    private var overlayView: View? = null
    private var currentLatLng: LatLng? = null

    private lateinit var tvUserName: TextView
    private lateinit var tvSosTime: TextView
    private lateinit var tvLastUpdated: TextView
    private lateinit var tvMapUnavailable: TextView
    private lateinit var userId: String

    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MapLibre MUST be initialized before MapView is created
        MapLibre.getInstance(this)

        setContentView(R.layout.activity_contact_map_view)

        tvUserName      = findViewById(R.id.tvLiveUserName)
        tvSosTime       = findViewById(R.id.tvSosTime)
        tvLastUpdated   = findViewById(R.id.tvLastUpdated)
        tvMapUnavailable = findViewById(R.id.tvMapUnavailable)

        userId = intent.getStringExtra(EXTRA_USER_ID)
            ?: intent.data?.getQueryParameter("uid")  // from deep link: pulsecheck://live?uid=XXX
            ?: run {
                Toast.makeText(this, "No user ID provided", Toast.LENGTH_SHORT).show()
                finish()
                return
            }

        // Try to resolve phone number to contact name from local DB
        val displayName = resolveContactName(userId)
        tvUserName.text = displayName

        // Build MapView programmatically and add to container
        val mapContainer = findViewById<FrameLayout>(R.id.mapContainer)
        mapView = MapView(this)
        mapContainer.addView(mapView)

        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync { map ->
            mapLibreMap = map
            map.setStyle(MAP_STYLE) { style ->
                // Dark navy via style — OpenFreeMap liberty has a reasonable style
            }
            map.setStyle(MAP_STYLE)
            map.uiSettings.isCompassEnabled = true
            // Note: isMyLocationButtonEnabled not available in MapLibre — using custom FAB instead

            // Re-position overlay whenever camera is idle
            map.addOnCameraIdleListener { repositionOverlay() }

            fetchInitialLocation()
        }

        findViewById<View>(R.id.btnContactGallery).setOnClickListener {
            startActivity(android.content.Intent(this, SharedGalleryActivity::class.java).apply {
                putExtra(SharedGalleryActivity.EXTRA_RECEIVED_MODE, true)
            })
        }

        // Refresh button
        findViewById<View>(R.id.btnRefresh).setOnClickListener {
            fetchInitialLocation()
        }
    }

    private fun fetchInitialLocation() {
        tvLastUpdated.text = "Fetching location..."
        lifecycleScope.launch(Dispatchers.IO) {
            val loc = SosSupabaseHelper.fetchLatestLocation(this@ContactMapViewActivity, userId)
            withContext(Dispatchers.Main) {
                if (loc != null) {
                    updatePin(loc.first, loc.second)
                    tvLastUpdated.text = "Last updated: ${timeFmt.format(Date())}"
                    tvSosTime.text = "SOS active"
                } else {
                    tvLastUpdated.text = if (SosSupabaseHelper.isEnabled(this@ContactMapViewActivity))
                        "Waiting for SOS user location…"
                    else
                        "Live location unavailable (cloud sync off)"
                }
            }
        }
        startPolling()
    }

    private fun startPolling() {
        locationPollJob?.cancel()
        locationPollJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(10_000L)
                val loc = SosSupabaseHelper.fetchLatestLocation(this@ContactMapViewActivity, userId)
                withContext(Dispatchers.Main) {
                    if (loc != null) {
                        updatePin(loc.first, loc.second)
                        tvLastUpdated.text = "Last updated: ${timeFmt.format(Date())}"
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun updatePin(lat: Double, lng: Double) {
        val latLng = LatLng(lat, lng)
        currentLatLng = latLng

        // Move or place the marker
        if (liveMarker == null) {
            liveMarker = mapLibreMap?.addMarker(
                MarkerOptions()
                    .position(latLng)
                    .title("SOS Location")
                    .snippet("Live tracking active")
            )
            // Fly to pin on first update
            mapLibreMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 15.0))
            // Add pulsing overlay
            addPulseOverlay()
        } else {
            liveMarker?.position = latLng
            mapLibreMap?.animateCamera(CameraUpdateFactory.newLatLng(latLng))
        }
        repositionOverlay()
    }

    private fun addPulseOverlay() {
        val container = findViewById<FrameLayout>(R.id.mapContainer)
        val overlay = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(72.dp, 72.dp)
            background = getDrawable(R.drawable.bg_avatar_circle)
            alpha = 0.6f
        }
        container.addView(overlay)
        overlayView = overlay
        startPulseAnimation(overlay)
    }

    private fun startPulseAnimation(v: View) {
        ObjectAnimator.ofFloat(v, "scaleX", 1f, 1.5f, 1f).apply {
            duration = 1200; repeatCount = ValueAnimator.INFINITE
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        }.start()
        ObjectAnimator.ofFloat(v, "scaleY", 1f, 1.5f, 1f).apply {
            duration = 1200; repeatCount = ValueAnimator.INFINITE
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        }.start()
        ObjectAnimator.ofFloat(v, "alpha", 0.6f, 0.1f, 0.6f).apply {
            duration = 1200; repeatCount = ValueAnimator.INFINITE
        }.start()
    }

    private fun repositionOverlay() {
        val latlng = currentLatLng ?: return
        val overlay = overlayView ?: return
        val screen = mapLibreMap?.projection?.toScreenLocation(latlng) ?: return
        overlay.x = screen.x - overlay.width / 2f
        overlay.y = screen.y - overlay.height / 2f
    }

    private val Int.dp get() = (this * resources.displayMetrics.density).toInt()

    /**
     * Resolve phone number/user ID to contact name from local contacts DB.
     * Returns name if found, otherwise returns userId (phone number).
     */
    private fun resolveContactName(userId: String): String {
        if (userId.isBlank()) return "SOS User"
        
        val contactDb = ContactDatabaseHelper(this)
        val allContacts = contactDb.getAllContacts()
        contactDb.close()
        
        // Try exact phone match
        val contact = allContacts.find { it.getNumber() == userId }
        if (contact != null) {
            return "${contact.getName()} 🚨"
        }
        
        // Try partial match (in case formatting differs)
        val cleanUserId = userId.replace("+", "").replace(" ", "").replace("-", "")
        val partialMatch = allContacts.find { 
            val cleanPhone = it.getNumber().replace("+", "").replace(" ", "").replace("-", "")
            cleanPhone == cleanUserId
        }
        if (partialMatch != null) {
            return "${partialMatch.getName()} 🚨"
        }
        
        // Fall back to phone number
        return "$userId (Emergency)"
    }

    // ── MapLibre lifecycle ───────────────────────────────────────────────────
    override fun onStart()   { super.onStart();   mapView.onStart();   if (mapLibreMap != null) startPolling() }
    override fun onResume()  { super.onResume();  mapView.onResume() }
    override fun onPause()   { super.onPause();   mapView.onPause() }
    override fun onStop()    { super.onStop();    mapView.onStop();    locationPollJob?.cancel() }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
    override fun onDestroy() { super.onDestroy(); locationPollJob?.cancel(); mapView.onDestroy() }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); mapView.onSaveInstanceState(out) }
}
