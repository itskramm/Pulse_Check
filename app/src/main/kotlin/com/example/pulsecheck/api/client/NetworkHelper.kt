package com.example.pulsecheck.api.client

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

/**
 * Network utility functions for API calls
 */
object NetworkHelper {
    
    private const val TAG = "NetworkHelper"
    
    /**
     * Check if device has internet connectivity
     */
    fun isNetworkAvailable(context: Context): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } else {
            @Suppress("DEPRECATION")
            val networkInfo = connectivityManager.activeNetworkInfo
            networkInfo?.isConnected == true
        }
    }
    
    /**
     * Execute API call with error handling and retry logic
     */
    suspend fun <T> executeApiCall(
        maxRetries: Int = 3,
        call: suspend () -> Response<T>
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        var lastException: Exception? = null
        
        repeat(maxRetries) { attempt ->
            try {
                val response = call()
                
                if (response.isSuccessful && response.body() != null) {
                    return@withContext ApiResult.Success(response.body()!!)
                } else {
                    val errorBody = response.errorBody()?.string()
                    val errorMessage = errorBody ?: "HTTP ${response.code()}: ${response.message()}"
                    Log.w(TAG, "API call failed: $errorMessage")
                    
                    // Don't retry client errors (4xx), only server errors (5xx)
                    if (response.code() in 400..499) {
                        return@withContext ApiResult.Error(errorMessage, response.code())
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "API call exception (attempt ${attempt + 1}/$maxRetries)", e)
                lastException = e
                
                // Wait before retry (exponential backoff)
                if (attempt < maxRetries - 1) {
                    kotlinx.coroutines.delay(1000L * (attempt + 1))
                }
            }
        }
        
        // All retries failed
        ApiResult.Error(
            lastException?.message ?: "Network request failed after $maxRetries attempts",
            null
        )
    }
    
    /**
     * API result wrapper
     */
    sealed class ApiResult<T> {
        data class Success<T>(val data: T) : ApiResult<T>()
        data class Error<T>(val message: String, val code: Int? = null) : ApiResult<T>()
    }
    
    /**
     * Get user-friendly error message
     */
    fun getErrorMessage(error: ApiResult.Error<*>): String {
        return when {
            error.code == 401 -> "Session expired. Please login again."
            error.code == 403 -> "Access denied."
            error.code == 404 -> "Resource not found."
            error.code in 500..599 -> "Server error. Please try again later."
            error.message.contains("timeout", ignoreCase = true) -> "Request timeout. Please check your connection."
            error.message.contains("unable to resolve host", ignoreCase = true) -> "No internet connection."
            else -> "Network error: ${error.message}"
        }
    }
}
