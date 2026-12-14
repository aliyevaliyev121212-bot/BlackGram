# NEROGRAM Android client source audit

Audit date: 2026-12-14
Upstream inspected: https://github.com/SandyTAP/owpengram-android-client (main)

## Repository layout confirmed

- `TMessagesProj`: core Telegram-derived Android library and native JNI sources.
- `TMessagesProj_App`: Android application module.
- `TMessagesProj/src/main/AndroidManifest.xml`: core manifest.
- `TMessagesProj/config/debug` and `TMessagesProj/config/release`: build-type manifest overrides.
- `TMessagesProj/src/main/res`: Android resource tree, including drawable density variants.
- Root `settings.gradle` includes the core and application modules plus Huawei, HockeyApp, standalone, and test modules.

This is a full native Telegram-derived Android client, not a small wrapper. Rebranding must preserve the MTProto implementation and the upstream license notices.

## Confirmed build configuration

- Android Gradle Plugin: 8.6.1.
- compileSdk/build tools: 35 / 35.0.0.
- minSdk: 21.
- Current application ID in root `gradle.properties`: `com.sandydev.sumegram`.
- Current Gradle namespace: `org.telegram.messenger.regular`.
- Current APK output filename in app Gradle script is branded for the upstream app and must be changed for NEROGRAM.
- The app module reads signing properties from the root Gradle properties file and points to a release keystore under `TMessagesProj/config`.

## Critical security cleanup before any NEROGRAM build

The inspected upstream `gradle.properties` contains literal signing-password values committed to the public source. Do not copy those values into NEROGRAM, do not reuse the upstream signing identity, and do not publish a NEROGRAM keystore or passwords in Git.

For the NEROGRAM fork:
1. Remove signing secrets from tracked Gradle files.
2. Load signing values from GitHub Actions secrets or an untracked local properties file.
3. Generate a new NEROGRAM signing key owned by the project operator.
4. Keep the keystore outside version control and back it up securely.
5. If upstream's exposed signing values protect a real key, the upstream maintainer should rotate that key and remove the leaked values from history where appropriate.

The public source listing inspected for the release config directory showed manifest files; do not assume the upstream release keystore is available or safe to use.

## NEROGRAM branding change set

After creating a separate NEROGRAM-owned fork:
1. Change `APP_PACKAGE` to a unique NEROGRAM application ID.
2. Change the Android namespace and any package-dependent manifest/provider authorities consistently.
3. Replace app display name, notification labels, splash assets, launcher icons, and store artwork with NEROGRAM branding.
4. Replace the upstream APK output filename with `NEROGRAM.apk`.
5. Keep all server-selection and server-info discovery code intact; do not replace MTProto with the old Ktor API base URL.
6. Remove or replace upstream default server presets so the intended first-run path points to NEROGRAM's own deployed server.
7. Review Firebase / push configuration and app-specific API credentials; do not ship upstream project identifiers as if they belonged to NEROGRAM.
8. Preserve GPL-2.0 notices and publish the corresponding modified source with distributed builds.

## Verification gates

Do not call the NEROGRAM APK complete until:
- a clean debug build succeeds from the NEROGRAM fork;
- the APK installs and launches on Android;
- it discovers the deployed NEROGRAM server and completes registration/login;
- private chats, groups, media upload/download, notifications, and reconnect are tested against that server;
- the exact APK artifact and source commit are recorded.

## Current status

This is a source audit and implementation checklist only. No fork has been created, no branding changes have been committed to the upstream client, no server has been deployed, and no NEROGRAM APK has been built or runtime-tested.
