# Known Limitations & Scope Notes

1. **No Bundled Backend Server**:
   - This repository contains the Android client and a fully documented REST API contract (`docs/API_CONTRACT.md`). Live server synchronization requires deploying a compatible HTTPS backend and entering its URL and Bearer token in **Settings**.
   - Until a server is configured, `SyncEngine` reports `SYNC_UNAVAILABLE` and keeps submitted records safely in the local Room queue.

2. **Hardware Camera & Microphone Capture**:
   - Photo capture (`ActivityResultContracts.TakePicture`) and audio recording (`MediaRecorder`) rely on device camera/microphone hardware and user-granted runtime permissions.
   - Automated tests in this session run on JVM + Robolectric (`MockWebServer` for HTTP sync, in-memory Room for database & migration tests); physical device / emulator instrumented runs (`connectedDebugAndroidTest`) were not executed in this environment because no Android Virtual Device or physical ADB device is attached.

3. **Client-Side Role Switcher vs. Server Authorization**:
   - Switching between `Field Worker`, `Supervisor`, and `Administrator` changes the local workspace UI.
   - An optional salted PBKDF2 PIN lock protects local role elevation and destructive storage resets, but true multi-user authorization depends on server-issued JWT/Bearer credentials when connected to a backend.

4. **Screenshots**:
   - No emulator or attached device was available during this session to capture live screen renders; see `docs/SCREENSHOTS.md`.
