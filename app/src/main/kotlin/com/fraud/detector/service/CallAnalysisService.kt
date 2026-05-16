package com.fraud.detector.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.fraud.detector.FraudDetectorApp
import com.fraud.detector.MainActivity
import com.fraud.detector.R
import com.fraud.detector.decision.RiskBand
import com.fraud.detector.decision.Signal
import com.fraud.detector.ui.FraudOverlay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Runs while the user is on an active call. Captures audio on-device, runs the
 * NLP + anti-spoof pipelines, and re-runs the [DecisionEngine] as new signals
 * arrive. Surfaces a heads-up notification if the verdict crosses into HIGH.
 */
class CallAnalysisService : LifecycleService() {

    private var recordId: Long = -1
    private var initialScore: Int = 0
    private var startedAt: Long = 0
    private val signals = mutableListOf<Signal>()
    private var pipelineJob: Job? = null
    private val overlay by lazy { FraudOverlay(this) }
    // Tracks the worst verdict band reached during the call so we know whether
    // to fire the post-call review notification when the call ends.
    private var peakBand: RiskBand = RiskBand.SAFE

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> startPipeline(intent)
            ACTION_STOP -> finishAndStop()
        }
        return START_NOT_STICKY
    }

    private fun startPipeline(intent: Intent) {
        if (pipelineJob?.isActive == true) return // already running for this call
        recordId = intent.getLongExtra(EXTRA_RECORD_ID, -1)
        initialScore = intent.getIntExtra(EXTRA_INITIAL_SCORE, 0)
        startedAt = System.currentTimeMillis()

        ServiceCompat.startForeground(
            this,
            NOTIF_ID_ANALYSIS,
            buildNotification("Analyzing call", "Listening on-device for fraud signals"),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else 0,
        )

        val locator = (application as FraudDetectorApp).locator

        pipelineJob = lifecycleScope.launch {
            val audio = locator.audioPipeline.start()

            // Transcribe in parallel with anti-spoof checks.
            launch {
                locator.transcriber.transcribe(audio.pcm).collectLatest { utterance ->
                    locator.scamClassifier.classify(utterance)?.let { addSignal(it) }
                }
            }
            launch {
                locator.antiSpoofClassifier.observe(audio.pcm).collectLatest { signal ->
                    addSignal(signal)
                }
            }
        }
    }

    private fun addSignal(signal: Signal) {
        signals += signal
        val locator = (application as FraudDetectorApp).locator
        val verdict = locator.decisionEngine.decide(
            context = stubContext(),
            signals = listOf(
                Signal(Signal.Source.METADATA, Signal.Kind.ML_FRAUD_SCORE, initialScore, "Pre-call score"),
            ) + signals,
        )
        if (verdict.band.ordinal > peakBand.ordinal) {
            peakBand = verdict.band
        }
        if (verdict.band == RiskBand.HIGH || verdict.band == RiskBand.BLOCKED) {
            val title = "Possible fraud — ${verdict.band}"
            updateNotification(title, verdict.explanation)
            overlay.showOrUpdate(
                title = title,
                body = verdict.explanation,
                severe = verdict.band == RiskBand.BLOCKED,
            )
        }
    }

    private fun finishAndStop() {
        val locator = (application as FraudDetectorApp).locator
        pipelineJob?.cancel()
        locator.audioPipeline.stop()
        val duration = System.currentTimeMillis() - startedAt
        val transcript = locator.transcriber.fullTranscript()
        lifecycleScope.launch {
            if (recordId > 0) {
                locator.callHistoryRepo.finalize(recordId, duration, transcript)
            }
            // Surface the post-call review for HIGH/BLOCKED outcomes so the
            // user can decide what to do with the number (blocklist /
            // allowlist / forget). Default action is "ignore" — we never add
            // anything to a list automatically.
            if (recordId > 0 && (peakBand == RiskBand.HIGH || peakBand == RiskBand.BLOCKED)) {
                val record = locator.callHistoryRepo.byId(recordId)
                PostCallReview.notify(
                    context = applicationContext,
                    recordId = recordId,
                    e164 = record?.e164 ?: record?.rawNumber,
                    band = peakBand,
                )
            }
        }
        overlay.dismiss()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // CallAnalysisService doesn't carry the original CallContext; the engine
    // only needs allow/block short-circuits which are already resolved upstream,
    // so a synthetic context is fine here.
    private fun stubContext() = com.fraud.detector.decision.CallContext(
        rawNumber = null, e164Number = null, regionCode = null,
        isContact = false, isInCallLog = false,
        direction = com.fraud.detector.decision.CallDirection.INCOMING,
        startedAt = java.time.Instant.now(),
    )

    private fun buildNotification(title: String, text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, FraudDetectorApp.CHANNEL_ANALYSIS)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    private fun updateNotification(title: String, text: String) {
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm?.notify(NOTIF_ID_ANALYSIS, buildNotification(title, text))
    }

    companion object {
        const val ACTION_START = "com.fraud.detector.START"
        const val ACTION_STOP = "com.fraud.detector.STOP"
        const val EXTRA_RECORD_ID = "record_id"
        const val EXTRA_INITIAL_SCORE = "initial_score"
        private const val NOTIF_ID_ANALYSIS = 4242
    }
}
