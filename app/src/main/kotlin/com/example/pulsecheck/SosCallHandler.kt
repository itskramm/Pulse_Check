package com.example.pulsecheck

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telephony.TelephonyManager
import android.util.Log
import java.util.*

/**
 * Handles automated SOS calls with voice message playback.
 * Monitors call state and plays emergency message when contact answers.
 */
class SosCallHandler(
    private val context: Context,
    private val senderName: String,
    private val locationText: String
) {
    
    private var tts: TextToSpeech? = null
    private var audioManager: AudioManager? = null
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var isReady = false
    
    init {
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        initializeTTS()
    }
    
    private fun initializeTTS() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setSpeechRate(0.9f) // Slightly slower for clarity
                tts?.setPitch(1.0f)
                isReady = true
                Log.d("SosCallHandler", "TTS initialized successfully")
            } else {
                Log.e("SosCallHandler", "TTS initialization failed")
            }
        }
        
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                Log.d("SosCallHandler", "Voice message started")
            }
            
            override fun onDone(utteranceId: String?) {
                Log.d("SosCallHandler", "Voice message completed")
                restoreAudioMode()
            }
            
            override fun onError(utteranceId: String?) {
                Log.e("SosCallHandler", "Voice message error")
                restoreAudioMode()
            }
        })
    }
    
    /**
     * Play emergency voice message during active call.
     * Should be called when call state changes to OFFHOOK (call connected).
     * Implements retry logic if TTS is not ready yet.
     */
    fun playEmergencyMessage(retriesRemaining: Int = 5) {
        if (!isReady) {
            if (retriesRemaining > 0) {
                Log.w("SosCallHandler", "TTS not ready, retrying... ($retriesRemaining attempts left)")
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    playEmergencyMessage(retriesRemaining - 1)
                }, 1000)
            } else {
                Log.e("SosCallHandler", "TTS failed to initialize after retries - no message played!")
            }
            return
        }
        
        // Switch audio to call mode
        previousAudioMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        audioManager?.mode = AudioManager.MODE_IN_CALL
        
        // Build emergency message
        val message = buildEmergencyMessage()
        
        // Speak message through phone call
        val params = Bundle()
        params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_VOICE_CALL)
        
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, params, "SOS_MESSAGE")
        
        Log.d("SosCallHandler", "Playing emergency message: $message")
    }
    
    private fun buildEmergencyMessage(): String {
        return "This is an automated emergency alert from $senderName. " +
               "I need immediate help. " +
               "My current location is: $locationText. " +
               "Please respond to this emergency. " +
               "I repeat, this is an emergency alert from $senderName."
    }
    
    private fun restoreAudioMode() {
        audioManager?.mode = previousAudioMode
    }
    
    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        restoreAudioMode()
        Log.d("SosCallHandler", "SOS Call Handler shut down")
    }
    
    companion object {
        /**
         * Check if call is currently active (OFFHOOK state).
         */
        fun isCallActive(context: Context): Boolean {
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            return telephonyManager?.callState == TelephonyManager.CALL_STATE_OFFHOOK
        }
    }
}
