package com.fraud.detector.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.fraud.detector.FraudDetectorApp
import com.fraud.detector.MainActivity
import com.fraud.detector.decision.RiskBand

/**
 * Helper for the post-call human-in-the-loop review notification.
 *
 * Fires after a call ends with a HIGH or BLOCKED verdict — either from the
 * in-call analysis pipeline or directly from the screening service when the
 * call was rejected pre-ring. The notification taps through to a Compose
 * review screen where the user can pick Blocklist / Allowlist / Just report /
 * Forget. **We never auto-mutate any list here** — this notification is the
 * only thing posted, action is always explicit on the user.
 */
object PostCallReview {

    fun notify(context: Context, recordId: Long, e164: String?, band: RiskBand) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val openReview = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = ACTION_OPEN_REVIEW
            // Encode the record id in the data Uri so the system treats each
            // pending intent as distinct (extras alone would be reused).
            data = Uri.parse("fraud://review/$recordId")
            putExtra(EXTRA_RECORD_ID, recordId)
        }
        val pending = PendingIntent.getActivity(
            context,
            recordId.toInt(),
            openReview,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val who = e164 ?: "Unknown caller"
        val notif = NotificationCompat.Builder(context, FraudDetectorApp.CHANNEL_SCREENING)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("Review call — risk: $band")
            .setContentText("$who · tap to decide what to do with this number")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$who triggered a ${band.name.lowercase()}-risk verdict. " +
                        "Tap to see the evidence and choose: blocklist, allowlist, " +
                        "report, or forget.",
                ),
            )
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        nm.notify(NOTIF_ID_BASE + recordId.toInt(), notif)
    }

    const val ACTION_OPEN_REVIEW = "com.fraud.detector.REVIEW"
    const val EXTRA_RECORD_ID = "review_record_id"
    private const val NOTIF_ID_BASE = 9000
}
