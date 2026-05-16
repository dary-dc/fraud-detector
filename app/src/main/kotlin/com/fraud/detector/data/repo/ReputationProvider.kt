package com.fraud.detector.data.repo

import com.fraud.detector.decision.Signal

/**
 * Pluggable lookup for crowdsourced / third-party reputation.
 *
 * The on-device app stays usable offline; if no provider is configured (or it
 * times out), the decision engine simply doesn't get a reputation signal.
 */
interface ReputationProvider {
    val name: String
    suspend fun lookup(e164: String): Signal?
}

/** Default no-op so the rest of the pipeline stays simple. */
class NoopReputationProvider : ReputationProvider {
    override val name = "noop"
    override suspend fun lookup(e164: String): Signal? = null
}
