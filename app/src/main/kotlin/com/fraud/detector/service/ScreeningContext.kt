package com.fraud.detector.service

import android.telecom.Call
import com.fraud.detector.decision.Verdict
import java.util.concurrent.atomic.AtomicReference

/**
 * Hands the screening verdict from [FraudCallScreeningService] to whichever
 * post-pickup component fires first:
 *
 *  - [FraudInCallService] — used when we hold the default-dialer role.
 *  - [PhoneStateReceiver]  — used otherwise (no role required).
 *
 * Only one snapshot is held at a time, which is fine because a phone is in at
 * most one screened call at any moment. Whichever consumer reaches it first
 * clears the slot, so we never start the analysis service twice.
 */
object ScreeningContext {
    data class Snapshot(val recordId: Long, val verdict: Verdict)

    private val pending = AtomicReference<Snapshot?>(null)

    fun put(@Suppress("UNUSED_PARAMETER") details: Call.Details, recordId: Long, verdict: Verdict) {
        pending.set(Snapshot(recordId, verdict))
    }

    /** Used by [FraudInCallService]; ignores the [call] arg today but kept for clarity. */
    fun take(@Suppress("UNUSED_PARAMETER") call: Call): Snapshot? = pending.getAndSet(null)

    fun takeLatest(): Snapshot? = pending.getAndSet(null)
}
