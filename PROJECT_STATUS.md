# BlackGram project audit

Last reviewed: 2026-12-11

## Repositories found

| Repository | Observed contents | Decision |
|---|---|---|
| `BlackGram` | Project hub, README, upstream notes, and a 145 KB ZIP archive | Keep. Inspect the ZIP before removing or replacing it. |
| `BlackGram-source` | Large Android source tree based on official Telegram for Android, Gradle files, and Git submodule declarations | Keep. This is the current Android-client source base. |
| `BlackGram-Numbers-Bot` | Python Telegram bot, Render Blueprint, HTML Mini App, requirements | Keep. It is a separate service and is not a duplicate of the Android client. |

## Confirmed facts

- The Android source README identifies the code as Telegram for Android and documents Android Studio 2025.1.4, Android SDK 36, and NDK 27.2.12479018.
- The Android source declares multiple Git submodules. A complete checkout/build must initialize them recursively.
- The project hub's upstream notes explicitly say that the Android source had not yet been imported and that no BlackGram APK had been built. That note is historical and must be rechecked against the current source repository.
- The numbers bot calls the BlackGram API at `/internal/bot/register` and requires `API_BASE_URL`, `BOT_SECRET`, `BOT_TOKEN`, and Render webhook configuration.
- The numbers bot README describes +1, +222, and +52 as BlackGram-only identifiers, not ordinary phone lines. +888 is marked disabled/reserved.

## Cleanup decision

No source files, archives, repositories, or submodules were deleted during this audit. The ZIP in the project hub has not been inspected, so deleting it would risk losing unique work. The Android source and numbers bot are distinct components, not obvious junk.

## Next engineering steps

1. Inspect the project ZIP and compare its contents with the Android source and backend work.
2. Identify one canonical Android source branch and record its upstream commit.
3. Verify BlackGram application ID, app name, launcher icon, API configuration, and unofficial-client notices in the Android source.
4. Audit the backend/API contract expected by the numbers bot, especially account binding, login-code expiry, one-time use, rate limits, and bot-secret validation.
5. Add a reproducible GitHub Actions build using the documented Android toolchain and required submodules.
6. Build and test a debug APK before considering release signing or deployment.

## Safety rule

Keep production secrets out of Git. Do not add fake telephone-number/SMS claims: BlackGram identifiers must be described as app-specific identifiers unless real phone-number routing is actually provided.
