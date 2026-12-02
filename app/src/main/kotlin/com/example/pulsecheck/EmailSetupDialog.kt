package com.example.pulsecheck

import android.text.InputType
import android.util.Patterns
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

object EmailSetupDialog {
    fun show(activity: AppCompatActivity) {
        val saved = try {
            SosEmailSender.getSenderEmail(activity) to SosEmailSender.getSenderPassword(activity)
        } catch (e: Exception) {
            AlertDialog.Builder(activity).setTitle("Email settings unavailable")
                .setMessage("Could not unlock saved email credentials. Please try again after unlocking your device.")
                .setPositiveButton("OK", null).show()
            return
        }
        val email = EditText(activity).apply {
            hint = "Gmail address"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setText(saved.first)
        }
        val password = EditText(activity).apply {
            hint = "Google App Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(saved.second)
        }
        val status = TextView(activity).apply {
            text = if (saved.first.isNotBlank() && saved.second.isNotBlank()) "Configured. Send a test to verify delivery."
            else "Not configured. Use a Google App Password, not your account password."
        }
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
            addView(status)
            addView(email)
            addView(password)
        }
        fun credentials(): Pair<String, String>? {
            val address = email.text.toString().trim()
            val secret = password.text.toString().filterNot { it.isWhitespace() }
            if (!Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
                email.error = "Enter a valid email address"
                return null
            }
            if (secret.length != 16 || !secret.all { it.isLetter() }) {
                password.error = "Enter the 16-letter Google App Password"
                return null
            }
            return address to secret
        }
        val dialog = AlertDialog.Builder(activity).setTitle("SOS email setup")
            .setView(content).setPositiveButton("Save", null)
            .setNeutralButton("Send test to myself", null).setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val (address, secret) = credentials() ?: return@setOnClickListener
                try {
                    SosEmailSender.saveSenderCredentials(activity, address, secret)
                    dialog.dismiss()
                } catch (e: Exception) {
                    status.text = "Could not securely save email settings. Please try again."
                }
            }
            val test = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
            test.setOnClickListener {
                val (address, secret) = credentials() ?: return@setOnClickListener
                test.isEnabled = false
                status.text = "Sending test to $address…"
                SosEmailSender.sendTestEmail(address, secret, object : SosEmailSender.EmailCallback {
                    override fun onSuccess(sentCount: Int) {
                        if (!dialog.isShowing) return
                        test.isEnabled = true
                        status.text = "Test sent. Check your inbox, then tap Save."
                    }
                    override fun onFailure(error: String) {
                        if (!dialog.isShowing) return
                        test.isEnabled = true
                        status.text = error
                    }
                })
            }
        }
        dialog.show()
    }
}
