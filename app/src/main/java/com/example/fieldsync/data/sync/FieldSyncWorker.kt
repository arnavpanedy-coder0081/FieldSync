package com.example.fieldsync.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.fieldsync.FieldSyncApplication

class FieldSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FieldSyncApplication ?: return Result.failure()
        val summary = app.container.syncEngine.syncNowBlocking(forceManual = false)
        return if (summary.failed > 0 && summary.succeeded == 0) {
            Result.retry()
        } else {
            Result.success()
        }
    }
}
