# 📊 Retrospective: Update, PackageParser & Parse Errors on Android 5.1 (DOOGEE X3, Alps MT6580)

> **Author:** Vladimir Bulantsev (@GinCz) & AI Engineering Standard  
> **Project:** GIN-Telegram-Bot (`com.gincz.telegrambot`)  
> **Target Device:** #08 in Registry (DOOGEE X3, Android 5.1 Lollipop, API 22, 32-bit ARMv7, Alps MediaTek MT6580)  
> **Date:** 2026-11-28  
> **Repositories:**  
> - Private: [GinCz/Secret_Privat — Android/GIN-Telegram-Bot](https://github.com/GinCz/Secret_Privat/tree/main/Android/GIN-Telegram-Bot)  
> - Public: [GinCz/Android — GIN-Telegram-Bot](https://github.com/GinCz/Android/tree/main/GIN-Telegram-Bot)

---

## 📌 1. Introduction & Problem Summary

When attempting to update `GIN-Telegram-Bot` on **DOOGEE X3 (Device 08, Android 5.1 Lollipop, API 22)** via either the in-app "Update" button or direct installation of downloaded APKs, Android displays:
> **"Parse error. There was a problem parsing the package."** (`INSTALL_PARSE_FAILED_...`).

Currently, **v002** is installed and running reliably on the device (forwarding SMS to Telegram, handling `BootReceiver`, maintaining Heartbeat). However, subsequent builds (**v003–v008**) failed to install on top of it.

This document records the complete technical timeline across versions, evaluates recommendations, analyzes root causes, and provides a deterministic diagnostic checklist.

---

## 🧩 2. Version Matrix & Results

| Version | Release Changes | In-App Update from v002 | Direct APK Install (Browser / File Manager) | Root Cause |
|---|---|---|---|---|
| **v002** | Full bot, added `UpdateManager` and `v002` button | — *(baseline running on device)* | Installed manually earlier | Downloads to private cache `/data/data/...` (`0700` permissions). `file://` URI blocked by Linux kernel for system installer (`EACCES`). |
| **v003** | Dual SIM support, Telegram recipient field | ❌ Parse error | Not tested separately | v002 downloader tries to pass file from `/data/data/...`. |
| **v004** | Masked bot token, large fonts, adaptive icons | ❌ Parse error | ❌ Parse error | 1) v002 downloader lacks access.<br>2) `<adaptive-icon>` (API 26+) and `android:roundIcon` (API 25+) crash `PackageParser` on Android 5.1. |
| **v005** | Moved download to `activity.getExternalCacheDir()` | ❌ Parse error | ❌ Parse error | 1) Device still runs v002 bytecode.<br>2) Incompatible resources (`roundIcon`) still present in APK. |
| **v006** | Removed `roundIcon`, pure raster PNGs, cleaned `META-INF`, v1+v2 signing | ❌ Parse error | ❌ Parse error | 1) Device runs v002.<br>2) `isShrinkResources = true` + R8 created `INVALID TYPE CONFIG` gaps in `resources.arsc`, crashing C++ `AssetManager` on Android 5.1. |
| **v007** | Disabled R8 Shrinker (`isShrinkResources = false`, `isMinifyEnabled = false`), Java 1.8 bytecode, `zipalign 4` | ❌ Parse error from v002 | ❌ Parse error | 1) v002 caller bug.<br>2) Direct install: possible impact of `android:usesCleartextTraffic="false"` (API 23+) or TLS drop in legacy browser. |
| **v008** | Cascaded external cache selection, `ClipData` URI grants, `setReadable` | ❌ Parse error from v002 | ❌ Parse error | 1) v002 caller bug.<br>2) Direct install: requires manifest and MediaTek MT6580 packaging verification. |

---

## 🔍 3. Evaluation of Diagnostic Proposals

### 3.1. Confirmed Findings
1. **Exact v002 Defect Identification:**  
   In v002 `UpdateManager.java`, the file was downloaded to the private directory:
   ```java
   File updatesDir = new File(activity.getCacheDir(), "updates");
   ```
   Directory `/data/data/com.gincz.telegrambot/` has permissions `0700` (`drwx------`) owned exclusively by the app UID.
2. **`file://` Access Failure:**  
   On Android 5.1, v002 executed:
   ```java
   if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
       return Uri.parse("content://...");
   } else {
       return Uri.fromFile(file);
   }
   ```
   System `com.android.packageinstaller` runs under a different UID (`system` or `u0_aXX`) and receives `EACCES (Permission Denied)` when opening `file:///data/data/...`, immediately failing with a Parse Error.

### 3.2. Incorrect or Incomplete Assumptions
1. **Testing Deadlock ("v002 ➔ v007/v008"):**  
   Testing an in-app update from v002 to v007/v008 via the button on DOOGEE X3 is **physically impossible**: pressing "Update" executes the **bytecode compiled inside v002**, which always writes to `/data/data/...`. A new server APK cannot alter the running code of v002.
2. **Risk of Forcing `content://` on Android 5.1:**  
   On AOSP Android 5.1 and MediaTek MT6580 (Alps) ROMs, `PackageInstallerActivity` expects `file://` and opens packages via `new File(packageUri.getPath())`. Full `ContentResolver` streaming (`InstallStaging`) was introduced in **Android 7.0 (API 24)**; passing `content://` on Android 5.1 often crashes the installer.
3. **Adopted in v008:**  
   - Added `intent.setClipData(android.content.ClipData.newRawUri("", apkUri))` to reliably propagate `FLAG_GRANT_READ_URI_PERMISSION`.

---

## 🛠 4. Version-by-Version Timeline

### v002 (Baseline Working Version)
- Full incoming SMS forwarding to Telegram via bot.
- Background `NotificationListenerService` and `HeartbeatManager`.
- Initial `UpdateManager` (`getCacheDir()` + `Uri.fromFile()`).

### v003
- Added SIM 1 and SIM 2 phone number settings.
- Added Telegram recipient field.

### v004
- Bot Token UI protection: masked with `••••••••••••` and protected edit dialog.
- Large fonts for DOOGEE X3 readability.
- Vector icon in Telegram gradient.  
  *Release Defect:* Added `android:roundIcon` and adaptive XML icons (`mipmap-anydpi-v26`), incompatible with Android 5.1.

### v005
- First OTA fix attempt: moved download to `activity.getExternalCacheDir()`.
- Applied `setReadable(true, false)` and `setExecutable(true, false)`.

### v006
- Removed `android:roundIcon`.
- Removed `mipmap-anydpi-v26`, switched to monolithic raster PNGs (`mdpi`–`xxxhdpi`).
- Stripped unsigned Gradle metadata (`app-metadata.properties`, `version-control-info.textproto`) from `META-INF`.
- Lowered `targetSdk` from 35 to 33.  
  *Hidden Defect:* `isMinifyEnabled = true` and `isShrinkResources = true` remained enabled. AGP 8.7 Resource Shrinker produced `INVALID TYPE CONFIG` gaps in `resources.arsc`, crashing Android 5.1's native C++ `AssetManager`.

### v007
- Disabled Resource Shrinker and R8 Minify (`isShrinkResources = false`, `isMinifyEnabled = false`), restoring contiguous `resources.arsc`.
- Fixed `compileOptions` to `JavaVersion.VERSION_1_8`.
- Removed deprecated `android.enableR8` from `gradle.properties`.
- Applied dual `v1 (JAR) + v2 (APK Signature Scheme)` signing via `apksigner`.

### v008
- Implemented 4-tier download directory cascade in `UpdateManager.java`:
  1. `activity.getExternalCacheDir()` (`/storage/emulated/0/Android/data/.../cache/updates/`);
  2. `activity.getExternalFilesDir(null)` (`/storage/emulated/0/Android/data/.../files/updates/`);
  3. `Environment.getExternalStoragePublicDirectory(DIRECTORY_DOWNLOADS)` (`/storage/emulated/0/Download/updates/`);
  4. Fallback to `activity.getCacheDir()`.
- Added `intent.setClipData(ClipData.newRawUri("", apkUri))` with `FLAG_GRANT_READ_URI_PERMISSION` in `installApk()`.
- Synchronized paths in `GenericFileProvider.java`.

---

## 🔬 5. Deep Technical Triage: Remaining Parse Error Causes

### Scenario A: User Taps "Update" Inside v002
* **Cause:** Device runs **v002** bytecode, hardcoded to `/data/data/com.gincz.telegrambot/cache/updates/` + `file://`.
* Linux kernel blocks installer access (`EACCES`).
* **Resolution:** In-app update from v002 is impossible; requires one-time external installation of the new version.

### Scenario B: User Installs v007/v008 APK Directly (Browser / File Manager)
If direct installation still triggers a Parse Error on Android 5.1 (Alps MT6580), root causes include:

1. **`android:usesCleartextTraffic="false"` in `AndroidManifest.xml`:**
   - Introduced in **Android 6.0 Marshmallow (API 23)**.
   - Custom MediaTek MT6580 Android 5.1 (API 22) manifest parsers with strict XML validation can throw on unknown `<application>` attributes.
   - *Action:* Remove `android:usesCleartextTraffic="false"` from the manifest.

2. **Truncated Download via Legacy Android 5.1 Browser TLS Stack:**
   - Built-in Android 5.1 browsers often fail on TLS 1.3 / Cloudflare HTTP/2 ciphers, truncating the APK or saving `.bin`.
   - *Action:* Verify exact APK byte size on device or transfer via USB / ADB / Telegram.

3. **Keystore Signature Mismatch:**
   - If v002 was signed with `debug.keystore` while v007/v008 use release `gin_telegram_bot.keystore`, Package Manager rejects the update. Legacy Alps ROMs sometimes mask `INSTALL_FAILED_UPDATE_INCOMPATIBLE` as a generic Parse Error.
   - *Action:* Check v002 certificate fingerprint via `dumpsys package com.gincz.telegrambot`.

4. **D8 Desugaring & ART Bytecode:**
   - AGP 8.7 D8 compiler may emit Java 8 instructions requiring `coreLibraryDesugaring` for API 21/22.

---

## 🎯 6. Actionable Diagnostic Checklist

1. **Strip API 23+ Attributes from `AndroidManifest.xml`:**
   - Remove `android:usesCleartextTraffic="false"`.
   - Ensure no attributes newer than API 21 remain.
2. **Verify APK Integrity & Byte Size:**
   - Confirm the APK is not truncated during transfer.
3. **Install via ADB (Deterministic Error Code):**
   - Connect DOOGEE X3 via USB and run:
     ```cmd
     adb install -r GIN-Telegram-Bot_v008.apk
     ```
   - ADB outputs the exact system error code (e.g., `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, `INSTALL_PARSE_FAILED_UNEXPECTED_EXCEPTION`, or exact manifest line).
4. **Follow Version Increment Policy:**
   - Increment version (`v009+`) on every code change and deliver to `/MEGA/DOCS/desktop/`.
