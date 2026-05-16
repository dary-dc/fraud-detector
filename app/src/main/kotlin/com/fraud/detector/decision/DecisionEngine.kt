package com.fraud.detector.decision

import kotlin.math.max
import kotlin.math.min

/**
 * Aggregates [Signal]s into a [Verdict]. Pure function — no I/O.
 *
 * Score is 0..100. Allowlist short-circuits to 0. Otherwise we sum weights
 * (clamped) and bucket into bands.
 */
class DecisionEngine(
    private val band: BandConfig = BandConfig(),
) {
    data class BandConfig(
        val elevated: Int = 35,
        val high: Int = 60,
        val blocked: Int = 85,
    )

    fun decide(context: CallContext, signals: List<Signal>): Verdict {
        if (signals.any { it.kind == Signal.Kind.ON_ALLOWLIST }) {
            return Verdict(
                score = 0,
                band = RiskBand.SAFE,
                signals = signals,
                explanation = "Caller is on your allowlist.",
            )
        }
        if (signals.any { it.kind == Signal.Kind.ON_BLOCKLIST }) {
            return Verdict(
                score = 100,
                band = RiskBand.BLOCKED,
                signals = signals,
                explanation = "Caller is on your blocklist — call rejected.",
            )
        }

        val raw = signals.sumOf { it.weight }
        val score = min(100, max(0, raw))
        val verdictBand = when {
            score >= band.blocked -> RiskBand.BLOCKED
            score >= band.high -> RiskBand.HIGH
            score >= band.elevated -> RiskBand.ELEVATED
            else -> RiskBand.SAFE
        }
        return Verdict(
            score = score,
            band = verdictBand,
            signals = signals,
            explanation = explain(verdictBand, signals),
        )
    }

    private fun explain(band: RiskBand, signals: List<Signal>): String {
        val top = signals.sortedByDescending { it.weight }.take(3)
        if (top.isEmpty()) return "No fraud indicators detected."
        val reasons = top.joinToString("; ") { it.message }
        return when (band) {
            RiskBand.SAFE -> "Low risk. $reasons"
            RiskBand.ELEVATED -> "Elevated risk: $reasons"
            RiskBand.HIGH -> "High risk: $reasons"
            RiskBand.BLOCKED -> "Blocked: $reasons"
        }
    }
}
