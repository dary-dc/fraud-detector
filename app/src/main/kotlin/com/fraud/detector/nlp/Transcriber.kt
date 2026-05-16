package com.fraud.detector.nlp

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.flow
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference

/**
 * On-device speech-to-text powered by Vosk. The model is large (50–500 MB), so
 * we load it lazily from `filesDir/vosk-model` if present. If no model is
 * installed, [transcribe] yields nothing and [fullTranscript] returns null —
 * the rest of the pipeline silently degrades to non-NLP signals.
 */
class Transcriber(private val context: Context) {

    private val transcript = StringBuilder()
    private val recognizerRef = AtomicReference<Recognizer?>(null)
    private var model: Model? = null

    fun transcribe(pcm: SharedFlow<ShortArray>): Flow<String> = flow {
        val rec = ensureRecognizer() ?: return@flow
        transcript.setLength(0)

        pcm.collect { frame ->
            val bytes = shortsToBytes(frame)
            if (rec.acceptWaveForm(bytes, bytes.size)) {
                val finalText = parseText(rec.result)
                if (finalText.isNotBlank()) {
                    transcript.append(finalText).append(' ')
                    emit(finalText)
                }
            }
        }
    }

    fun fullTranscript(): String? =
        transcript.toString().trim().takeIf { it.isNotEmpty() }

    @Synchronized
    private fun ensureRecognizer(): Recognizer? {
        recognizerRef.get()?.let { return it }

        val modelDir = File(context.filesDir, "vosk-model")
        if (!modelDir.exists()) {
            Log.i(TAG, "No Vosk model at $modelDir; transcription disabled")
            return null
        }
        return runCatching {
            val m = Model(modelDir.absolutePath).also { model = it }
            Recognizer(m, SAMPLE_RATE.toFloat()).also { recognizerRef.set(it) }
        }.onFailure { Log.e(TAG, "Failed to load Vosk model", it) }.getOrNull()
    }

    private fun parseText(json: String?): String {
        if (json.isNullOrBlank()) return ""
        return runCatching { JSONObject(json).optString("text", "") }
            .getOrDefault("")
    }

    private fun shortsToBytes(samples: ShortArray): ByteArray {
        val buf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { buf.putShort(it) }
        return buf.array()
    }

    fun close() {
        recognizerRef.getAndSet(null)?.close()
        model?.close()
        model = null
    }

    companion object {
        private const val TAG = "Transcriber"
        private const val SAMPLE_RATE = 16_000
    }
}
