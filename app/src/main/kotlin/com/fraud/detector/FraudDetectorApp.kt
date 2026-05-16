package com.fraud.detector

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class FraudDetectorApp : Application() {

    lateinit var locator: ServiceLocator
        private set

    override fun onCreate() {
        super.onCreate()
        locator = ServiceLocator(this)
        registerNotificationChannels()
    }

    private fun registerNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SCREENING,
                getString(R.string.channel_screening_name),
                NotificationManager.IMPORTANCE_HIGH,
            )
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ANALYSIS,
                getString(R.string.channel_analysis_name),
                NotificationManager.IMPORTANCE_LOW,
            )
        )
    }

    companion object {
        const val CHANNEL_SCREENING = "screening"
        const val CHANNEL_ANALYSIS = "analysis"
    }
}
