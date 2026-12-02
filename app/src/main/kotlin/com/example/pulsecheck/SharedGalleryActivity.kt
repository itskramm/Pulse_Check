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
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

class SharedGalleryActivity : AppCompatActivity() {
    companion object { const val EXTRA_RECEIVED_MODE = "received_mode"; const val EXTRA_OWN_MODE = "own_mode" }
    private val ownMode by lazy { intent.getBooleanExtra(EXTRA_OWN_MODE, false) }
    private val receivedMode by lazy { intent.getBooleanExtra(EXTRA_RECEIVED_MODE, false) }
    private val importVideo = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importReceivedVideo(uri)
    }


    private lateinit var recyclerView: RecyclerView
    private lateinit var tvEmpty: View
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

        recyclerView.layoutManager = GridLayoutManager(this, 2).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int) =
                    if ((recyclerView.adapter as? GalleryAdapter)?.isHeading(position) == true) 2 else 1
            }
        }
        if (ownMode) {
            tvTitle.text = "Alert gallery"
            findViewById<TextView>(R.id.tvEmptyTitle).text = "No recordings yet"
            findViewById<TextView>(R.id.tvEmptyHint).text = "Recordings will appear here"
        }
        if (receivedMode) {
            tvTitle.text = "Received videos"
            findViewById<TextView>(R.id.tvEmptyTitle).text = "No received videos yet"
            findViewById<TextView>(R.id.tvEmptyHint).text = "Import a video shared with you"
            findViewById<View>(R.id.btnImportVideo).apply {
                visibility = View.VISIBLE
                setOnClickListener { importVideo.launch(arrayOf("video/*")) }
            }
        }

    }

    override fun onResume() {
        super.onResume()
        if (receivedMode) loadReceivedVideos() else loadSharedVideos()
    }

    private fun loadCloudVideos() {
        lifecycleScope.launch {
            try {
                val cloud = withContext(Dispatchers.IO) { CloudGallery.load(applicationContext, receivedMode) }
                val local = (recyclerView.adapter as? GalleryAdapter)?.videos.orEmpty()
                val existingUrls = local.mapNotNull { it.cloudUrl }.toSet()
                val videos = local + cloud.filter { it.cloudUrl !in existingUrls }
                recyclerView.adapter = GalleryAdapter(videos)
                tvEmpty.visibility = if (videos.isEmpty()) View.VISIBLE else View.GONE
                recyclerView.visibility = if (videos.isEmpty()) View.GONE else View.VISIBLE
            } catch (e: Exception) {
                Toast.makeText(this@SharedGalleryActivity, "Cloud gallery unavailable. Local recordings are still available.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadReceivedVideos() {
        val files = java.io.File(filesDir, "received_videos").listFiles()
            ?.filter { it.isFile && it.extension == "mp4" }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        val formatter = java.text.SimpleDateFormat("MMM d, yyyy HH:mm", java.util.Locale.getDefault())
        val videos = files.mapIndexed { index, file ->
            VideoRecord(
                id = index.toLong(),
                filePath = file.absolutePath,
                fileName = file.name,
                durationMs = 0L,
                fileSizeBytes = file.length(),
                recordedAt = formatter.format(java.util.Date(file.lastModified())),
                alertId = null,
                sessionId = null,
                isCompilation = false,
                segmentNumber = 0,
                sharedCount = 0,
                uploadedToCloud = false,
                cloudUrl = null,
                notes = null,
                isEncrypted = true,
                encryptionIV = null,
                viewableByUser = true
            )
        }
        tvTitle.text = "Received videos (${videos.size})"
        tvEmpty.visibility = if (videos.isEmpty()) View.VISIBLE else View.GONE
        recyclerView.visibility = if (videos.isEmpty()) View.GONE else View.VISIBLE
        recyclerView.adapter = GalleryAdapter(videos)
        loadCloudVideos()
    }

    private fun importReceivedVideo(uri: Uri) {
        Toast.makeText(this, "Importing video…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launchWhenStarted {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val dir = java.io.File(filesDir, "received_videos").apply { mkdirs() }
                    val file = java.io.File(dir, "Received_${System.currentTimeMillis()}.mp4")
                    try {
                        val input = contentResolver.openInputStream(uri) ?: error("Cannot open video")
                        input.use { source -> file.outputStream().use { source.copyTo(it) } }
                        require(file.length() > 0) { "Video is empty" }
                    } catch (e: Exception) { file.delete(); throw e }
                }
            }
            result.onSuccess { loadReceivedVideos() }.onFailure {
                Toast.makeText(this@SharedGalleryActivity, "Import failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun loadSharedVideos() {
        Thread {
            val db = VideoDatabaseHelper(this)
            val videos = if (ownMode) db.getAllVideos() else db.getSharedVideos()
            db.close()

            runOnUiThread {
                if (videos.isEmpty()) {
                    tvEmpty.visibility = View.VISIBLE
                    recyclerView.visibility = View.GONE
                } else {
                    tvEmpty.visibility = View.GONE
                    recyclerView.visibility = View.VISIBLE
                    
                    // Separate compilations from segments
                    val compilations = videos.filter { it.isCompilation }
                    val segments = videos.filter { !it.isCompilation }
                    val totalVideos = compilations.size + segments.size
                    
                    tvTitle.text = if (ownMode) {
                        "Alert gallery ($totalVideos videos)"
                    } else {
                        "Shared Videos ($totalVideos)"
                    }
                    
                    recyclerView.adapter = GalleryAdapter(videos)
                }
                if (ownMode) loadCloudVideos()
            }
        }.start()
    }

    private fun playClips(clips: List<VideoRecord>, start: Int) {
        val player = android.widget.VideoView(this)
        val controller = android.widget.MediaController(this)
        player.setMediaController(controller)
        controller.setAnchorView(player)
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Recorded clips")
            .setView(player)
            .apply { if (!receivedMode && clips.none { it.filePath.startsWith("http") }) setPositiveButton("Share compilation") { _, _ -> exportCompilation(clips) } }
            .setNegativeButton("Close", null)
            .create()
        var index = start
        fun playCurrent() {
            val path = clips[index].filePath
            val uri = if (path.startsWith("content://") || path.startsWith("http")) Uri.parse(path)
                else Uri.fromFile(java.io.File(path))
            if (path.startsWith(BuildConfig.API_BASE_URL + "/api/videos/")) {
                val token = com.example.pulsecheck.api.client.SessionManager.getInstance(this).getSessionToken().orEmpty()
                player.setVideoURI(uri, mapOf("X-Session-Token" to token))
            } else player.setVideoURI(uri)
            player.start()
        }
        player.setOnCompletionListener {
            if (++index < clips.size) playCurrent()
        }
        player.setOnErrorListener { _, _, _ ->
            Toast.makeText(this, "Unable to play this clip", Toast.LENGTH_SHORT).show()
            true
        }
        dialog.setOnDismissListener { player.stopPlayback() }
        dialog.show()
        playCurrent()
    }

    private fun exportCompilation(clips: List<VideoRecord>) {
        Toast.makeText(this, "Preparing compilation…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launchWhenStarted {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { VideoCompilation.create(applicationContext, clips) }
            }
            result.onSuccess { file ->
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    this@SharedGalleryActivity, "$packageName.fileprovider", file
                )
                val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(android.content.Intent.createChooser(share, "Share compilation"))
            }.onFailure {
                Toast.makeText(this@SharedGalleryActivity, "Could not compile clips: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ── Adapter ──────────────────────────────────────────────────────────────

    inner class GalleryAdapter(val videos: List<VideoRecord>) :
        RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private val rows: List<Any> = buildList {
            // Sort: compilations first, then segments
            val sorted = videos.sortedWith(compareByDescending<VideoRecord> { it.isCompilation }
                .thenByDescending { it.id })
            
            val groups = sorted.groupBy { video ->
                // Add special header for compilations
                if (video.isCompilation) {
                    "📹 Compilations"
                } else {
                    val formats = listOf("yyyy-MM-dd HH:mm:ss", "MMM d, yyyy HH:mm")
                    val date = formats.firstNotNullOfOrNull { pattern ->
                        try { java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).parse(video.recordedAt) }
                        catch (_: Exception) { null }
                    }
                    if (date == null) "🎥 Other recordings" else java.text.SimpleDateFormat("MMMM d, yyyy", java.util.Locale.getDefault()).format(date)
                }
            }
            groups.forEach { (date, items) -> add(date); addAll(items) }
        }
        fun isHeading(position: Int) = rows[position] is String
        override fun getItemViewType(position: Int) = if (isHeading(position)) 0 else 1
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            if (viewType == 0) {
                val heading = TextView(parent.context).apply {
                    setTextColor(getColor(R.color.pulse_text_primary))
                    textSize = 16f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    val density = resources.displayMetrics.density
                    setPadding((10 * density).toInt(), (20 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
                }
                return object : RecyclerView.ViewHolder(heading) {}
            }
            return GalleryViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_shared_video, parent, false))
        }
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val row = rows[position]
            if (row is String) { (holder.itemView as TextView).text = row; return }
            val video = row as VideoRecord
            val card = holder as GalleryViewHolder
            
            // Show compilation badge
            if (video.isCompilation) {
                card.tvName.text = "📹 ${video.fileName}"
                card.tvDuration.text = "${video.durationMs / 1000}s compilation"
                card.tvDuration.setTextColor(getColor(R.color.pulse_primary))
            } else {
                card.tvName.text = video.fileName
                card.tvDuration.text = if (video.durationMs > 0) "${video.durationMs / 1000}s" else ""
                card.tvDuration.setTextColor(getColor(R.color.pulse_text_hint))
            }
            
            card.tvDate.text = video.recordedAt
            val source: Any = if (video.filePath.startsWith("content://") || video.filePath.startsWith("http"))
                Uri.parse(video.filePath) else java.io.File(video.filePath)
            Glide.with(card.itemView.context).load(source).placeholder(android.R.drawable.ic_media_play)
                .centerCrop().into(card.ivThumbnail)
            card.itemView.setOnClickListener {
                val clips = video.notes?.takeIf { it.startsWith("alert:") }?.let { session ->
                    videos.filter { it.notes == session }.sortedBy { it.fileName }
                } ?: listOf(video)
                playClips(clips, clips.indexOf(video).coerceAtLeast(0))
            }
        }
        override fun getItemCount() = rows.size
        inner class GalleryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val ivThumbnail: ImageView = view.findViewById(R.id.ivThumbnail)
            val tvName: TextView = view.findViewById(R.id.tvVideoName)
            val tvDate: TextView = view.findViewById(R.id.tvVideoDate)
            val tvDuration: TextView = view.findViewById(R.id.tvDuration)
        }
    }
}
