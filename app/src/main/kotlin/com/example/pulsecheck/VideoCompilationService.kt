package com.example.pulsecheck

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Service for automatically compiling 5-second video segments into one video
 * 
 * Features:
 * - Compiles all segments from a SOS session
 * - Runs on background thread
 * - Saves compilation to gallery + database
 * - Handles errors gracefully (segments still accessible if compilation fails)
 * 
 * Usage:
 * val result = VideoCompilationService.compileSessionVideos(context, sessionId)
 * result.onSuccess { file -> 
 *     // Compilation saved at: file.absolutePath
 * }
 */
object VideoCompilationService {
    
    private const val TAG = "VideoCompilation"
    
    /**
     * Compile all video segments from a SOS session into one video
     * 
     * @param context Application context
     * @param sessionId The SOS session identifier
     * @return Result with compiled video file on success, or exception on failure
     */
    suspend fun compileSessionVideos(context: Context, sessionId: String): Result<File> = withContext(Dispatchers.IO) {
        Log.d(TAG, "Starting compilation for session: $sessionId")
        
        try {
            // Step 1: Get all segments for this session
            val segments = getSessionSegments(context, sessionId)
            
            if (segments.isEmpty()) {
                Log.w(TAG, "No segments found for session $sessionId")
                return@withContext Result.failure(IllegalStateException("No video segments to compile"))
            }
            
            if (segments.size == 1) {
                Log.d(TAG, "Only 1 segment found, marking it as compilation")
                return@withContext handleSingleSegment(context, segments.first(), sessionId)
            }
            
            Log.d(TAG, "Found ${segments.size} segments to compile")
            
            // Step 2: Check if compilation already exists
            val videoDb = VideoDatabaseHelper(context)
            if (videoDb.hasCompilation(sessionId)) {
                val existing = videoDb.getSessionCompilation(sessionId)
                videoDb.close()
                Log.d(TAG, "Compilation already exists for session $sessionId")
                return@withContext Result.success(File(existing!!.filePath))
            }
            videoDb.close()
            
            // Step 3: Merge segments using VideoCompilation
            val compiledFile = VideoCompilation.create(context, segments)
            Log.d(TAG, "✅ Compilation created: ${compiledFile.absolutePath}")
            
            // Step 4: Save compilation to database
            val compilationId = saveCompilationToDatabase(context, compiledFile, sessionId, segments)
            
            if (compilationId > 0) {
                Log.d(TAG, "✅ Compilation saved to database (ID: $compilationId)")
                if (!SessionManager(context).shouldKeepIndividualClips()) {
                    cleanupCompiledSegments(context, compiledFile, segments)
                }
                Result.success(compiledFile)
            } else {
                Log.e(TAG, "Failed to save compilation to database")
                Result.failure(Exception("Compilation created but failed to save to database"))
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Compilation failed for session $sessionId", e)
            Result.failure(e)
        }
    }
    
    internal fun deleteCompiledSegment(original: File, replacement: File): Boolean =
        replacement.isFile && replacement.length() > 0 &&
            original.canonicalPath != replacement.canonicalPath && original.delete()

    private fun cleanupCompiledSegments(context: Context, compiledFile: File, segments: List<VideoRecord>) {
        // Keep evidence unless the replacement is present and nonempty.
        if (!compiledFile.isFile || compiledFile.length() == 0L) return
        val db = VideoDatabaseHelper(context)
        try {
            segments.forEach { segment ->
                try {
                    if (segment.filePath.startsWith("content://")) {
                        val deleted = context.contentResolver.delete(android.net.Uri.parse(segment.filePath), null, null)
                        if (deleted > 0) db.deleteVideo(segment.id)
                    } else {
                        val original = File(segment.filePath)
                        if (deleteCompiledSegment(original, compiledFile)) {
                            db.deleteVideo(segment.id)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not clean up compiled segment ${segment.id}", e)
                }
            }
        } finally {
            db.close()
        }
    }

    /**
     * Get all segments for a session, sorted by segment number
     */
    private fun getSessionSegments(context: Context, sessionId: String): List<VideoRecord> {
        val videoDb = VideoDatabaseHelper(context)
        val segments = videoDb.getSessionSegments(sessionId)
        videoDb.close()
        return segments
    }
    
    /**
     * Handle case where only 1 segment exists
     * Mark it as compilation (no merge needed)
     */
    private fun handleSingleSegment(context: Context, segment: VideoRecord, sessionId: String): Result<File> {
        return try {
            val videoDb = VideoDatabaseHelper(context)
            
            // Update the segment to mark it as compilation using Room-based method
            videoDb.markSegmentAsCompilation(segment.id)
            videoDb.close()
            
            Log.d(TAG, "Marked single segment as compilation")
            Result.success(File(segment.filePath))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to mark segment as compilation", e)
            Result.failure(e)
        }
    }
    
    /**
     * Save compilation metadata to database
     * 
     * @param compiledFile The compiled video file
     * @param sessionId The SOS session identifier
     * @param segments The original segments that were compiled
     * @return Video record ID, or -1 on failure
     */
    private fun saveCompilationToDatabase(
        context: Context,
        compiledFile: File,
        sessionId: String,
        segments: List<VideoRecord>
    ): Long {
        return try {
            val videoDb = VideoDatabaseHelper(context)
            
            // Calculate total duration from segments
            val totalDurationMs = segments.sumOf { it.durationMs }
            
            // Get duration from compiled file (more accurate)
            val actualDurationMs = android.media.MediaMetadataRetriever().let { retriever ->
                try {
                    retriever.setDataSource(compiledFile.absolutePath)
                    retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() 
                        ?: totalDurationMs
                } catch (e: Exception) {
                    Log.w(TAG, "Could not get duration from compiled file, using sum of segments")
                    totalDurationMs
                } finally {
                    retriever.release()
                }
            }
            
            // Generate compilation filename
            val fileName = "SOS_COMPILATION_${sessionId}.mp4"
            
            // Save to database
            val id = videoDb.addVideo(
                filePath = compiledFile.absolutePath,
                fileName = fileName,
                durationMs = actualDurationMs,
                fileSizeBytes = compiledFile.length(),
                alertId = null,
                sessionId = sessionId,
                isCompilation = true,
                segmentNumber = 0,  // Compilations don't have segment numbers
                encryptionIV = null,
                viewableByUser = true  // Make visible in gallery
            )
            
            // Link to alert
            if (id > 0 && segments.isNotEmpty()) {
                val alertId = segments.first().notes?.substringAfter("alert:") ?: sessionId
                videoDb.linkVideoToAlert(id, alertId)
            }
            
            videoDb.close()
            
            Log.d(TAG, "Saved compilation to database: $fileName (Duration: ${actualDurationMs}ms, Size: ${compiledFile.length()} bytes)")
            id
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save compilation to database", e)
            -1L
        }
    }
    
    /**
     * Check if a session needs compilation
     * Returns true if:
     * - Session has 2+ segments
     * - No compilation exists yet
     */
    suspend fun needsCompilation(context: Context, sessionId: String): Boolean = withContext(Dispatchers.IO) {
        val videoDb = VideoDatabaseHelper(context)
        val hasCompilation = videoDb.hasCompilation(sessionId)
        val segmentCount = videoDb.getSessionSegments(sessionId).size
        videoDb.close()
        
        val needs = !hasCompilation && segmentCount >= 2
        Log.d(TAG, "Session $sessionId needs compilation: $needs (Segments: $segmentCount, Has compilation: $hasCompilation)")
        needs
    }
    
    /**
     * Get compilation status for a session
     */
    suspend fun getCompilationStatus(context: Context, sessionId: String): CompilationStatus = withContext(Dispatchers.IO) {
        val videoDb = VideoDatabaseHelper(context)
        val segments = videoDb.getSessionSegments(sessionId)
        val compilation = videoDb.getSessionCompilation(sessionId)
        videoDb.close()
        
        when {
            compilation != null -> CompilationStatus.Completed(compilation)
            segments.isEmpty() -> CompilationStatus.NoSegments
            segments.size == 1 -> CompilationStatus.SingleSegment(segments.first())
            else -> CompilationStatus.Pending(segments.size)
        }
    }
    
    /**
     * Compilation status for a session
     */
    sealed class CompilationStatus {
        data class Completed(val compilation: VideoRecord) : CompilationStatus()
        data class Pending(val segmentCount: Int) : CompilationStatus()
        data class SingleSegment(val segment: VideoRecord) : CompilationStatus()
        object NoSegments : CompilationStatus()
    }
}
