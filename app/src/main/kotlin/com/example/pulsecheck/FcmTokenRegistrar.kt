package com.example.pulsecheck

import android.content.Context
import android.provider.Settings
import android.util.Log
import com.example.pulsecheck.api.client.NetworkHelper
import com.example.pulsecheck.api.client.RetrofitClient
import com.example.pulsecheck.api.client.SessionManager
import com.example.pulsecheck.api.services.FcmTokenRequest
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object FcmTokenRegistrar {
    fun register(context: Context) {
        val appContext = context.applicationContext
        if (!SessionManager.getInstance(appContext).isLoggedIn()) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            CoroutineScope(Dispatchers.IO).launch {
                val result = NetworkHelper.executeApiCall {
                    RetrofitClient.fcmService.register(FcmTokenRequest(
                        token,
                        Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
                    ))
                }
                if (result is NetworkHelper.ApiResult.Error) Log.w("FCM", "Token registration deferred: ${result.message}")
            }
        }.addOnFailureListener { Log.w("FCM", "Could not retrieve device token", it) }
    }
}
