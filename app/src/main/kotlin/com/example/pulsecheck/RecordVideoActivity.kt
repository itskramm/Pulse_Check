package com.example.pulsecheck

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.CountDownTimer
import android.provider.MediaStore
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.*

class RecordVideoActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var tvCountdown: TextView
    private lateinit var tvStatus: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnClose: ImageView

    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var countDownTimer: CountDownTimer? = null
    private var segmentCount = 0
    private var recordingActive = true
    private val sessionId = "record_${System.currentTimeMillis()}"

    companion object {
        private const val SEGMENT_DURATION_MS = 5000L // 5 seconds per segment (FIXED: was 15000L)
        private const val CAMERA_PERMISSION_REQUEST = 2001
        private const val FILENAME_FORMAT = "yyyy-MM-dd-HH-mm-ss-SSS"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_record_video)

        previewView  = findViewById(R.id.previewView)
        tvCountdown  = findViewById(R.id.tvCountdown)
        tvStatus     = findViewById(R.id.tvStatus)
        progressBar  = findViewById(R.id.progressBar)
        btnClose     = findViewById(R.id.btnClose)

        btnClose.setOnClickListener {
            stopRecording()
            finish()
        }

        if (allPermissionsGranted()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
                CAMERA_PERMISSION_REQUEST
            )
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(Quality.HD))
                .build()
            videoCapture = VideoCapture.withOutput(recorder)

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    videoCapture
                )
                // Start recording immediately
                startNextSegment()
            } catch (e: Exception) {
                Toast.makeText(this, "Camera failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun startNextSegment() {
        segmentCount++
        tvStatus.text = "Recording segment $segmentCount..."

        val name = "SOS_${SimpleDateFormat(FILENAME_FORMAT, Locale.US).format(System.currentTimeMillis())}_seg$segmentCount"
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/PulseCheck")
        }

        val mediaStoreOutput = MediaStoreOutputOptions.Builder(
            contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(contentValues).build()

        recording = videoCapture?.output
            ?.prepareRecording(this, mediaStoreOutput)
            ?.apply {
                if (ActivityCompat.checkSelfPermission(
                        this@RecordVideoActivity,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) withAudioEnabled()
            }
            ?.start(ContextCompat.getMainExecutor(this)) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> startCountdown()
                    is VideoRecordEvent.Finalize -> {
                        if (!event.hasError()) {
                            onSegmentSaved(name, event.outputResults.outputUri.toString())
                        }
                    }
                    else -> {}
                }
            }
    }

    private fun startCountdown() {
        progressBar.max = SEGMENT_DURATION_MS.toInt()
        progressBar.progress = 0

        countDownTimer = object : CountDownTimer(SEGMENT_DURATION_MS, 100) {
            override fun onTick(millisUntilFinished: Long) {
                val elapsed = SEGMENT_DURATION_MS - millisUntilFinished
                progressBar.progress = elapsed.toInt()
                tvCountdown.text = "${(millisUntilFinished / 1000) + 1}s"
            }
            override fun onFinish() {
                // Stop this segment, auto-restart next one
                recording?.stop()
            }
        }.start()
    }

    private fun onSegmentSaved(name: String, uri: String) {
        Toast.makeText(this, "✅ Segment $segmentCount saved", Toast.LENGTH_SHORT).show()

        // Upload to Supabase in background
        uploadToGallery(name, uri)

        // Auto-start next 5-second segment simultaneously
        if (recordingActive) startNextSegment()
    }

    private fun uploadToGallery(fileName: String, uri: String) {
        // Upload to Supabase storage so contacts can see it in SharedGalleryActivity
        val alertId = sessionId

        Thread {
            try {
                val db = VideoDatabaseHelper(this)
                val id = db.insertVideo(
                    fileName = fileName,
                    filePath = uri,
                    alertId = alertId,
                    durationMs = SEGMENT_DURATION_MS.toInt(),
                    isShared = true  // visible to contacts in gallery
                )
                db.close()
                
                if (id > 0) {
                    val sessionManager = SessionManager(applicationContext)
                    
                    // Check auto-upload setting before scheduling
                    if (!sessionManager.isAutoUploadEnabled()) {
                        runOnUiThread {
                            tvStatus.text = "Segment saved locally (auto-upload off)"
                        }
                        return@Thread
                    }
                    
                    // Schedule upload with WorkManager
                    VideoUploadScheduler.scheduleUpload(
                        context = applicationContext,
                        videoId = id,
                        sessionId = alertId,
                        filePath = uri,
                        wifiOnly = sessionManager.isWifiOnlyUpload()
                    )
                    
                    runOnUiThread {
                        tvStatus.text = "Segment queued for upload"
                    }
                } else {
                    runOnUiThread {
                        tvStatus.text = "Saved locally (upload failed)"
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvStatus.text = "Saved locally (upload failed)"
                }
            }
        }.start()
    }

    private fun stopRecording() {
        recordingActive = false
        countDownTimer?.cancel()
        recording?.stop()
        recording = null
    }

    private fun allPermissionsGranted() = arrayOf(
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO
    ).all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST && allPermissionsGranted()) {
            startCamera()
        } else {
            Toast.makeText(this, "Camera permission required", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopRecording()
    }
}
