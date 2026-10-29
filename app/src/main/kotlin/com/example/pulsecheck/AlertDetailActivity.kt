package com.example.pulsecheck

import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView

/**
 * Shows full details of a single alert: date/time, map snippet, videos, contacts notified.
 * Opened by tapping a card in AlertHistoryAdapter.
 *
 * Note: The `code` query parameter from deep links is NOT validated in v1.
 * Detail is shown to anyone with the alert ID. Passcode validation is deferred to v2.
 */
class AlertDetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ALERT_ID = "extra_alert_id"
        private const val MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"
    }

    private var mapView: MapView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MapLibre must be initialized before any MapView is created
        MapLibre.getInstance(this)

        setContentView(R.layout.activity_alert_detail)

        val alertId = intent.getLongExtra(EXTRA_ALERT_ID, -1L)
        if (alertId == -1L) {
            Toast.makeText(this, "Alert not found", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        findViewById<View>(R.id.btnDetailBack).setOnClickListener { finish() }
        AnimationHelper.animateButton(findViewById(R.id.btnDetailBack))

        loadAlertDetail(alertId)
    }

    private fun loadAlertDetail(alertId: Long) {
        lifecycleScope.launch(Dispatchers.IO) {
            val historyDb = AlertHistoryDatabaseHelper(this@AlertDetailActivity)
            val result = historyDb.getAlertWithVideos(alertId)
            historyDb.close()

            withContext(Dispatchers.Main) {
                if (result == null) {
                    Toast.makeText(this@AlertDetailActivity, "Alert not found", Toast.LENGTH_SHORT).show()
                    finish()
                    return@withContext
                }

                val alert = result.alert
                val videos = result.videos

                // Populate info fields
                findViewById<TextView>(R.id.tvDetailDate).text =
                    "${alert.getDateDisplay()} ${alert.getTimeDisplay()}"
                findViewById<TextView>(R.id.tvDetailTrigger).text =
                    "Trigger: ${alert.getTriggerType()}"
                findViewById<TextView>(R.id.tvDetailLocation).text =
                    "Location: ${alert.getLocation()}"
                findViewById<TextView>(R.id.tvDetailContacts).text =
                    "${alert.getContactsSent()} contact(s) notified"

                // Video list
                val tvVideos = findViewById<TextView>(R.id.tvDetailVideos)
                tvVideos.text = if (videos.isEmpty()) {
                    "No videos recorded"
                } else {
                    videos.joinToString("\n") { v ->
                        "• ${v.fileName} (${v.getFormattedDuration()})"
                    }
                }

                // Map snippet — parse location string "lat,lng"
                setupMapSnippet(alert.getLocation())

                // Animate detail card in
                AnimationHelper.slideUpFadeIn(tvVideos, 200)
            }
        }
    }

    private fun setupMapSnippet(locationStr: String) {
        val container = findViewById<FrameLayout>(R.id.mapSnippetContainer)
        val tvUnavailable = findViewById<TextView>(R.id.tvMapUnavailable)

        val parts = locationStr.split(",")
        if (parts.size < 2) {
            tvUnavailable.visibility = View.VISIBLE
            return
        }

        val lat = parts[0].trim().toDoubleOrNull()
        val lng = parts[1].trim().toDoubleOrNull()
        if (lat == null || lng == null) {
            tvUnavailable.visibility = View.VISIBLE
            return
        }

        // Build non-interactive map snippet
        val mv = MapView(this)
        container.addView(mv)
        mapView = mv
        mv.onCreate(null)
        mv.getMapAsync { map ->
            map.setStyle(MAP_STYLE) { _ ->
                // Style loaded — position camera
            }
            map.setStyle(MAP_STYLE)
            // Non-interactive — disable all gestures
            // Style load error fallback — show unavailable message
            map.uiSettings.setAllGesturesEnabled(false)
            map.uiSettings.isCompassEnabled = false
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(lat, lng))
                .zoom(14.0)
                .build()
            tvUnavailable.visibility = View.GONE
        }
    }

    override fun onStart()   { super.onStart();   mapView?.onStart() }
    override fun onResume()  { super.onResume();  mapView?.onResume() }
    override fun onPause()   { super.onPause();   mapView?.onPause() }
    override fun onStop()    { super.onStop();    mapView?.onStop() }
    override fun onLowMemory() { super.onLowMemory(); mapView?.onLowMemory() }
    override fun onDestroy() { super.onDestroy(); mapView?.onDestroy() }
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        mapView?.onSaveInstanceState(out)
    }
}
