package com.example.pulsecheck

import android.app.Application
import org.maplibre.android.MapLibre

class PulseCheckApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize MapLibre globally — apiKey is null (not required for OpenFreeMap tiles)
        MapLibre.getInstance(this)
        SupabaseClient.initialize(this)
    }
}
