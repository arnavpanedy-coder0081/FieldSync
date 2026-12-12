# FieldSync

FieldSync is an **offline-first Android field data collection application** built with Kotlin, Jetpack Compose, Room, WorkManager, and OkHttp. It lets field workers complete dynamic checklists, attach photos, voice notes, and finger-drawn signatures, export records, and synchronize reliably with an HTTPS backend when connectivity returns.

## Implemented Capabilities

### Offline-First Local Storage & Security
- **Room Database (`FieldSyncDatabase` v2)**: Stores form templates (`form_templates`), survey drafts and completed records (`survey_records`), binary attachment metadata (`attachments`), persistent deduplicated sync operations (`sync_queue`), immutable sync/submission history (`submission_history`), and audit trails (`audit_events`).
- **Encryption at Rest**: Survey answers and conflict payloads in Room, plus backend URLs and Bearer tokens in `SecurePreferences`, are encrypted using AES-256-GCM via **Android Keystore** (`AndroidKeystoreCryptoProvider`).
- **Safe Legacy Upgrade**: `LegacyJsonMigrator` automatically migrates existing `filesDir/fieldsync_data/*.json` files into Room inside a transaction, reopens unverified legacy `SYNCED` records (`serverVersion == 0`), and archives originals as `*.migrated`.
- **Backup & Transport Security**: `android:allowBackup="false"`, explicit `backup_rules.xml` & `data_extraction_rules.xml` exclusions, HTTPS enforcement via `network_security_config.xml`, input sanitization, and optional salted PBKDF2 supervisor/admin PIN lock.

### Synchronization Engine
- **Real REST Sync Client (`FieldSyncApiClient`)**: OkHttp client supporting `/api/v1/health`, multipart `/api/v1/attachments` with SHA-256 checksums, and `/api/v1/submissions` with `Authorization: Bearer` and `Idempotency-Key` headers.
- **Reconnection & Background Sync**: `NetworkMonitor` tracks live transport (`Wi-Fi`, `Cellular`, `Offline`) and triggers automatic sync on reconnection when configured; `FieldSyncWorker` (`WorkManager`) schedules constraint-aware background retries.
- **Backoff & Conflicts**: `BackoffCalculator` implements exponential backoff with jitter up to 5 attempts; `409 Conflict` responses surface side-by-side comparison (`Keep Local` / `Use Server` / automatic policy).
- **Honest Sync State**: When no server URL is configured, FieldSync reports `Sync service is not configured` (`SYNC_UNAVAILABLE`) and never fakes synced records.

### Mobile Features
- **Dynamic Form Builder**: Create, edit, and customize forms with sections and all 10 field types (`TEXT`, `NUMBER`, `STEPPER_COUNTER`, `SINGLE_CHOICE`, `MULTI_CHOICE`, `RATING_STARS`, `DATE_PICKER`, `PHOTO_CAPTURE`, `VOICE_NOTE`, `SIGNATURE`).
- **Rich Capture**: Just-in-time `CAMERA` and `RECORD_AUDIO` runtime permissions, `FileProvider` camera capture + Photo Picker, `MediaRecorder`/`MediaPlayer` voice notes, and finger-drawn PNG signature capture.
- **Navigation, Themes & Accessibility**: Compose `NavHost` navigation, System / Light / Dark themes, Large Font Size mode, Android Text-to-Speech prompts, search & status filtering, and RFC-4180 CSV / JSON export via Storage Access Framework and Share Sheet.

## Documentation

- [How to Use FieldSync (Offline & HTTPS Sync)](docs/HOW_TO_USE.md)
- [Architecture Overview](docs/ARCHITECTURE.md)
- [Database Design & Migrations](docs/DATABASE_DESIGN.md)
- [Backend API Contract](docs/API_CONTRACT.md)
- [Reference HTTPS Server](backend/reference_server.py)
- [Installation & Build Guide](docs/INSTALLATION.md)
- [Testing Guide](docs/TESTING_GUIDE.md)
- [Known Limitations](docs/KNOWN_LIMITATIONS.md)
- [Screenshots Guide](docs/SCREENSHOTS.md)

## Quick Build & Test

```powershell
./gradlew.bat testDebugUnitTest assembleDebug
```

See [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md) for backend setup requirements and hardware/emulator test notes.
