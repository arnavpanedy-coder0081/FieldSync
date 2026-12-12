# FieldSync Screenshots

No Android emulator (AVD) or physical ADB device was connected in the build environment used for this upgrade, so live device screenshots were not captured or fabricated.

To capture screenshots locally in Android Studio or via `adb`:

1. Launch an Android emulator (API 24–37) or connect a device with USB debugging enabled.
2. Install and launch the debug build:
   ```powershell
   ./gradlew.bat installDebug
   ```
3. Capture screens via Android Studio's **Logcat / Device Explorer -> Screenshot** button or:
   ```powershell
   adb exec-out screencap -p > docs/screenshots/home.png
   ```

Recommended screens to capture after launching on a device:
- `Home` (offline/online status banner, summary grid, quick draft resume)
- `Surveys` & `Form Builder` (category filter chips, custom dynamic form editor)
- `Survey Form` (photo preview, voice note player, finger-drawn signature pad, dark/light theme)
- `Submitted Records` & `Record Detail / Conflict Resolution`
- `Sync Center` & `Settings & Security`
