# FieldSync Testing Guide

## Test Suites

FieldSync includes automated tests across five layers:

1. **Domain, Validation, Security & Export Unit Tests**:
   - `SurveyValidatorTest`: required fields, numeric min/max bounds, date format, rating bounds, signature/photo/voice attachments, and Form Builder template validation.
   - `SecurityAndExportTest`: AES-256-GCM encryption round-trip, PBKDF2 PIN hashing/verification, HTTPS URL validation, path-traversal prevention, CSV RFC-4180 + formula-injection neutralization, and JSON export formatting.
2. **Room Database & Migration Tests**:
   - `FieldSyncDatabaseTest` (Robolectric + Room): CRUD for templates, encrypted records, cascading attachment deletes, unique `sync_queue` deduplication, submission history, and **explicit `MIGRATION_1_2` schema migration verification** from a raw v1 SQLite database to Room v2.
   - `LegacyJsonMigratorTest`: migrating legacy `responses.json`, `sync_queue.json`, and `audit_log.json` into Room, reopening legacy unverified `SYNCED` records (`serverVersion == 0`), and preserving corrupted JSON files untouched.
3. **Offline-First Sync Engine Tests**:
   - `SyncEngineTest` (OkHttp `MockWebServer` + `TestNetworkMonitor`):
     - Unconfigured server reports `SYNC_UNAVAILABLE` and keeps records locally.
     - Successful `201 Created` sends `Authorization: Bearer ...` and `Idempotency-Key`, uploads multipart attachments first, updates `serverVersion`, and logs `SYNC_SUCCEEDED`.
     - Transient `503` increments `retryCount`, computes exponential backoff `nextAttemptAt`, and retries with the same `Idempotency-Key`.
     - `409 Conflict` stores encrypted server payload and supports `MANUAL`, `CLIENT_WINS`, and `SERVER_WINS` resolution.
     - `401 Unauthorized` stops auto-retry and reports auth failure.
4. **ViewModel & Workflow Tests**:
   - `FieldSyncViewModelTest`: draft creation/auto-save/resume, validation blocking on incomplete required fields, survey submission enqueueing, custom Form Builder creation, conflict resolution, and data export.
5. **Compose UI Tests**:
   - `FieldSyncRobolectricUiTest` (JVM Robolectric + Compose `createComposeRule`): end-to-end Home -> Surveys -> Survey Form -> Drafts -> Sync Center -> Settings UI interaction checks.
   - `app/src/androidTest/java/com/example/fieldsync/FieldSyncUiTest.kt`: instrumented Compose UI tests ready for Android emulator/device or CI hardware runners.

## Commands

Run all JVM unit, database, migration, sync, ViewModel, and Robolectric UI tests:

```powershell
./gradlew.bat testDebugUnitTest --no-daemon
```

Build debug APK and instrumented test APK:

```powershell
./gradlew.bat assembleDebug assembleDebugAndroidTest --no-daemon
```

Run Android Lint:

```powershell
./gradlew.bat lintDebug --no-daemon
```
