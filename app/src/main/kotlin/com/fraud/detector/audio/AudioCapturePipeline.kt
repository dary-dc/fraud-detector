package com.fraud.detector.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Captures 16 kHz mono PCM audio from the best available source for the active
 * call. On most stock devices live in-call audio is restricted to privileged
 * apps, so we fall back to the user-side mic — still useful for synthetic-voice
 * detection on the user's side and for picking up the caller through the
 * earpiece/loudspeaker.
 *
 * Emits raw PCM frames to [Stream.pcm] for downstream consumers.
 */
class AudioCapturePipeline(private val context: Context) {

    data class Stream(val pcm: SharedFlow<ShortArray>, val sampleRate: Int)

    private val running = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val emitter = MutableSharedFlow<ShortArray>(
        replay = 0,
        extraBufferCapacity = 64,
    )

    @SuppressLint("MissingPermission")
    fun start(): Stream {
        if (!running.compareAndSet(false, true)) return Stream(emitter, SAMPLE_RATE)
        check(hasRecordPermission()) { "RECORD_AUDIO not granted" }

        job = scope.launch {
            val record = openRecord() ?: run {
                Log.e(TAG, "Could not open AudioRecord")
                running.set(false)
                return@launch
            }
            val frame = ShortArray(FRAME_SAMPLES)
            try {
                record.startRecording()
                while (running.get()) {
                    val read = record.read(frame, 0, frame.size)
                    if (read > 0) {
                        emitter.tryEmit(frame.copyOf(read))
                    }
                }
            } finally {
                runCatching { record.stop() }
                record.release()
            }
        }
        return Stream(emitter, SAMPLE_RATE)
    }

    fun stop() {
        if (running.compareAndSet(true, false)) {
            job?.cancel()
            job = null
        }
    }

    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun openRecord(): AudioRecord? {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(FRAME_SAMPLES * 2)

        // Try the most useful sources first; VOICE_CALL is privileged but try anyway.
        for (source in arrayOf(
            MediaRecorder.AudioSource.VOICE_CALL,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
        )) {
            val rec = runCatching {
                AudioRecord(
                    source, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf,
                )
            }.getOrNull() ?: continue
            if (rec.state == AudioRecord.STATE_INITIALIZED) {
                Log.i(TAG, "AudioRecord opened with source=$source")
                return rec
            }
            rec.release()
        }
        return null
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val FRAME_SAMPLES = 1_600 // 100ms frames
        private const val TAG = "AudioPipeline"
    }
}
