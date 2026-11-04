package com.example.pulsecheck.api.client

import android.content.Context
import com.example.pulsecheck.api.services.*
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Retrofit client singleton for PulseCheck API
 * Production URL: https://pulsecheck-api.pulsecheck-mark.workers.dev
 */
object RetrofitClient {
    
    private const val BASE_URL = "https://pulsecheck-api.pulsecheck-mark.workers.dev"
    private const val CONNECT_TIMEOUT = 30L
    private const val READ_TIMEOUT = 30L
    private const val WRITE_TIMEOUT = 30L
    
    @Volatile
    private var retrofit: Retrofit? = null
    
    @Volatile
    private var sessionManager: SessionManager? = null
    
    @Volatile
    private var isDebug: Boolean = false
    
    /**
     * Initialize the client with application context
     * Call this from Application.onCreate()
     */
    fun initialize(context: Context) {
        sessionManager = SessionManager.getInstance(context)
        // Detect debug mode from application info
        isDebug = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }
    
    /**
     * Get configured Retrofit instance
     */
    private fun getRetrofit(): Retrofit {
        return retrofit ?: synchronized(this) {
            retrofit ?: buildRetrofit().also { retrofit = it }
        }
    }
    
    /**
     * Build Retrofit instance with OkHttp client
     */
    private fun buildRetrofit(): Retrofit {
        val client = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT, TimeUnit.SECONDS)
            .addInterceptor(createAuthInterceptor())
            .apply {
                if (isDebug) {
                    addInterceptor(createLoggingInterceptor())
                }
            }
            .build()
        
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }
    
    /**
     * Authentication interceptor - adds session token to headers
     */
    private fun createAuthInterceptor(): Interceptor {
        return Interceptor { chain ->
            val requestBuilder = chain.request().newBuilder()
            
            // Add session token if available
            sessionManager?.getSessionToken()?.let { token ->
                requestBuilder.addHeader("X-Session-Token", token)
            }
            
            // Add standard headers
            requestBuilder
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
            
            chain.proceed(requestBuilder.build())
        }
    }
    
    /**
     * Logging interceptor for debugging (only in debug builds)
     */
    private fun createLoggingInterceptor(): HttpLoggingInterceptor {
        return HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
    }
    
    /**
     * Reset the client (useful after logout or configuration change)
     */
    fun reset() {
        synchronized(this) {
            retrofit = null
        }
    }
    
    // ========== Service Instances ==========
    
    val userService: UserApiService by lazy {
        getRetrofit().create(UserApiService::class.java)
    }
    
    val contactService: ContactApiService by lazy {
        getRetrofit().create(ContactApiService::class.java)
    }
    
    val notificationService: NotificationApiService by lazy {
        getRetrofit().create(NotificationApiService::class.java)
    }
    
    val alertService: AlertApiService by lazy {
        getRetrofit().create(AlertApiService::class.java)
    }
    
    val videoService: VideoApiService by lazy {
        getRetrofit().create(VideoApiService::class.java)
    }
    
    val locationService: LocationApiService by lazy {
        getRetrofit().create(LocationApiService::class.java)
    }
}
