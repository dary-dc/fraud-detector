package com.fraud.detector.audio

import kotlin.math.sqrt

/**
 * Trivial energy-based voice-activity detector. Real-world performance is
 * "good enough to gate transcription"; for production you'd swap in WebRTC
 * VAD or a small neural one.
 */
class EnergyVad(
    private val activationRms: Double = 600.0,
    private val deactivationRms: Double = 350.0,
    private val hangFrames: Int = 6,
) {
    private var active = false
    private var hang = 0

    fun process(frame: ShortArray): Boolean {
        val rms = rms(frame)
        active = when {
            rms >= activationRms -> { hang = hangFrames; true }
            active && rms >= deactivationRms -> { hang = hangFrames; true }
            active && hang > 0 -> { hang--; true }
            else -> false
        }
        return active
    }

    private fun rms(frame: ShortArray): Double {
        if (frame.isEmpty()) return 0.0
        var sumSq = 0.0
        for (s in frame) sumSq += (s.toDouble() * s.toDouble())
        return sqrt(sumSq / frame.size)
    }
}
