package com.example.fieldsync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.fieldsync.data.local.db.FieldSyncDatabase
import com.example.fieldsync.data.media.MediaStorageManager
import com.example.fieldsync.data.models.AttachmentItem
import com.example.fieldsync.data.models.AttachmentType
import com.example.fieldsync.data.models.AttachmentUploadStatus
import com.example.fieldsync.data.models.ConflictResolutionPolicy
import com.example.fieldsync.data.models.ConnectivityState
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.repository.SurveyRepository
import com.example.fieldsync.data.repository.SyncRepository
import com.example.fieldsync.data.security.JvmAesGcmCryptoProvider
import com.example.fieldsync.data.security.SecurePreferences
import com.example.fieldsync.data.sync.FieldSyncApiClient
import com.example.fieldsync.data.sync.NetworkState
import com.example.fieldsync.data.sync.NetworkStatusProvider
import com.example.fieldsync.data.sync.SyncEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.net.InetAddress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeNetworkStatusProvider(initialOnline: Boolean) : NetworkStatusProvider {
    private val _networkState = MutableStateFlow(
        if (initialOnline) NetworkState(true, false, "Wi-Fi") else NetworkState(false, false, "Offline")
    )
    override val networkState: StateFlow<NetworkState> = _networkState

    private val _isOnline = MutableStateFlow(initialOnline)
    override val isOnline: StateFlow<Boolean> = _isOnline

    fun setOnline(online: Boolean, metered: Boolean = false) {
        _networkState.value = if (online) {
            NetworkState(true, metered, if (metered) "Cellular" else "Wi-Fi")
        } else {
            NetworkState(false, false, "Offline")
        }
        _isOnline.value = online
    }

    override fun close() = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncEngineTest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var db: FieldSyncDatabase
    private lateinit var crypto: JvmAesGcmCryptoProvider
    private lateinit var prefs: SecurePreferences
    private lateinit var mediaStorage: MediaStorageManager
    private lateinit var surveyRepo: SurveyRepository
    private lateinit var syncRepo: SyncRepository
    private lateinit var network: FakeNetworkStatusProvider
    private lateinit var engine: SyncEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        server = MockWebServer()
        server.start()
        db = Room.inMemoryDatabaseBuilder(context, FieldSyncDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        crypto = JvmAesGcmCryptoProvider()
        prefs = SecurePreferences(context, crypto).apply {
            saveBackendUrl("")
            saveAuthToken("")
            setAutoSyncEnabled(true)
            setWifiOnlySync(false)
            setConflictPolicy(ConflictResolutionPolicy.MANUAL)
        }
        mediaStorage = MediaStorageManager(context)
        surveyRepo = SurveyRepository(db, crypto, mediaStorage)
        syncRepo = SyncRepository(db, crypto)
        network = FakeNetworkStatusProvider(initialOnline = true)
        engine = SyncEngine(
            context = context,
            surveyRepository = surveyRepo,
            syncRepository = syncRepo,
            apiClient = FieldSyncApiClient(),
            prefs = prefs,
            networkMonitor = network,
            ioDispatcher = Dispatchers.IO,
            enableWorkScheduling = false
        )
    }

    @After
    fun tearDown() {
        engine.close()
        db.close()
        mediaStorage.clearAllAttachments()
        server.shutdown()
    }

    @Test
    fun unconfiguredServerReportsSyncUnavailableAndNeverFakesSynced() = runTest {
        surveyRepo.submitSurvey(
            SurveyResponse(
                recordId = "rec-unconf",
                formId = "form_crop_inspection",
                formTitle = "Crop health check",
                answers = mapOf("f_plot_name" to "Plot 1")
            ),
            actor = "Field Worker"
        )

        val summary = engine.syncNowBlocking(forceManual = true)
        assertEquals(0, summary.succeeded)
        assertEquals(ConnectivityState.SYNC_UNAVAILABLE, engine.connectivityState.value)

        val stored = surveyRepo.getResponseById("rec-unconf")!!
        assertEquals(SyncStatus.PENDING_SYNC, stored.syncStatus)
        assertEquals(0, stored.serverVersion)
    }

    @Test
    fun successfulSyncUploadsAttachmentsAndSendsIdempotencyAndAuthHeaders() = runTest {
        val baseUrl = server.url("").toString().trimEnd('/')
        prefs.saveBackendUrl(baseUrl)
        prefs.saveAuthToken("test-secret-token")

        val photoFile = mediaStorage.createPhotoTargetFile().apply { writeText("jpeg-data") }
        val draft = surveyRepo.saveDraft(
            SurveyResponse(
                recordId = "rec-ok",
                formId = "form_crop_inspection",
                formTitle = "Crop health check",
                answers = mapOf("f_plot_name" to "North Plot")
            ),
            actor = "Field Worker"
        )
        val withAtt = surveyRepo.attachMedia(
            draft,
            AttachmentItem(
                attachmentId = "att-ok",
                recordId = draft.recordId,
                fieldId = "f_photo",
                type = AttachmentType.PHOTO,
                filePath = photoFile.absolutePath,
                mimeType = "image/jpeg",
                sizeBytes = photoFile.length(),
                sha256Checksum = "deadbeef"
            )
        )
        val submitted = surveyRepo.submitSurvey(withAtt, "Field Worker")

        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"url":"https://cdn.test/att-ok.jpg"}"""))
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"serverVersion":3,"syncedAt":1765540000000}"""))

        val summary = engine.syncNowBlocking(forceManual = true)
        assertEquals(1, summary.succeeded)
        assertEquals(0, summary.failed)
        assertEquals(ConnectivityState.SYNCED, engine.connectivityState.value)

        val attReq = server.takeRequest()
        assertEquals("/api/v1/attachments", attReq.path)
        assertEquals("Bearer test-secret-token", attReq.getHeader("Authorization"))
        assertEquals("deadbeef", attReq.getHeader("X-Content-SHA256"))

        val subReq = server.takeRequest()
        assertEquals("/api/v1/submissions", subReq.path)
        assertEquals("Bearer test-secret-token", subReq.getHeader("Authorization"))
        assertEquals(submitted.idempotencyKey, subReq.getHeader("Idempotency-Key"))

        val synced = surveyRepo.getResponseById("rec-ok")!!
        assertEquals(SyncStatus.SYNCED, synced.syncStatus)
        assertEquals(3, synced.serverVersion)
        assertEquals(AttachmentUploadStatus.UPLOADED, synced.attachmentItems.first().uploadStatus)
        assertTrue(syncRepo.getActiveQueue().isEmpty())
    }

    @Test
    fun transientServerErrorSchedulesExponentialBackoffAndRetriesWithSameIdempotencyKey() = runTest {
        val baseUrl = server.url("").toString().trimEnd('/')
        prefs.saveBackendUrl(baseUrl)

        val submitted = surveyRepo.submitSurvey(
            SurveyResponse(
                recordId = "rec-retry",
                formId = "form_crop_inspection",
                formTitle = "Crop health check",
                answers = mapOf("f_plot_name" to "Retry Plot")
            ),
            actor = "Field Worker"
        )

        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"message":"Unavailable"}"""))
        val firstRun = engine.syncNowBlocking(forceManual = true)
        assertEquals(1, firstRun.failed)

        val queuedAfterFail = syncRepo.getActiveQueue().single()
        assertEquals(1, queuedAfterFail.retryCount)
        assertTrue(queuedAfterFail.nextAttemptAt > System.currentTimeMillis())

        // Auto-sync before backoff window elapses skips ineligible operation
        val earlyAutoRun = engine.syncNowBlocking(forceManual = false)
        assertEquals(0, earlyAutoRun.attempted)

        // Manual retry succeeds using identical Idempotency-Key
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"serverVersion":1,"syncedAt":1765540005000}"""))
        val secondRun = engine.syncNowBlocking(forceManual = true)
        assertEquals(1, secondRun.succeeded)

        val req1 = server.takeRequest()
        val req2 = server.takeRequest()
        assertEquals(submitted.idempotencyKey, req1.getHeader("Idempotency-Key"))
        assertEquals(submitted.idempotencyKey, req2.getHeader("Idempotency-Key"))
    }

    @Test
    fun conflict409IsDetectedForManualResolutionAndCanResolveServerWins() = runTest {
        val baseUrl = server.url("").toString().trimEnd('/')
        prefs.saveBackendUrl(baseUrl)
        prefs.setConflictPolicy(ConflictResolutionPolicy.MANUAL)

        surveyRepo.submitSurvey(
            SurveyResponse(
                recordId = "rec-conflict",
                formId = "form_crop_inspection",
                formTitle = "Crop health check",
                answers = mapOf("f_plot_name" to "Local Value")
            ),
            actor = "Field Worker"
        )

        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """
                {
                  "serverVersion": 4,
                  "message": "Server has newer version",
                  "serverRecord": {
                    "serverVersion": 4,
                    "answers": {"f_plot_name": "Server Value"}
                  }
                }
                """.trimIndent()
            )
        )

        val summary = engine.syncNowBlocking(forceManual = true)
        assertEquals(1, summary.conflicts)

        val conflicted = surveyRepo.getResponseById("rec-conflict")!!
        assertTrue(conflicted.hasConflict)
        assertEquals(SyncStatus.CONFLICT, conflicted.syncStatus)
        assertNotNull(conflicted.serverPayloadJson)

        syncRepo.resolveConflictUseServer("rec-conflict", "Supervisor")
        val resolved = surveyRepo.getResponseById("rec-conflict")!!
        assertFalse(resolved.hasConflict)
        assertEquals(SyncStatus.SYNCED, resolved.syncStatus)
        assertEquals("Server Value", resolved.answers["f_plot_name"])
    }

    @Test
    fun networkReconnectionTriggersAutomaticSyncWhenConfigured() = runTest {
        val baseUrl = server.url("").toString().trimEnd('/')
        prefs.saveBackendUrl(baseUrl)
        prefs.setAutoSyncEnabled(true)

        network.setOnline(false)
        delay(100)

        surveyRepo.submitSurvey(
            SurveyResponse(
                recordId = "rec-auto",
                formId = "form_crop_inspection",
                formTitle = "Crop health check",
                answers = mapOf("f_plot_name" to "Offline Plot")
            ),
            actor = "Field Worker"
        )

        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"serverVersion":1,"syncedAt":1765540010000}"""))
        network.setOnline(true)

        var attempts = 0
        while (attempts < 30 && surveyRepo.getResponseById("rec-auto")?.syncStatus != SyncStatus.SYNCED) {
            delay(100)
            attempts++
        }

        assertEquals(SyncStatus.SYNCED, surveyRepo.getResponseById("rec-auto")?.syncStatus)
    }

    @Test
    fun httpsTlsSubmissionSucceedsOverMockHttpsServer() = runTest {
        val localhostCert = HeldCertificate.Builder()
            .addSubjectAlternativeName(InetAddress.getByName("localhost").canonicalHostName)
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
        val serverCerts = HandshakeCertificates.Builder()
            .heldCertificate(localhostCert)
            .build()
        val clientCerts = HandshakeCertificates.Builder()
            .addTrustedCertificate(localhostCert.certificate)
            .build()

        val tlsServer = MockWebServer()
        tlsServer.useHttps(serverCerts.sslSocketFactory(), false)
        tlsServer.start()
        try {
            val tlsClient = OkHttpClient.Builder()
                .sslSocketFactory(clientCerts.sslSocketFactory(), clientCerts.trustManager)
                .build()
            val tlsEngine = SyncEngine(
                context = context,
                surveyRepository = surveyRepo,
                syncRepository = syncRepo,
                apiClient = FieldSyncApiClient(tlsClient),
                prefs = prefs,
                networkMonitor = network,
                ioDispatcher = Dispatchers.IO,
                enableWorkScheduling = false
            )
            try {
                val httpsUrl = tlsServer.url("").toString().trimEnd('/')
                assertTrue(httpsUrl.startsWith("https://"))
                prefs.saveBackendUrl(httpsUrl)
                prefs.saveAuthToken("tls-token")

                surveyRepo.submitSurvey(
                    SurveyResponse(
                        recordId = "rec-https",
                        formId = "form_crop_inspection",
                        formTitle = "Crop health check",
                        answers = mapOf("f_plot_name" to "HTTPS Plot")
                    ),
                    actor = "Field Worker"
                )

                tlsServer.enqueue(MockResponse().setResponseCode(201).setBody("""{"serverVersion":2,"syncedAt":1765540020000}"""))
                val summary = tlsEngine.syncNowBlocking(forceManual = true)
                assertEquals(1, summary.succeeded)
                assertEquals(SyncStatus.SYNCED, surveyRepo.getResponseById("rec-https")?.syncStatus)
            } finally {
                tlsEngine.close()
            }
        } finally {
            tlsServer.shutdown()
        }
    }
}
