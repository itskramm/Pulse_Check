package com.example.pulsecheck

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class SharedGalleryActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var tvEmpty: TextView
    private lateinit var tvTitle: TextView
    private lateinit var btnBack: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_shared_gallery)

        recyclerView = findViewById(R.id.rvGallery)
        tvEmpty      = findViewById(R.id.tvEmpty)
        tvTitle      = findViewById(R.id.tvTitle)
        btnBack      = findViewById(R.id.btnBack)

        btnBack.setOnClickListener { finish() }

        recyclerView.layoutManager = GridLayoutManager(this, 2)

        loadSharedVideos()
    }

    private fun loadSharedVideos() {
        Thread {
            val db = VideoDatabaseHelper(this)
            val videos = db.getSharedVideos()  // only videos marked as shared

            runOnUiThread {
                if (videos.isEmpty()) {
                    tvEmpty.visibility = View.VISIBLE
                    recyclerView.visibility = View.GONE
                } else {
                    tvEmpty.visibility = View.GONE
                    recyclerView.visibility = View.VISIBLE
                    tvTitle.text = "Shared Videos (${videos.size})"
                    recyclerView.adapter = GalleryAdapter(videos)
                }
            }
        }.start()
    }

    // ── Adapter ──────────────────────────────────────────────────────────────

    inner class GalleryAdapter(private val videos: List<VideoRecord>) :
        RecyclerView.Adapter<GalleryAdapter.GalleryViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GalleryViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_shared_video, parent, false)
            return GalleryViewHolder(view)
        }

        override fun onBindViewHolder(holder: GalleryViewHolder, position: Int) {
            val video = videos[position]

            holder.tvName.text = "Segment ${position + 1}"
            holder.tvDate.text = video.recordedAt ?: "Unknown date"
            holder.tvDuration.text = "${(video.durationMs ?: 5000) / 1000}s"

            // Load video thumbnail via Glide
            Glide.with(holder.itemView.context)
                .load(Uri.parse(video.filePath))
                .placeholder(android.R.drawable.ic_media_play)
                .centerCrop()
                .into(holder.ivThumbnail)

            holder.itemView.setOnClickListener {
                Toast.makeText(
                    this@SharedGalleryActivity,
                    "Playing: ${video.fileName}",
                    Toast.LENGTH_SHORT
                ).show()
                // TODO: open VideoPlayerActivity(video.filePath)
            }
        }

        override fun getItemCount() = videos.size

        inner class GalleryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val ivThumbnail: ImageView = view.findViewById(R.id.ivThumbnail)
            val tvName: TextView       = view.findViewById(R.id.tvVideoName)
            val tvDate: TextView       = view.findViewById(R.id.tvVideoDate)
            val tvDuration: TextView   = view.findViewById(R.id.tvDuration)
        }
    }
}
