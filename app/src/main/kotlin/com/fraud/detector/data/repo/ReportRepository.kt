package com.fraud.detector.data.repo

import com.fraud.detector.data.db.ReportDao
import com.fraud.detector.data.db.ReportEntry
import kotlinx.coroutines.flow.Flow

enum class ReportCategory { SCAM, SPAM, ROBOCALL, IMPERSONATION, OTHER }

class ReportRepository(private val dao: ReportDao) {

    suspend fun submit(e164: String?, category: ReportCategory, note: String? = null): Long {
        return dao.insert(
            ReportEntry(
                e164 = e164,
                occurredAt = System.currentTimeMillis(),
                category = category.name,
                note = note,
                submitted = false,
            )
        )
    }

    suspend fun countFor(e164: String): Int = dao.countFor(e164)

    suspend fun deleteByE164(e164: String): Int = dao.deleteByE164(e164)

    fun recent(limit: Int = 100): Flow<List<ReportEntry>> = dao.recent(limit)
}
