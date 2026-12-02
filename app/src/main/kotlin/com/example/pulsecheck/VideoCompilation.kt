package com.example.pulsecheck

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer

/** Joins compatible clips without re-encoding; incompatible clips are rejected. */
object VideoCompilation {
    fun create(context: Context, clips: List<VideoRecord>): File {
        require(clips.isNotEmpty())
        val directory = File(context.filesDir, "exports").apply { mkdirs() }
        val output = File(directory, "compilation_${System.currentTimeMillis()}.mp4")
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            var offsetUs = 0L
            var reference: List<MediaFormat>? = null
            var outputTracks = emptyList<Int>()
            clips.forEach { clip ->
                val extractor = MediaExtractor()
                try {
                    val path = clip.filePath
                    if (path.startsWith("content://")) extractor.setDataSource(context, Uri.parse(path), null)
                    else extractor.setDataSource(path)
                    val tracks = (0 until extractor.trackCount).filter {
                        val mime = extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty()
                        mime.startsWith("video/") || mime.startsWith("audio/")
                    }
                    require(tracks.isNotEmpty()) { "No playable tracks in ${clip.fileName}" }
                    val formats = tracks.map { extractor.getTrackFormat(it) }
                    if (reference == null) {
                        reference = formats
                        outputTracks = formats.map { muxer.addTrack(it) }
                        muxer.start()
                        started = true
                    } else {
                        val expected = reference!!
                        require(expected.size == formats.size && formats.indices.all { i ->
                            val a = expected[i]; val b = formats[i]
                            a.getString(MediaFormat.KEY_MIME) == b.getString(MediaFormat.KEY_MIME) &&
                                listOf(MediaFormat.KEY_WIDTH, MediaFormat.KEY_HEIGHT, MediaFormat.KEY_SAMPLE_RATE, MediaFormat.KEY_CHANNEL_COUNT).all { key ->
                                    a.containsKey(key) == b.containsKey(key) && (!a.containsKey(key) || a.getInteger(key) == b.getInteger(key))
                                }
                        }) { "Clips use incompatible video or audio formats" }
                    }
                    tracks.forEach { extractor.selectTrack(it) }
                    val buffer = ByteBuffer.allocate(8 * 1024 * 1024)
                    val info = MediaCodec.BufferInfo()
                    var lastTimeUs = 0L
                    while (true) {
                        buffer.clear()
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) break
                        val trackIndex = tracks.indexOf(extractor.sampleTrackIndex)
                        val timeUs = extractor.sampleTime.coerceAtLeast(0)
                        info.set(0, size, offsetUs + timeUs, extractor.sampleFlags)
                        muxer.writeSampleData(outputTracks[trackIndex], buffer, info)
                        lastTimeUs = maxOf(lastTimeUs, timeUs)
                        extractor.advance()
                    }
                    val durationUs = formats.mapNotNull { if (it.containsKey(MediaFormat.KEY_DURATION)) it.getLong(MediaFormat.KEY_DURATION) else null }.maxOrNull() ?: 0L
                    offsetUs += maxOf(durationUs, lastTimeUs + 1)
                } finally { extractor.release() }
            }
            muxer.stop()
            started = false
            return output
        } catch (e: Exception) {
            if (started) try { muxer.stop() } catch (_: Exception) { }
            output.delete()
            throw e
        } finally { muxer.release() }
    }
}
