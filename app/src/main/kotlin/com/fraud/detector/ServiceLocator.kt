package com.fraud.detector

import android.content.Context
import com.fraud.detector.audio.AudioCapturePipeline
import com.fraud.detector.data.db.AppDatabase
import com.fraud.detector.data.repo.CallHistoryRepository
import com.fraud.detector.data.repo.NoopReputationProvider
import com.fraud.detector.data.repo.NumberAdminRepository
import com.fraud.detector.data.repo.NumberListRepository
import com.fraud.detector.data.repo.ReportRepository
import com.fraud.detector.data.repo.ReputationProvider
import com.fraud.detector.decision.DecisionEngine
import com.fraud.detector.decision.MetadataRules
import com.fraud.detector.nlp.AntiSpoofClassifier
import com.fraud.detector.nlp.ScamPatternClassifier
import com.fraud.detector.nlp.Transcriber
import com.fraud.detector.util.ContactLookup
import com.fraud.detector.util.deviceRegion
import com.google.i18n.phonenumbers.PhoneNumberUtil

/**
 * Tiny manual DI. Avoids Hilt boilerplate for what is, in practice, a handful
 * of singletons.
 */
class ServiceLocator(private val app: Context) {
    val phoneUtil: PhoneNumberUtil by lazy { PhoneNumberUtil.getInstance() }
    val db: AppDatabase by lazy { AppDatabase.get(app) }
    val numberListRepo by lazy { NumberListRepository(db.numberListDao()) }
    val callHistoryRepo by lazy { CallHistoryRepository(db.callRecordDao()) }
    val reportRepo by lazy { ReportRepository(db.reportDao()) }
    val numberAdminRepo by lazy {
        NumberAdminRepository(numberListRepo, callHistoryRepo, reportRepo)
    }
    val reputation: ReputationProvider by lazy { NoopReputationProvider() }
    val metadataRules by lazy { MetadataRules(deviceRegion(app), phoneUtil) }
    val decisionEngine by lazy { DecisionEngine() }
    val contactLookup by lazy { ContactLookup(app) }
    val transcriber by lazy { Transcriber(app) }
    val scamClassifier by lazy { ScamPatternClassifier() }
    val antiSpoofClassifier by lazy { AntiSpoofClassifier(app) }
    val audioPipeline by lazy { AudioCapturePipeline(app) }
}
