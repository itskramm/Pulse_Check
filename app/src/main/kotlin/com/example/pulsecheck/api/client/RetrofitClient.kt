package com.example.pulsecheck.api.client

import android.content.Context
import android.util.Log
import com.example.pulsecheck.api.services.*
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Retrofit client singleton for PulseCheck API
 * Production URL: https://pulsecheck-api.pulsecheck-mark.workers.dev
 * 
 * Optimizations:
 * - Connection pooling with keep-alive (10 max connections, 5 min keep-alive)
 * - Retry interceptor with exponential backoff (max 3 retries)
 * - Request/response correlation IDs for debugging
 * - Structured logging with request tracking
 */
object RetrofitClient {
    
    private const val TAG = "RetrofitClient"
    private const val BASE_URL = com.example.pulsecheck.BuildConfig.API_BASE_URL
    private const val CONNECT_TIMEOUT = 30L
    private const val READ_TIMEOUT = 60L
    private const val WRITE_TIMEOUT = 60L
    private const val MAX_RETRIES = 3
    private const val MAX_CONNECTIONS = 10
    private const val KEEP_ALIVE_DURATION = 5L // minutes
    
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
     * Build Retrofit instance with optimized OkHttp client
     */
    private fun buildRetrofit(): Retrofit {
        val client = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT, TimeUnit.SECONDS)
            // Connection pooling for better performance
            .connectionPool(ConnectionPool(MAX_CONNECTIONS, KEEP_ALIVE_DURATION, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            // Add interceptors in order
            .addInterceptor(createCorrelationIdInterceptor())
            .addInterceptor(createAuthInterceptor())
            .addInterceptor(createRetryInterceptor())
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
     * Correlation ID interceptor - adds unique ID to track request/response pairs
     */
    private fun createCorrelationIdInterceptor(): Interceptor {
        return Interceptor { chain ->
            val correlationId = UUID.randomUUID().toString()
            val request = chain.request().newBuilder()
                .addHeader("X-Correlation-ID", correlationId)
                .build()
            
            Log.d(TAG, "[$correlationId] → ${request.method} ${request.url}")
            
            val response = chain.proceed(request)
            
            Log.d(TAG, "[$correlationId] ← ${response.code} (${response.message})")
            
            response
        }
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
     * Retry interceptor - implements exponential backoff for transient failures
     * Retries on network failures and 5xx server errors, not on 4xx client errors
     */
    private fun createRetryInterceptor(): Interceptor {
        return Interceptor { chain ->
            val request = chain.request()
            var response = chain.proceed(request)
            var tryCount = 0
            
            while (!response.isSuccessful && tryCount < MAX_RETRIES) {
                val shouldRetry = when (response.code) {
                    in 500..599 -> true  // Server errors - retry
                    408 -> true          // Request timeout - retry
                    429 -> true          // Too many requests - retry
                    in 400..499 -> false // Client errors - don't retry
                    else -> false
                }
                
                if (!shouldRetry) {
                    break
                }
                
                tryCount++
                val delayMs = (1000L * (1 shl (tryCount - 1))).coerceAtMost(10000L) // exponential backoff, max 10s
                
                Log.w(TAG, "Request failed with ${response.code}, retry $tryCount/$MAX_RETRIES after ${delayMs}ms")
                
                response.close()
                Thread.sleep(delayMs)
                response = chain.proceed(request)
            }
            
            response
        }
    }
    
    /**
     * Logging interceptor for debugging (only in debug builds)
     */
    private fun createLoggingInterceptor(): HttpLoggingInterceptor {
        return HttpLoggingInterceptor { message ->
            Log.d(TAG, message)
        }.apply {
            level = if (isDebug) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.BASIC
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

    val fcmService: FcmApiService by lazy {
        getRetrofit().create(FcmApiService::class.java)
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
