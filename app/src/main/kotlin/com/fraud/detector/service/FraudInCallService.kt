package com.fraud.detector.service

import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService

/**
 * Once a screened call is actually connected, kick off the analysis service
 * so we can record + analyze audio under a foreground-service umbrella.
 */
class FraudInCallService : InCallService() {

    private val callListener = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state == Call.STATE_ACTIVE) {
                startAnalysis(call)
            } else if (state == Call.STATE_DISCONNECTED) {
                stopAnalysis(call)
            }
        }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        call.registerCallback(callListener)
        if (call.state == Call.STATE_ACTIVE) startAnalysis(call)
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callListener)
        stopAnalysis(call)
        super.onCallRemoved(call)
    }

    private fun startAnalysis(call: Call) {
        val snapshot = ScreeningContext.take(call) ?: return
        val intent = Intent(this, CallAnalysisService::class.java).apply {
            action = CallAnalysisService.ACTION_START
            putExtra(CallAnalysisService.EXTRA_RECORD_ID, snapshot.recordId)
            putExtra(CallAnalysisService.EXTRA_INITIAL_SCORE, snapshot.verdict.score)
        }
        startForegroundService(intent)
    }

    private fun stopAnalysis(@Suppress("UNUSED_PARAMETER") call: Call) {
        val intent = Intent(this, CallAnalysisService::class.java).apply {
            action = CallAnalysisService.ACTION_STOP
        }
        startService(intent)
    }
}
