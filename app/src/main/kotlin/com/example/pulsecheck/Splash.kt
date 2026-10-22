package com.example.pulsecheck

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate

class Splash : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val session = SessionManager(this)
        AppCompatDelegate.setDefaultNightMode(
            if (session.isDarkMode()) AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        // Animate logo + title on splash
        val heart = findViewById<ImageView>(R.id.heart_icon)
        val title = findViewById<TextView>(R.id.app_title)
        AnimationHelper.scaleIn(heart, 0)
        AnimationHelper.slideUpFadeIn(title, 300)

        Handler(Looper.getMainLooper()).postDelayed({
            val intent = when {
                session.isLoggedIn() -> Intent(this, home::class.java)
                session.isOnboardingDone() -> Intent(this, Welcome::class.java)
                else -> Intent(this, onboarding::class.java)
            }
            startActivity(intent)
            overridePendingTransition(R.anim.fade_in, R.anim.fade_out)
            finish()
        }, SPLASH_DURATION_MS)
    }

    companion object {
        private const val SPLASH_DURATION_MS = 2000L
    }
}
