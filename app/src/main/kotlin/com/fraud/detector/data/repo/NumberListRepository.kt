package com.fraud.detector.data.repo

import com.fraud.detector.data.db.NumberListDao
import com.fraud.detector.data.db.NumberListEntry
import com.fraud.detector.data.db.NumberListKind
import com.fraud.detector.data.db.NumberListSource
import kotlinx.coroutines.flow.Flow

class NumberListRepository(private val dao: NumberListDao) {

    suspend fun classify(e164: String?): NumberListKind? {
        if (e164.isNullOrBlank()) return null
        return dao.find(e164)?.kind
    }

    suspend fun add(e164: String, kind: NumberListKind, reason: String? = null) {
        dao.upsert(
            NumberListEntry(
                e164 = e164,
                kind = kind,
                source = NumberListSource.USER,
                addedAt = System.currentTimeMillis(),
                reason = reason,
            )
        )
    }

    suspend fun remove(e164: String) = dao.delete(e164)

    fun observe(kind: NumberListKind): Flow<List<NumberListEntry>> = dao.observe(kind)
}
