package com.fraud.detector.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

/**
 * Non-invasive fallback to [FraudInCallService]. Listens for global phone
 * state transitions and starts/stops [CallAnalysisService] on OFFHOOK/IDLE.
 *
 * Works without holding the default-dialer role, which most users will not
 * want to grant. The screening verdict is read from
 * [ScreeningContext.takeLatest] — accurate as long as the system fires
 * RINGING → OFFHOOK in the usual order, which it does on stock Android.
 */
class PhoneStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        when (intent.getStringExtra(TelephonyManager.EXTRA_STATE)) {
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                val snap = ScreeningContext.takeLatest() ?: return
                val analysisIntent = Intent(context, CallAnalysisService::class.java).apply {
                    action = CallAnalysisService.ACTION_START
                    putExtra(CallAnalysisService.EXTRA_RECORD_ID, snap.recordId)
                    putExtra(CallAnalysisService.EXTRA_INITIAL_SCORE, snap.verdict.score)
                }
                context.startForegroundService(analysisIntent)
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                val analysisIntent = Intent(context, CallAnalysisService::class.java).apply {
                    action = CallAnalysisService.ACTION_STOP
                }
                context.startService(analysisIntent)
            }
        }
    }
}
