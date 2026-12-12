package com.example.fieldsync

import android.content.Context
import com.example.fieldsync.data.local.db.FieldSyncDatabase
import com.example.fieldsync.data.local.db.LegacyJsonMigrator
import com.example.fieldsync.data.media.MediaStorageManager
import com.example.fieldsync.data.repository.FormRepository
import com.example.fieldsync.data.repository.SurveyRepository
import com.example.fieldsync.data.repository.SyncRepository
import com.example.fieldsync.data.security.AndroidKeystoreCryptoProvider
import com.example.fieldsync.data.security.CryptoProvider
import com.example.fieldsync.data.security.SecurePreferences
import com.example.fieldsync.data.sync.FieldSyncApiClient
import com.example.fieldsync.data.sync.NetworkMonitor
import com.example.fieldsync.data.sync.NetworkStatusProvider
import com.example.fieldsync.data.sync.SyncEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File

open class AppContainer(
    context: Context,
    val cryptoProvider: CryptoProvider = AndroidKeystoreCryptoProvider(),
    val database: FieldSyncDatabase = FieldSyncDatabase.create(context),
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    enableWorkScheduling: Boolean = true,
    val networkMonitor: NetworkStatusProvider = NetworkMonitor(context.applicationContext)
) {
    val appContext: Context = context.applicationContext
    val preferences: SecurePreferences = SecurePreferences(appContext, cryptoProvider)
    val mediaStorage: MediaStorageManager = MediaStorageManager(appContext)
    val formRepository: FormRepository = FormRepository(database)
    val surveyRepository: SurveyRepository = SurveyRepository(database, cryptoProvider, mediaStorage)
    val syncRepository: SyncRepository = SyncRepository(database, cryptoProvider)
    val apiClient: FieldSyncApiClient = FieldSyncApiClient()
    val syncEngine: SyncEngine = SyncEngine(
        context = appContext,
        surveyRepository = surveyRepository,
        syncRepository = syncRepository,
        apiClient = apiClient,
        prefs = preferences,
        networkMonitor = networkMonitor,
        ioDispatcher = ioDispatcher,
        enableWorkScheduling = enableWorkScheduling
    )
    val legacyJsonMigrator: LegacyJsonMigrator = LegacyJsonMigrator(
        storageDir = File(appContext.filesDir, "fieldsync_data"),
        database = database,
        crypto = cryptoProvider,
        prefs = preferences
    )
}
