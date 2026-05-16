package com.fraud.detector.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter fun listKindToString(k: NumberListKind): String = k.name
    @TypeConverter fun stringToListKind(s: String): NumberListKind = NumberListKind.valueOf(s)
    @TypeConverter fun listSourceToString(s: NumberListSource): String = s.name
    @TypeConverter fun stringToListSource(s: String): NumberListSource = NumberListSource.valueOf(s)
}

// v1 -> v2: add was_blocked column to call_record so screening-rejected
// calls can be recorded for the History UI and the post-call review flow.
internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE call_record ADD COLUMN was_blocked INTEGER NOT NULL DEFAULT 0",
        )
    }
}

@Database(
    entities = [NumberListEntry::class, CallRecordEntry::class, ReportEntry::class],
    version = 2,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun numberListDao(): NumberListDao
    abstract fun callRecordDao(): CallRecordDao
    abstract fun reportDao(): ReportDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "fraud-detector.db",
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
