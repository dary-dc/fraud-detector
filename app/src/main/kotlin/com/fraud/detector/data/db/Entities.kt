package com.fraud.detector.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class NumberListKind { BLOCK, ALLOW }
enum class NumberListSource { USER, IMPORT, AUTO }

@Entity(tableName = "number_list")
data class NumberListEntry(
    @PrimaryKey val e164: String,
    @ColumnInfo(name = "kind") val kind: NumberListKind,
    @ColumnInfo(name = "source") val source: NumberListSource,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "reason") val reason: String? = null,
)

@Entity(tableName = "call_record")
data class CallRecordEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "raw_number") val rawNumber: String?,
    @ColumnInfo(name = "e164") val e164: String?,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "score") val score: Int,
    @ColumnInfo(name = "band") val band: String,
    @ColumnInfo(name = "explanation") val explanation: String,
    @ColumnInfo(name = "signals_json") val signalsJson: String,
    @ColumnInfo(name = "transcript") val transcript: String? = null,
    // true when the call was rejected/silenced at the screening step and
    // never reached the in-call analysis pipeline. Used by History to
    // render a distinct row and by the post-call review notification.
    @ColumnInfo(name = "was_blocked", defaultValue = "0")
    val wasBlocked: Boolean = false,
)

@Entity(tableName = "report")
data class ReportEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "e164") val e164: String?,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    @ColumnInfo(name = "category") val category: String,
    @ColumnInfo(name = "note") val note: String?,
    @ColumnInfo(name = "submitted") val submitted: Boolean = false,
)
