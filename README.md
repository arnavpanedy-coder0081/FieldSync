# FieldSync

FieldSync is an Android app for completing field checklists when a connection is unreliable. Drafts and submitted records are kept in the app's private storage on the device.

## What works

- Browse the included agriculture, equipment and community asset forms.
- Save and resume drafts across app restarts.
- Validate required text, choice and numeric answers before submission.
- Keep completed records in a local sync queue.
- Show the device's validated network state and simulate offline mode for manual checks.
- Change text size and use Android text to speech prompts.
- Write JSON data atomically and preserve the original file when it cannot be read.

## Not connected yet

There is no server endpoint, authentication service or conflict protocol in this project. FieldSync does not upload records; it keeps them on the device and reports sync as unavailable. Photo capture, audio recording and drawn signatures are not implemented. The corresponding sample form controls are disabled or replaced with a simple confirmation.

The role selector is a local display preference. It does not provide access control or identify a real user. Do not use it as an authorization boundary.

## Build

Open the folder in Android Studio with Android SDK 37 installed. The Gradle daemon configuration requests JDK 25. From a terminal, run:

```powershell
./gradlew.bat test assembleDebug
```

`local.properties`, Google Services configuration and generated APKs are machine-specific and should not be committed.

## Project layout

- `app/src/main/java/.../data/models`: survey forms, responses, sync states and validation.
- `app/src/main/java/.../data/local`: private on-device JSON persistence and included forms.
- `app/src/main/java/.../data/sync`: network state monitoring and the sync boundary.
- `app/src/main/java/.../ui`: Compose screens, navigation and theme.
- `app/src/test`: JVM tests for required-field validation.

## Before a public release

Add and test an authenticated backend API, retry and conflict rules, real photo/audio capture, a real signature input, and an export or recovery path for local records. Review the current role selector before presenting it as a security feature. No license is included yet.
