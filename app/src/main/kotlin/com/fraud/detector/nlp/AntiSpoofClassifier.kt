package com.fraud.detector.nlp

import android.content.Context
import android.util.Log
import com.fraud.detector.decision.Signal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.flow
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Synthetic-voice / deepfake detector. Looks for an installed TFLite model at
 * `filesDir/anti_spoof.tflite`; if absent, [observe] silently emits nothing.
 *
 * Inference contract (when a model is present):
 *  - Input:  float32[1, WINDOW_SAMPLES] of mono PCM in [-1, 1]
 *  - Output: float32[1, 1] in [0, 1] — probability of synthetic speech
 *
 * The window is built from incoming PCM frames. Above [emitThreshold] we emit
 * a [Signal.Kind.SYNTHETIC_VOICE] signal (capped to one per cooldown).
 *
 * Note (2026-05-16): no model is shipped and none is planned in the near
 * term — see FEATURE_BACKLOG.md entry #5 for the ROI / risk analysis. The
 * scaffolding stays so a future telephone-band-calibrated model can be
 * dropped in without code changes.
 */
class AntiSpoofClassifier(private val context: Context) {

    private var interpreter: Interpreter? = null
    private val window = ShortArray(WINDOW_SAMPLES)
    private var windowFill = 0
    private var lastEmitMs = 0L

    fun observe(pcm: SharedFlow<ShortArray>): Flow<Signal> = flow {
        val tflite = ensureModel() ?: return@flow

        pcm.collect { frame ->
            appendToWindow(frame)
            if (windowFill < WINDOW_SAMPLES) return@collect

            val prob = runInference(tflite)
            val now = System.currentTimeMillis()
            if (prob >= EMIT_THRESHOLD && now - lastEmitMs > COOLDOWN_MS) {
                lastEmitMs = now
                emit(
                    Signal(
                        source = Signal.Source.AUDIO,
                        kind = Signal.Kind.SYNTHETIC_VOICE,
                        weight = (40 + 30 * (prob - EMIT_THRESHOLD) / (1f - EMIT_THRESHOLD)).toInt(),
                        message = "Possible synthetic voice (p=${"%.2f".format(prob)})",
                    )
                )
            }
        }
    }

    @Synchronized
    private fun ensureModel(): Interpreter? {
        interpreter?.let { return it }
        val file = File(context.filesDir, "anti_spoof.tflite")
        if (!file.exists()) {
            Log.i(TAG, "No anti-spoof model at $file; detector disabled")
            return null
        }
        return runCatching { Interpreter(file).also { interpreter = it } }
            .onFailure { Log.e(TAG, "Failed to load anti-spoof model", it) }
            .getOrNull()
    }

    private fun appendToWindow(frame: ShortArray) {
        var i = 0
        while (i < frame.size) {
            val space = WINDOW_SAMPLES - windowFill
            val take = minOf(space, frame.size - i)
            System.arraycopy(frame, i, window, windowFill, take)
            windowFill += take
            i += take
            if (windowFill == WINDOW_SAMPLES) {
                // Slide by half the window for the next inference.
                System.arraycopy(window, WINDOW_SAMPLES / 2, window, 0, WINDOW_SAMPLES / 2)
                windowFill = WINDOW_SAMPLES / 2
            }
        }
    }

    private fun runInference(tflite: Interpreter): Float {
        val input = ByteBuffer.allocateDirect(WINDOW_SAMPLES * 4).order(ByteOrder.nativeOrder())
        for (s in window) input.putFloat(s / 32_768f)
        input.rewind()
        val output = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        tflite.run(input, output)
        output.rewind()
        return output.float
    }

    fun close() {
        interpreter?.close()
        interpreter = null
    }

    companion object {
        private const val TAG = "AntiSpoof"
        private const val WINDOW_SAMPLES = 32_000 // 2s @ 16kHz
        private const val EMIT_THRESHOLD = 0.75f
        private const val COOLDOWN_MS = 5_000L
    }
}
