package com.example.fieldsync.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FormTemplateEntity::class,
        SurveyRecordEntity::class,
        AttachmentEntity::class,
        SyncQueueEntity::class,
        SubmissionHistoryEntity::class,
        AuditEventEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class FieldSyncDatabase : RoomDatabase() {
    abstract fun formTemplateDao(): FormTemplateDao
    abstract fun surveyRecordDao(): SurveyRecordDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun submissionHistoryDao(): SubmissionHistoryDao
    abstract fun auditEventDao(): AuditEventDao

    companion object {
        const val DATABASE_NAME = "fieldsync_room.db"

        /**
         * Schema migration from v1 (initial Room schema) to v2:
         * - Adds `lastSyncedAt` column to `survey_records`
         * - Creates `submission_history` table and indexes
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE survey_records ADD COLUMN lastSyncedAt INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `submission_history` (
                        `historyId` TEXT NOT NULL,
                        `recordId` TEXT NOT NULL,
                        `formTitle` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `details` TEXT NOT NULL,
                        `httpStatusCode` INTEGER,
                        PRIMARY KEY(`historyId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_submission_history_recordId` ON `submission_history` (`recordId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_submission_history_timestamp` ON `submission_history` (`timestamp`)"
                )
            }
        }

        fun create(context: Context): FieldSyncDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                FieldSyncDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
