# NeroGram Telegram client migration

## Goal

Replace the independent Jetpack Compose messenger shell with a native Android client based on the official Telegram for Android source. Preserve the NeroGram brand and keep the existing NeroGram Ktor/PostgreSQL service separate from Telegram MTProto.

## Verified repository state (2026-12-12)

- The existing root `:app` module is still an independent Jetpack Compose messenger; it has not been replaced.
- The official Telegram Android source is tracked as the `upstream/Telegram` Git submodule, pinned to commit `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- CI successfully built the upstream `:TMessagesProj_App:assembleAfatDebug` target after applying the NeroGram display labels.
- Successful run: https://github.com/aliyevaliyev121212-bot/BlackGram/actions/runs/48981806974
- Artifact: `telegram-upstream-baseline-debug` (about 146 MB; expires 2026-12-19).
- The successful baseline build did **not** receive `NEROGRAM_API_ID` / `NEROGRAM_API_HASH` from GitHub Secrets. Therefore the application package identity remains the upstream Telegram identity; only the visible app labels were changed.
- No device installation, Telegram sign-in, push notification, or end-to-end chat smoke test has been performed.
- The existing Ktor/PostgreSQL backend remains a separate service.

## Target architecture

1. **Telegram client core:** retain upstream MTProto, Telegram sessions, chats, contacts, calls, Telegram Stars, Premium, gifts, and collectible data.
2. **NeroGram identity:** use a dedicated package/application identity and branded launcher resources after the fork credentials and Firebase/push configuration are correctly supplied.
3. **NeroGram services:** use the existing Ktor/PostgreSQL backend only for NeroGram-specific wallet coins, contests, NeroGram collectibles, statistics, moderation, and OWNER administration.
4. **Account linking:** use an explicit, revocable NeroGram account-linking flow. Never send Telegram login codes, 2FA passwords, or MTProto authorization keys to NeroGram.
5. **Authorization:** every privileged OWNER action must be authorized by the server, audited, and independent of Telegram account privileges.
6. **Release:** publish a NeroGram APK only after package identity, signing, source/license notices, installation, and smoke tests are verified.

## Migration checklist

- [x] Import and pin official Telegram Android source with required submodules.
- [x] Record upstream source, commit, and GPL license obligations.
- [x] Build upstream Telegram Android APK in CI.
- [x] Apply NeroGram display labels in the upstream build.
- [ ] Configure verified NeroGram Telegram API credentials as GitHub Actions secrets.
- [ ] Configure the distinct package ID, Firebase/push configuration, and launcher branding.
- [ ] Add a separate NeroGram service client and secure account-linking flow.
- [ ] Add NeroGram wallet, contests, gifts, and profile/settings entry points to native Telegram UI.
- [ ] Integrate OWNER tools with server-side authorization and audit logs.
- [ ] Install and test sign-in, chat, media, calls, notifications, and NeroGram feature flows on real devices.
- [ ] Replace the existing Compose APK workflow only after the native client passes the checks above.

## Build workflow

- Workflow: `.github/workflows/telegram-upstream-baseline.yml`
- Pinned source: `https://github.com/TelegramMessenger/Telegram-Android`
- Commit: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- Submodule: `upstream/Telegram`

## Important boundaries

- A Telegram client connects to Telegram's infrastructure; NeroGram's Ktor backend is not a self-hosted Telegram server.
- Never claim that Telegram chats, calls, or notifications are served by NeroGram.
- Keep Telegram Stars and Telegram Premium separate from NeroGram's internal coin ledger.
- Do not remove the existing app or release workflow until the native client passes device smoke tests.
- Preserve applicable GPLv2-or-later notices and corresponding source-distribution obligations for Telegram-derived code.
