package com.example.pulsecheck

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Notification : AppCompatActivity() {

    private lateinit var notifDb: NotificationDatabaseHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_notification)

        notifDb = NotificationDatabaseHelper(this)

        findViewById<ImageView>(R.id.btnBack)?.setOnClickListener { finish() }
        findViewById<TextView>(R.id.btnDeleteAll)?.setOnClickListener { confirmDeleteAll() }

        // Entry animations
        AnimationHelper.slideDownFadeIn(findViewById(R.id.tvNotificationsTitle), 0)
        AnimationHelper.slideUpFadeIn(findViewById(R.id.rvNotifications), 100)

        loadNotifications()
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { notifDb.syncWithServer() }
            loadNotifications()
        }
    }

    private fun loadNotifications() {
        val rv = findViewById<RecyclerView>(R.id.rvNotifications)
        val tvEmpty = findViewById<TextView>(R.id.tvNotifEmpty)
        val items = notifDb.getAll()

        if (items.isEmpty()) {
            tvEmpty?.visibility = View.VISIBLE
            rv?.visibility = View.GONE
            return
        }

        tvEmpty?.visibility = View.GONE
        rv?.visibility = View.VISIBLE
        rv?.layoutManager = LinearLayoutManager(this)
        rv?.adapter = NotificationAdapter(items) { item ->
            // "View Live Location" tapped — open ContactMapViewActivity
            if (item.senderId.isNotBlank()) {
                startActivity(
                    Intent(this, ContactMapViewActivity::class.java)
                        .putExtra(ContactMapViewActivity.EXTRA_USER_ID, item.senderId)
                )
            } else {
                Toast.makeText(this, "Location not available for this alert", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun confirmDeleteAll() {
        if (notifDb.getCount() == 0) {
            Toast.makeText(this, "No notifications to clear", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Clear Notifications")
            .setMessage("Delete all notifications?")
            .setPositiveButton("Delete All") { _, _ ->
                lifecycleScope.launch {
                    val cleared = withContext(Dispatchers.IO) { notifDb.clearAll() }
                    if (cleared) {
                        loadNotifications()
                        Toast.makeText(this@Notification, "All notifications cleared", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@Notification, "Couldn't clear synced notifications. Check your connection and try again.", Toast.LENGTH_LONG).show()
                    }
                }
            }.setNegativeButton("Cancel", null).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::notifDb.isInitialized) notifDb.close()
    }

    // ── Adapter ──────────────────────────────────────────────────────────────

    inner class NotificationAdapter(
        private val items: List<NotificationDatabaseHelper.NotificationItem>,
        private val onViewLocation: (NotificationDatabaseHelper.NotificationItem) -> Unit
    ) : RecyclerView.Adapter<NotificationAdapter.NotifViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NotifViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_notification, parent, false)
            return NotifViewHolder(view)
        }

        override fun onBindViewHolder(holder: NotifViewHolder, position: Int) {
            val item = items[position]
            val isSos = item.type == NotificationDatabaseHelper.TYPE_SOS_SENT ||
                        item.type == NotificationDatabaseHelper.TYPE_SOS_RECEIVED

            // Icon
            holder.ivIcon.setImageResource(
                if (isSos) R.drawable.heart else R.drawable.contacts
            )
            holder.ivIcon.setColorFilter(
                if (isSos) getColor(R.color.pulse_primary)
                else getColor(R.color.pulse_primary)
            )

            holder.tvMessage.text = item.message
            holder.tvTime.text = item.time

            // Show "View Live Location" button only for SOS notifications with a sender
            if (isSos && item.senderId.isNotBlank()) {
                holder.btnViewLocation.visibility = View.VISIBLE
                holder.btnViewLocation.setOnClickListener { onViewLocation(item) }
                AnimationHelper.animateButton(holder.btnViewLocation)
            } else {
                holder.btnViewLocation.visibility = View.GONE
            }

            AnimationHelper.staggerItem(holder.itemView, position)
        }

        override fun getItemCount() = items.size

        inner class NotifViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val ivIcon: ImageView       = view.findViewById(R.id.ivNotifIcon)
            val tvMessage: TextView     = view.findViewById(R.id.tvNotifMessage)
            val tvTime: TextView        = view.findViewById(R.id.tvNotifTime)
            val btnViewLocation: TextView = view.findViewById(R.id.btnViewLocation)
        }
    }
}
