# FieldSync Architecture

FieldSync is structured around a layered **MVVM + Repository + Offline-First Sync** architecture designed so field workers can capture, validate, encrypt, and export complex surveys reliably with zero network connectivity.

## Layer Diagram

```mermaid
flowchart TD
    UI["Jetpack Compose UI & NavHost<br/>Home, Surveys, FormBuilder, SurveyForm, Drafts, Submitted, RecordDetail, SyncCenter, Settings"]
    VM["FieldSyncViewModel<br/>Reactive StateFlows, debounced draft persistence, validation & media orchestration"]
    REPOS["Repositories<br/>FormRepository • SurveyRepository • SyncRepository"]
    SEC["Security Layer<br/>AndroidKeystoreCryptoProvider AES-256-GCM • SecurePreferences • PinHasher • InputSanitizer"]
    DB["Room Database v2 (FieldSyncDatabase)<br/>form_templates • survey_records • attachments • sync_queue • submission_history • audit_events"]
    MEDIA["Local Media & Export<br/>MediaStorageManager (FileProvider) • ExportFormatter (CSV / JSON)"]
    SYNC["Offline-First Sync Engine<br/>SyncEngine • NetworkMonitor • BackoffCalculator • FieldSyncWorker (WorkManager)"]
    API["FieldSyncApiClient (OkHttp)<br/>HTTPS REST + Multipart Attachments + Idempotency-Key + 409 Conflict Detection"]

    UI --> VM
    VM --> REPOS
    VM --> MEDIA
    VM --> SYNC
    REPOS --> DB
    REPOS --> SEC
    SYNC --> REPOS
    SYNC --> API
    SYNC --> SEC
```

## Key Architectural Guarantees

1. **Local Source of Truth**: Every UI list (`forms`, `responses`, `syncOperations`, `submissionHistory`, `auditEvents`) is backed directly by reactive Room `Flow`s via `StateFlow`. Network operations never mutate UI state without persisting to Room first.
2. **Explicit Dependency Graph**: `FieldSyncApplication` initializes a single `AppContainer` graph. `FieldSyncViewModel.factory(application)` injects `AppContainer`, allowing Robolectric and JVM tests to supply an in-memory Room database, `JvmAesGcmCryptoProvider`, and OkHttp `MockWebServer`.
3. **Lifecycle & Concurrency Safety**:
   - Draft updates are debounced and persisted on `Dispatchers.IO` inside Room transactions.
   - `SyncEngine` serializes synchronization runs with a Kotlin `Mutex` and schedules background retries via `WorkManager` (`ExistingWorkPolicy.KEEP`, exponential backoff, network constraints).
   - `MediaRecorder` and `MediaPlayer` instances in `SurveyFormScreen` and `RecordDetailScreen` are released via `DisposableEffect` when leaving composition.
4. **Honest Sync Boundary**: If no backend server URL is configured in `Settings`, `SyncEngine` stays in `ConnectivityState.SYNC_UNAVAILABLE` and never marks records `SYNCED`.
