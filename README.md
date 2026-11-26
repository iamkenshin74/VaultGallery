# VaultGallery — Private Offline Android Gallery App

**VaultGallery** is a native Kotlin + Jetpack Compose + Material 3 Android gallery application designed for maximum offline privacy, encrypted media storage, and a polished AMOLED-friendly user experience.

## Privacy & Security Architecture

- **Zero Internet Permission**: `AndroidManifest.xml` intentionally omits `android.permission.INTERNET`, `allowBackup="false"`, and `data_extraction_rules.xml` excludes all app data from cloud backups and device transfers.
- **App-Private Internal Storage**: Imported photos and videos are copied into `context.filesDir/private_media/` and `context.filesDir/thumbnails/`. Original files in your phone's gallery remain untouched, and private copies never appear in MediaStore, Google Photos, WhatsApp, or Telegram pickers.
- **AES-256-GCM Private Vault**: Vault items and their thumbnails are encrypted in `filesDir/vault_media/` and `filesDir/vault_thumbs/` using chunked authenticated AES-256-GCM backed by `AndroidKeyStore`.
- **In-Memory Encrypted Video Playback**: `EncryptedMediaDataSource` streams encrypted Vault videos directly to **Media3 ExoPlayer** in memory without ever writing plaintext video files to disk.
- **Three Authentication Methods**:
  1. **PIN Lock** (4–8 digits, PBKDF2WithHmacSHA256 with 100,000 iterations + random salt)
  2. **Pattern Lock** (3×3 interactive Android-style grid, PBKDF2WithHmacSHA256)
  3. **Fingerprint Lock** (`BiometricPrompt` via `FragmentActivity`)
  - Includes offline **12-character Recovery Key**, failed-attempt cooldown lockout, and `BackHandler` bypass prevention.
- **Independent Locks & Auto-Lock**: Separate toggles for Main App Lock, Private Vault Lock, Private Albums Lock, Settings Lock, and Individual Album Locks, with configurable auto-lock timeouts (`Immediate on close`, `On app switch`, `30s`, `1m`, `5m`, `Manual`).
- **FLAG_SECURE**: Automatically blocks screenshots and hides previews in Android Recents on sensitive screens (and optionally app-wide).
- **Scoped Sharing**: Uses `FileProvider` restricted strictly to `cacheDir/shared_exports/`, creating temporary exports only when you explicitly share and cleaning them up automatically.

## How to Build the APK

### Option 1: Android Studio (Recommended)
1. Unzip `VaultGallery-Android-Project.zip`.
2. Open **Android Studio** (Ladybug / 2024.2 or newer) → **Open** → select the `VaultGallery` folder.
3. Let Gradle sync download the dependencies (AGP 8.7.3, Kotlin 2.0.21, Compose BOM, Room, Media3, Biometric, Security-Crypto).
4. Connect your Android device (Android 8.0+ / API 26+) or start an emulator.
5. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)** (or **Run ▶**).
   - Output APK: `app/build/outputs/apk/debug/app-debug.apk` (or `release/app-release.apk` when signed).

### Option 2: Command Line (Gradle)
If you have Android SDK (`ANDROID_HOME`) and Gradle installed locally:
```bash
cd VaultGallery
gradle assembleDebug
# Install directly to connected device:
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
