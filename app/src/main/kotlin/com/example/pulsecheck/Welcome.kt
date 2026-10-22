package com.example.pulsecheck

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class Welcome : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_welcome)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val btnLogin  = findViewById<Button>(R.id.btnContinue)
        val btnSignup = findViewById<Button>(R.id.btn_create_account)

        // Entry animations
        AnimationHelper.slideDownFadeIn(findViewById(android.R.id.content), 0)
        AnimationHelper.scaleIn(btnLogin,  400)
        AnimationHelper.scaleIn(btnSignup, 520)

        // Button press animations
        AnimationHelper.animateButton(btnLogin)  { startActivity(Intent(this, Login::class.java)) }
        AnimationHelper.animateButton(btnSignup) { startActivity(Intent(this, Registration::class.java)) }
    }
}
