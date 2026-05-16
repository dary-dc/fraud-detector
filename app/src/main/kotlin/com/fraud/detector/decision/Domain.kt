package com.fraud.detector.decision

import java.time.Instant

enum class CallDirection { INCOMING, OUTGOING }

data class CallContext(
    val rawNumber: String?,
    val e164Number: String?,
    val regionCode: String?,
    val isContact: Boolean,
    val isInCallLog: Boolean,
    val direction: CallDirection,
    val startedAt: Instant,
)

enum class RiskBand { SAFE, ELEVATED, HIGH, BLOCKED }

data class Signal(
    val source: Source,
    val kind: Kind,
    val weight: Int,
    val message: String,
) {
    enum class Source { METADATA, REPUTATION, AUDIO, NLP, USER, MODEL }
    enum class Kind {
        ON_BLOCKLIST,
        ON_ALLOWLIST,
        UNKNOWN_NUMBER,
        FOREIGN_COUNTRY,
        SHORT_CODE,
        VOIP_NUMBER,
        SPOOFED_FORMAT,
        REPUTATION_BAD,
        REPUTATION_GOOD,
        SCAM_PHRASE,
        URGENCY_LANGUAGE,
        IMPERSONATION_PATTERN,
        PAYMENT_REQUEST,
        SYNTHETIC_VOICE,
        ML_FRAUD_SCORE,
        USER_REPORTED,
    }
}

data class Verdict(
    val score: Int,
    val band: RiskBand,
    val signals: List<Signal>,
    val explanation: String,
) {
    val shouldRing: Boolean get() = band != RiskBand.BLOCKED
    val shouldWarn: Boolean get() = band == RiskBand.ELEVATED || band == RiskBand.HIGH
}
