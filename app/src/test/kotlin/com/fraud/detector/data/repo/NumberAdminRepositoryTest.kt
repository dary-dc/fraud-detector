package com.fraud.detector.data.repo

import com.fraud.detector.data.db.CallRecordDao
import com.fraud.detector.data.db.CallRecordEntry
import com.fraud.detector.data.db.NumberListDao
import com.fraud.detector.data.db.NumberListEntry
import com.fraud.detector.data.db.NumberListKind
import com.fraud.detector.data.db.ReportDao
import com.fraud.detector.data.db.ReportEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NumberAdminRepository orchestrates deletes across three DAOs. The Room
 * integration is exercised by the migration; here we just want to prove the
 * orchestrator calls everything and reports a sane row count.
 */
class NumberAdminRepositoryTest {

    @Test fun forget_clears_all_three_stores() = runBlocking {
        val numberList = FakeNumberListDao().apply {
            entries[E164] = NumberListEntry(E164, NumberListKind.BLOCK, com.fraud.detector.data.db.NumberListSource.USER, 0L)
        }
        val callRecord = FakeCallRecordDao().apply {
            rows.add(callRow(1, E164))
            rows.add(callRow(2, E164))
            rows.add(callRow(3, "+19998887777")) // unrelated
        }
        val report = FakeReportDao().apply {
            rows.add(reportRow(1, E164))
            rows.add(reportRow(2, E164))
        }

        val admin = NumberAdminRepository(
            numberList = NumberListRepository(numberList),
            callHistory = CallHistoryRepository(callRecord),
            reports = ReportRepository(report),
        )

        val removed = admin.forget(E164)

        assertNull("blocklist entry should be gone", numberList.entries[E164])
        assertEquals("only unrelated row left", 1, callRecord.rows.size)
        assertTrue("report rows for E164 cleared", report.rows.none { it.e164 == E164 })
        // 2 call rows + 2 reports
        assertEquals(4, removed)
    }

    @Test fun forget_on_blank_is_noop() = runBlocking {
        val admin = NumberAdminRepository(
            numberList = NumberListRepository(FakeNumberListDao()),
            callHistory = CallHistoryRepository(FakeCallRecordDao()),
            reports = ReportRepository(FakeReportDao()),
        )
        assertEquals(0, admin.forget(""))
        assertEquals(0, admin.forget("   "))
    }

    private fun callRow(id: Long, e164: String) = CallRecordEntry(
        id = id,
        rawNumber = e164,
        e164 = e164,
        occurredAt = id * 1000L,
        durationMs = 0,
        score = 50,
        band = "HIGH",
        explanation = "test",
        signalsJson = "[]",
        transcript = null,
        wasBlocked = false,
    )

    private fun reportRow(id: Long, e164: String) = ReportEntry(
        id = id,
        e164 = e164,
        occurredAt = id * 1000L,
        category = "SCAM",
        note = null,
        submitted = false,
    )

    private companion object {
        const val E164 = "+12025550143"
    }
}

private class FakeNumberListDao : NumberListDao {
    val entries = mutableMapOf<String, NumberListEntry>()
    override suspend fun find(e164: String): NumberListEntry? = entries[e164]
    override fun observe(kind: NumberListKind): Flow<List<NumberListEntry>> =
        flowOf(entries.values.filter { it.kind == kind })
    override suspend fun upsert(entry: NumberListEntry) { entries[entry.e164] = entry }
    override suspend fun delete(e164: String) { entries.remove(e164) }
}

private class FakeCallRecordDao : CallRecordDao {
    val rows = mutableListOf<CallRecordEntry>()
    override suspend fun insert(record: CallRecordEntry): Long { rows.add(record); return record.id }
    override fun recent(limit: Int): Flow<List<CallRecordEntry>> = flowOf(rows.take(limit))
    override suspend fun byId(id: Long): CallRecordEntry? = rows.firstOrNull { it.id == id }
    override suspend fun finalize(id: Long, duration: Long, transcript: String?) { /* unused */ }
    override suspend fun deleteByE164(e164: String): Int {
        val before = rows.size
        rows.removeAll { it.e164 == e164 }
        return before - rows.size
    }
}

private class FakeReportDao : ReportDao {
    val rows = mutableListOf<ReportEntry>()
    override suspend fun insert(report: ReportEntry): Long { rows.add(report); return report.id }
    override fun recent(limit: Int): Flow<List<ReportEntry>> = flowOf(rows.take(limit))
    override suspend fun countFor(e164: String): Int = rows.count { it.e164 == e164 }
    override suspend fun deleteByE164(e164: String): Int {
        val before = rows.size
        rows.removeAll { it.e164 == e164 }
        return before - rows.size
    }
}
