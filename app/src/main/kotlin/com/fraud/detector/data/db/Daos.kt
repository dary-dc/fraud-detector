package com.fraud.detector.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NumberListDao {
    @Query("SELECT * FROM number_list WHERE e164 = :e164 LIMIT 1")
    suspend fun find(e164: String): NumberListEntry?

    @Query("SELECT * FROM number_list WHERE kind = :kind ORDER BY added_at DESC")
    fun observe(kind: NumberListKind): Flow<List<NumberListEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: NumberListEntry)

    @Query("DELETE FROM number_list WHERE e164 = :e164")
    suspend fun delete(e164: String)
}

@Dao
interface CallRecordDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: CallRecordEntry): Long

    @Query("SELECT * FROM call_record ORDER BY occurred_at DESC LIMIT :limit")
    fun recent(limit: Int = 200): Flow<List<CallRecordEntry>>

    @Query("SELECT * FROM call_record WHERE id = :id")
    suspend fun byId(id: Long): CallRecordEntry?

    @Query("UPDATE call_record SET duration_ms = :duration, transcript = :transcript WHERE id = :id")
    suspend fun finalize(id: Long, duration: Long, transcript: String?)

    @Query("DELETE FROM call_record WHERE e164 = :e164")
    suspend fun deleteByE164(e164: String): Int
}

@Dao
interface ReportDao {
    @Insert
    suspend fun insert(report: ReportEntry): Long

    @Query("SELECT * FROM report ORDER BY occurred_at DESC LIMIT :limit")
    fun recent(limit: Int = 100): Flow<List<ReportEntry>>

    @Query("SELECT COUNT(*) FROM report WHERE e164 = :e164")
    suspend fun countFor(e164: String): Int

    @Query("DELETE FROM report WHERE e164 = :e164")
    suspend fun deleteByE164(e164: String): Int
}
