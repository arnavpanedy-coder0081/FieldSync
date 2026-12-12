# FieldSync Installation & Build Guide

## Prerequisites

- **JDK**: Java 25 (e.g., Android Studio JBR 25.0.3 or Temurin 25 — configured in `gradle/gradle-daemon-jvm.properties`)
- **Android SDK**:
  - `compileSdk`: 37 (`platforms;android-37`)
  - `minSdk`: 24 (Android 7.0 Nougat)
  - `targetSdk`: 37
- **Gradle**: Wrapper 9.6.0 (included via `./gradlew` / `./gradlew.bat`)

## Clone & Build

```powershell
git clone https://github.com/arnavpanedy-coder0081/FieldSync.git
cd FieldSync
```

Create `local.properties` (or open the project in Android Studio so it generates it automatically):

```properties
sdk.dir=C:\\Users\\<YOUR_USER>\\AppData\\Local\\Android\\Sdk
```

Build the debug APK:

```powershell
./gradlew.bat assembleDebug
```

Output APK location: `app/build/outputs/apk/debug/app-debug.apk`.

## Runtime Permissions

FieldSync requests permissions **just-in-time** when an action needs them:

- `ACCESS_NETWORK_STATE` & `INTERNET`: normal permissions for network reconnection detection and HTTPS sync.
- `CAMERA`: requested only when tapping **Camera** on a photo field (gallery selection via Photo Picker requires no camera permission).
- `RECORD_AUDIO`: requested only when tapping **Record Voice Note** on an audio field.

## Configuring Synchronization (Optional)

1. Open **Settings** -> **Backend Sync & Authentication**.
2. Enter your `https://` backend base URL and Bearer API token.
3. Tap **Test Server** to verify `/api/v1/health`, then **Save Config**.
4. Without a configured backend, FieldSync operates cleanly in local offline-first mode and preserves all records and attachments on-device.
