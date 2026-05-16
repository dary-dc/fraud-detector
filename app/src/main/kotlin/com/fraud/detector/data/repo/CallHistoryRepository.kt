package com.fraud.detector.data.repo

import com.fraud.detector.data.db.CallRecordDao
import com.fraud.detector.data.db.CallRecordEntry
import com.fraud.detector.decision.Signal
import com.fraud.detector.decision.Verdict
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class CallHistoryRepository(private val dao: CallRecordDao) {

    suspend fun record(
        rawNumber: String?,
        e164: String?,
        occurredAt: Long,
        verdict: Verdict,
        wasBlocked: Boolean = false,
    ): Long {
        return dao.insert(
            CallRecordEntry(
                rawNumber = rawNumber,
                e164 = e164,
                occurredAt = occurredAt,
                durationMs = 0,
                score = verdict.score,
                band = verdict.band.name,
                explanation = verdict.explanation,
                signalsJson = encode(verdict.signals),
                wasBlocked = wasBlocked,
            )
        )
    }

    suspend fun finalize(id: Long, durationMs: Long, transcript: String?) {
        dao.finalize(id, durationMs, transcript)
    }

    suspend fun byId(id: Long): CallRecordEntry? = dao.byId(id)

    suspend fun deleteByE164(e164: String): Int = dao.deleteByE164(e164)

    fun recent(limit: Int = 200): Flow<List<CallRecordEntry>> = dao.recent(limit)

    private fun encode(signals: List<Signal>): String {
        val arr = JSONArray()
        signals.forEach { s ->
            arr.put(JSONObject().apply {
                put("source", s.source.name)
                put("kind", s.kind.name)
                put("weight", s.weight)
                put("message", s.message)
            })
        }
        return arr.toString()
    }
}
