package com.example.pulsecheck

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.MapLibreMap

class MapPinActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private var mapLibreMap: MapLibreMap? = null
    private val pins = mutableListOf<org.maplibre.android.annotations.Marker>()

    private lateinit var tvPinCount: TextView
    private lateinit var btnRecord: View
    private lateinit var btnGallery: LinearLayout
    private lateinit var btnMyLocation: ImageView

    companion object {
        private const val LOCATION_PERMISSION_REQUEST = 1001
        private const val MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MapLibre must be initialized before MapView is created
        MapLibre.getInstance(this)

        // Build the layout programmatically (MapLibre MapView is the base layer)
        val rootLayout = FrameLayout(this)
        setContentView(rootLayout)

        // ── Map View (full screen) ────────────────────────────────────────────
        mapView = MapView(this)
        rootLayout.addView(mapView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        mapView.onCreate(savedInstanceState)

        // ── Overlay UI ────────────────────────────────────────────────────────
        val overlay = layoutInflater.inflate(R.layout.activity_map_pin_overlay, rootLayout, false)
        rootLayout.addView(overlay)

        tvPinCount    = overlay.findViewById(R.id.tvPinCount)
        btnRecord     = overlay.findViewById(R.id.btnRecord)
        btnGallery    = overlay.findViewById(R.id.btnGallery)
        btnMyLocation = overlay.findViewById(R.id.btnMyLocation)

        // ── Map async setup ───────────────────────────────────────────────────
        mapView.getMapAsync { map ->
            mapLibreMap = map

            map.setStyle(MAP_STYLE)

            // Default camera: center of world
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(14.5995, 120.9842)) // Manila default
                .zoom(12.0)
                .build()

            // Long-press to drop a pin
            map.addOnMapLongClickListener { latLng ->
                dropPin(map, latLng)
                true
            }

            // Tap marker to remove
            map.setOnMarkerClickListener { marker ->
                marker.remove()
                pins.remove(marker)
                updatePinCount()
                true
            }

            // Fly to my location once map is ready
            flyToMyLocation(map)
        }

        // ── Button listeners ──────────────────────────────────────────────────
        btnRecord.setOnLongClickListener {
            startActivity(Intent(this, RecordVideoActivity::class.java))
            true
        }
        btnRecord.setOnClickListener {
            Toast.makeText(this, "Hold to start recording", Toast.LENGTH_SHORT).show()
        }

        btnGallery.setOnClickListener {
            startActivity(Intent(this, SharedGalleryActivity::class.java))
        }

        btnMyLocation.setOnClickListener {
            mapLibreMap?.let { flyToMyLocation(it) }
        }
    }

    private fun dropPin(map: MapLibreMap, latLng: LatLng) {
        val marker = map.addMarker(
            MarkerOptions()
                .position(latLng)
                .title("Pin ${pins.size + 1}")
                .snippet("${latLng.latitude.format(4)}, ${latLng.longitude.format(4)}")
        )
        if (marker != null) {
            pins.add(marker)
            updatePinCount()
            map.selectMarker(marker)
        }
        Toast.makeText(this, "📍 Pin dropped! Tap to remove.", Toast.LENGTH_SHORT).show()
    }

    private fun updatePinCount() {
        tvPinCount.text = "${pins.size} pin${if (pins.size != 1) "s" else ""}"
    }

    private fun flyToMyLocation(map: MapLibreMap) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                LOCATION_PERMISSION_REQUEST
            )
            return
        }
        val fusedClient = LocationServices.getFusedLocationProviderClient(this)
        fusedClient.lastLocation.addOnSuccessListener { location ->
            location?.let {
                map.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 16.0)
                )
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_REQUEST &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            mapLibreMap?.let { flyToMyLocation(it) }
        }
    }

    private fun Double.format(digits: Int) = "%.${digits}f".format(this)

    // ── MapLibre lifecycle callbacks (required) ───────────────────────────────
    override fun onStart()   { super.onStart();   mapView.onStart() }
    override fun onResume()  { super.onResume();  mapView.onResume() }
    override fun onPause()   { super.onPause();   mapView.onPause() }
    override fun onStop()    { super.onStop();    mapView.onStop() }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
    override fun onDestroy() { super.onDestroy(); mapView.onDestroy() }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mapView.onSaveInstanceState(outState)
    }
}
