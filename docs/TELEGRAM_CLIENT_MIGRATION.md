# NeroGram Telegram client migration

## Goal

Replace the current Jetpack Compose messenger shell with a native Android client based on the official Telegram for Android source. Preserve the NeroGram brand and keep the existing NeroGram Ktor/PostgreSQL service as a separate product backend.

This document is a migration plan, not a claim that the Telegram source has already been integrated.

## Verified repository state

- The current `:app` module is a Kotlin/Jetpack Compose application (`app/build.gradle.kts`).
- The current backend is a separate Ktor/PostgreSQL service (`:server`).
- `UPSTREAM.md` identifies the current app as an independent messenger; it does not implement Telegram MTProto.
- No Telegram Android source tree (`TMessagesProj`, `org.telegram.messenger`, native Telegram/JNI code) is currently present in this repository.

## Target architecture

1. **Telegram client core**: import the official Telegram Android source tree, including its native/JNI components and required submodules. Keep its MTProto networking and Telegram account/session model intact.
2. **NeroGram Android identity**: change only the app branding, launcher resources, application identifiers where safe, and NeroGram-specific screens. Do not replace Telegram's networking layer with the existing Ktor API.
3. **NeroGram services**: retain the existing Ktor/PostgreSQL backend for NeroGram-only features such as Stars, Premium, marketplace, virtual-number catalogue, bot integration, and OWNER administration.
4. **Account linking**: link a Telegram account to a NeroGram account through a separate, explicit, revocable authentication flow. Never send Telegram login codes or 2FA passwords to the NeroGram backend or bot.
5. **Build and release**: build the native Telegram app in a dedicated CI job, verify the APK signature, publish source and license notices, and publish the resulting APK only after the build succeeds.

## Migration sequence

- [x] Import a pinned official Telegram Android source revision as `upstream/Telegram` with its required submodules.
- [x] Record upstream repository, commit SHA, license, and notices.
- [ ] Create a standalone NeroGram application flavor/package without breaking upstream build variants.
- [ ] Set `NEROGRAM_API_ID` and `NEROGRAM_API_HASH` as GitHub Actions repository secrets; never commit credentials. The CI configuration script validates and applies them to the fork build.
- [ ] Complete the untouched upstream client CI build to establish a reproducible baseline.
- [ ] Apply NeroGram branding and verify install/launch/login.
- [ ] Add a narrowly scoped NeroGram service client for NeroGram-only features.
- [ ] Port OWNER authorization and admin screens without granting privileges based only on a client-side flag.
- [ ] Run Android build, install, login, chat, media, notification, and regression checks before replacing the existing APK workflow.

## Current source pin

- Upstream: `https://github.com/TelegramMessenger/Telegram-Android`
- Commit: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- Submodule path: `upstream/Telegram`
- CI workflow: `.github/workflows/telegram-upstream-baseline.yml`

The source is now tracked as a Git submodule. It is not yet merged into the current Android app module; the dedicated workflow first builds the upstream Android app. The fork-configuration script changes the package ID and API credentials only when both repository secrets are supplied. Branding, Firebase/push configuration, NeroGram service integration, and device smoke tests remain separate work.
## Important boundaries

- A Telegram client connected to Telegram's servers is not a self-hosted Telegram server. The existing NeroGram Ktor backend cannot accept Telegram MTProto sessions or transparently store Telegram chats.
- Do not claim Telegram chats, calls, or notifications are served by NeroGram's own backend.
- Do not remove the current app or release workflow until the native client builds and passes smoke tests.
- Telegram-derived code must retain its applicable GPLv2 notices and corresponding source obligations.
