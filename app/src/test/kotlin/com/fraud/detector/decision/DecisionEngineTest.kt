package com.fraud.detector.decision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class DecisionEngineTest {

    private val engine = DecisionEngine()
    private val ctx = CallContext(
        rawNumber = "+15551234567",
        e164Number = "+15551234567",
        regionCode = "US",
        isContact = false,
        isInCallLog = false,
        direction = CallDirection.INCOMING,
        startedAt = Instant.now(),
    )

    @Test fun allowlist_short_circuits() {
        val v = engine.decide(ctx, listOf(
            Signal(Signal.Source.METADATA, Signal.Kind.ON_ALLOWLIST, -100, "allow"),
            Signal(Signal.Source.NLP, Signal.Kind.SCAM_PHRASE, 50, "scam"),
        ))
        assertEquals(RiskBand.SAFE, v.band)
        assertEquals(0, v.score)
    }

    @Test fun blocklist_forces_block() {
        val v = engine.decide(ctx, listOf(
            Signal(Signal.Source.METADATA, Signal.Kind.ON_BLOCKLIST, 100, "block"),
        ))
        assertEquals(RiskBand.BLOCKED, v.band)
    }

    @Test fun summed_weights_bucket_into_band() {
        val v = engine.decide(ctx, listOf(
            Signal(Signal.Source.METADATA, Signal.Kind.UNKNOWN_NUMBER, 8, ""),
            Signal(Signal.Source.METADATA, Signal.Kind.FOREIGN_COUNTRY, 10, ""),
            Signal(Signal.Source.NLP, Signal.Kind.URGENCY_LANGUAGE, 20, ""),
        ))
        assertEquals(38, v.score)
        assertEquals(RiskBand.ELEVATED, v.band)
    }

    @Test fun explanation_lists_top_signals() {
        val v = engine.decide(ctx, listOf(
            Signal(Signal.Source.NLP, Signal.Kind.SCAM_PHRASE, 40, "scam phrase"),
            Signal(Signal.Source.METADATA, Signal.Kind.UNKNOWN_NUMBER, 8, "unknown"),
        ))
        assertTrue(v.explanation.contains("scam phrase"))
    }
}
