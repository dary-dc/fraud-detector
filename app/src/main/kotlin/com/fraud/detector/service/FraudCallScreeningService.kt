package com.fraud.detector.service

import android.telecom.Call
import android.telecom.CallScreeningService
import com.fraud.detector.FraudDetectorApp
import com.fraud.detector.data.db.NumberListKind
import com.fraud.detector.decision.CallContext
import com.fraud.detector.decision.CallDirection
import com.fraud.detector.decision.RiskBand
import com.fraud.detector.decision.Verdict
import com.fraud.detector.util.deviceRegion
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/**
 * Pre-ring screening: Android hands every incoming call here before deciding
 * whether to ring. We have a tight budget (a few hundred ms in practice) so we
 * only run metadata + reputation lookups; deep audio/NLP analysis happens in
 * [FraudInCallService] once the call is connected.
 */
class FraudCallScreeningService : CallScreeningService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        val locator = (application as FraudDetectorApp).locator
        val rawNumber = callDetails.handle?.schemeSpecificPart
        val region = deviceRegion(applicationContext)

        scope.launch {
            val e164 = toE164(rawNumber, region, locator.phoneUtil)
            val ctx = CallContext(
                rawNumber = rawNumber,
                e164Number = e164,
                regionCode = region,
                isContact = locator.contactLookup.isContact(rawNumber),
                isInCallLog = locator.contactLookup.isInCallLog(rawNumber),
                direction = CallDirection.INCOMING,
                startedAt = Instant.now(),
            )

            val listKind = e164?.let { locator.numberListRepo.classify(it) }
            val reportCount = e164?.let { locator.reportRepo.countFor(it) } ?: 0
            val metadataSignals = locator.metadataRules.signals(
                ctx = ctx,
                isBlocklisted = listKind == NumberListKind.BLOCK,
                isAllowlisted = listKind == NumberListKind.ALLOW,
                userReports = reportCount,
            )

            val reputationSignal = e164?.let {
                withTimeoutOrNull(SCREENING_BUDGET_MS) {
                    locator.reputation.lookup(it)
                }
            }

            val verdict: Verdict = locator.decisionEngine.decide(
                context = ctx,
                signals = metadataSignals + listOfNotNull(reputationSignal),
            )

            val willBlock = verdict.band == RiskBand.BLOCKED
            // Persist a screening-time row; CallAnalysisService will finalize duration/transcript.
            // For blocked calls the row is the *only* record we get since the
            // in-call pipeline never runs — flag it so History can render the
            // distinct red "Blocked" row and the post-call review can trigger.
            val recordId = locator.callHistoryRepo.record(
                rawNumber = rawNumber,
                e164 = e164,
                occurredAt = ctx.startedAt.toEpochMilli(),
                verdict = verdict,
                wasBlocked = willBlock,
            )

            ScreeningContext.put(callDetails, recordId, verdict)
            respond(callDetails, verdict)

            // No in-call service will fire for a blocked call, so push the
            // post-call review notification straight from here.
            if (willBlock) {
                PostCallReview.notify(
                    context = applicationContext,
                    recordId = recordId,
                    e164 = e164 ?: rawNumber,
                    band = verdict.band,
                )
            }
        }
    }

    private fun respond(details: Call.Details, verdict: Verdict) {
        val response = CallResponse.Builder().apply {
            if (verdict.band == RiskBand.BLOCKED) {
                setDisallowCall(true)
                setRejectCall(true)
                setSkipCallLog(false)
                setSkipNotification(false)
            } else {
                setDisallowCall(false)
                setRejectCall(false)
                setSkipCallLog(false)
                setSkipNotification(false)
            }
        }.build()
        respondToCall(details, response)
    }

    private fun toE164(raw: String?, region: String, util: PhoneNumberUtil): String? {
        if (raw.isNullOrBlank()) return null
        return try {
            val parsed = util.parse(raw, region)
            if (util.isValidNumber(parsed)) {
                util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164)
            } else null
        } catch (_: NumberParseException) {
            null
        }
    }

    companion object {
        // Generous; in practice the platform may give us less.
        private const val SCREENING_BUDGET_MS = 800L
    }
}
