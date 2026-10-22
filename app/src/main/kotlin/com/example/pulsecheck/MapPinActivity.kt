package com.example.pulsecheck

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions

class MapPinActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var googleMap: GoogleMap
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val pins = mutableListOf<Marker>()
    private lateinit var tvPinCount: TextView
    private lateinit var btnRecord: View
    private lateinit var btnGallery: LinearLayout
    private lateinit var btnMyLocation: ImageView

    companion object {
        private const val LOCATION_PERMISSION_REQUEST = 1001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_map_pin)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        tvPinCount    = findViewById(R.id.tvPinCount)
        btnRecord     = findViewById(R.id.btnRecord)
        btnGallery    = findViewById(R.id.btnGallery)
        btnMyLocation = findViewById(R.id.btnMyLocation)

        val mapFragment = supportFragmentManager
            .findFragmentById(R.id.mapFragment) as SupportMapFragment
        mapFragment.getMapAsync(this)

        // Hold-to-record button — records a 5-second video simultaneously
        btnRecord.setOnLongClickListener {
            startActivity(Intent(this, RecordVideoActivity::class.java))
            true
        }
        btnRecord.setOnClickListener {
            Toast.makeText(this, "Hold to start recording", Toast.LENGTH_SHORT).show()
        }

        // Open shared gallery
        btnGallery.setOnClickListener {
            startActivity(Intent(this, SharedGalleryActivity::class.java))
        }

        // Fly to my location
        btnMyLocation.setOnClickListener { flyToMyLocation() }
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        googleMap.uiSettings.isZoomControlsEnabled = false
        googleMap.uiSettings.isCompassEnabled = true

        enableMyLocation()

        // Long-press anywhere on the map to drop a pin
        googleMap.setOnMapLongClickListener { latLng ->
            dropPin(latLng)
        }

        // Tap existing pin to remove it
        googleMap.setOnMarkerClickListener { marker ->
            marker.remove()
            pins.remove(marker)
            updatePinCount()
            true
        }

        flyToMyLocation()
    }

    private fun dropPin(latLng: LatLng) {
        val marker = googleMap.addMarker(
            MarkerOptions()
                .position(latLng)
                .title("Pin ${pins.size + 1}")
                .snippet("${latLng.latitude.format(4)}, ${latLng.longitude.format(4)}")
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED))
                .draggable(true)
        )
        marker?.let {
            pins.add(it)
            updatePinCount()
            it.showInfoWindow()
        }
        Toast.makeText(this, "Pin dropped! Tap to remove.", Toast.LENGTH_SHORT).show()
    }

    private fun updatePinCount() {
        tvPinCount.text = "${pins.size} pin${if (pins.size != 1) "s" else ""}"
    }

    private fun flyToMyLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                LOCATION_PERMISSION_REQUEST
            )
            return
        }
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            location?.let {
                val latLng = LatLng(it.latitude, it.longitude)
                googleMap.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(latLng, 16f)
                )
            }
        }
    }

    private fun enableMyLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED) {
            googleMap.isMyLocationEnabled = true
            googleMap.uiSettings.isMyLocationButtonEnabled = false // using custom button
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_REQUEST &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            enableMyLocation()
            flyToMyLocation()
        }
    }

    private fun Double.format(digits: Int) = "%.${digits}f".format(this)
}
