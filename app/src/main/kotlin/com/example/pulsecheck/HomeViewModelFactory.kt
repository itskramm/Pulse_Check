package com.example.pulsecheck

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class HomeViewModelFactory(
    private val application: Application,
    private val sessionManager: SessionManager,
    private val dbHelper: ContactDatabaseHelper,
    private val historyDb: AlertHistoryDatabaseHelper
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
            return HomeViewModel(application, sessionManager, dbHelper, historyDb) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
