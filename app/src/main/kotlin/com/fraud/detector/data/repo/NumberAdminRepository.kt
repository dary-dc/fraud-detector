package com.fraud.detector.data.repo

/**
 * Cross-table "forget this number" action. Used by the History UI and the
 * post-call review screen to wipe all penalty + history state for an E.164
 * so a tester can rehearse with a real number without poisoning the
 * decision pipeline long-term.
 *
 * Returns the number of rows touched across all three tables — useful for
 * snackbar feedback ("Removed 4 records for +1-555-…").
 */
class NumberAdminRepository(
    private val numberList: NumberListRepository,
    private val callHistory: CallHistoryRepository,
    private val reports: ReportRepository,
) {

    suspend fun forget(e164: String): Int {
        if (e164.isBlank()) return 0
        var removed = 0
        // remove() returns Unit; treat as 1 touch if the row existed is hard
        // to know without an extra query, so we just always count it as a
        // potential delete. History + reports return Int row counts.
        numberList.remove(e164)
        removed += callHistory.deleteByE164(e164)
        removed += reports.deleteByE164(e164)
        return removed
    }
}
