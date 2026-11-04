package com.example.pulsecheck

import android.app.Application
import com.example.pulsecheck.api.client.RetrofitClient
import org.maplibre.android.MapLibre

class PulseCheckApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize MapLibre globally — apiKey is null (not required for OpenFreeMap tiles)
        MapLibre.getInstance(this)
        
        // Initialize Supabase
        SupabaseClient.initialize(this)
        
        // Initialize Retrofit API client
        RetrofitClient.initialize(this)
    }
}
