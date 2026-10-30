package com.example.pulsecheck

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log

/**
 * Monitors phone call state to play emergency message when contact answers.
 * Registers dynamically when SOS auto-call starts, unregisters when done.
 */
class SosPhoneStateReceiver : BroadcastReceiver() {
    
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        
        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                // Outgoing call is ringing
                val phoneNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                Log.d("SosPhoneState", "Call ringing: $phoneNumber")
            }
            
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                // Call connected (contact answered)
                Log.d("SosPhoneState", "Call connected - playing emergency message")
                
                // Retrieve SOS call handler from shared preferences or singleton
                val prefs = context.getSharedPreferences("sos_call_state", Context.MODE_PRIVATE)
                val senderName = prefs.getString("sender_name", "unknown user") ?: "unknown user"
                val locationText = prefs.getString("location_text", "unknown location") ?: "unknown location"
                
                // Play emergency message after 1 second delay (ensure audio routing is ready)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    val callHandler = SosCallHandler(context, senderName, locationText)
                    callHandler.playEmergencyMessage()
                    
                    // Cleanup after 20 seconds (message should complete by then)
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        callHandler.shutdown()
                    }, 20_000L)
                }, 1_000L)
            }
            
            TelephonyManager.EXTRA_STATE_IDLE -> {
                // Call ended
                Log.d("SosPhoneState", "Call ended")
            }
        }
    }
    
    companion object {
        /**
         * Save SOS context to shared preferences for the receiver.
         */
        fun saveSosContext(context: Context, senderName: String, locationText: String) {
            context.getSharedPreferences("sos_call_state", Context.MODE_PRIVATE)
                .edit()
                .putString("sender_name", senderName)
                .putString("location_text", locationText)
                .apply()
        }
        
        /**
         * Clear SOS context when auto-calling is done.
         */
        fun clearSosContext(context: Context) {
            context.getSharedPreferences("sos_call_state", Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }
}
