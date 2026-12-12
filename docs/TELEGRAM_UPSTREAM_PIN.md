# Telegram Android upstream

NeroGram now tracks the official Telegram Android source as a Git submodule.

- Upstream: https://github.com/TelegramMessenger/Telegram-Android
- Submodule path: `upstream/Telegram`
- Pinned upstream commit: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- Upstream release commit message: `update to 13.4.6 (7421)`

## Checkout

Clone with submodules:

```bash
git clone --recurse-submodules https://github.com/aliyevaliyev121212-bot/BlackGram.git
```

For an existing checkout:

```bash
git submodule update --init --recursive
```

## Integration status

This pins and makes the upstream source reproducibly available in the repository. It does **not** yet mean the Telegram app has been merged into the current NeroGram Android application or that a Telegram-based APK has been built.

The current `app/` module remains the existing Jetpack Compose client. The upstream Telegram Android project has its own Android build configuration, dependencies, native/NDK components, app identifiers, and Telegram networking stack. The next engineering stage is to build the upstream project independently, then adapt its application identity and introduce NeroGram features as a separate module without replacing Telegram MTProto with the NeroGram Ktor API.

## Required compatibility and licensing work

- Preserve Telegram's upstream license and copyright notices.
- Keep source modifications clearly marked and publish corresponding source as required by the applicable GPLv2 terms.
- Do not copy Telegram Stars, Premium, or Telegram collectible balances into the separate NeroGram coin ledger.
- Keep Telegram authentication, chats, calls, and MTProto traffic on Telegram's own client/network stack.
- Add NeroGram wallet, contests, and OWNER features through a separate authenticated integration.

No Telegram login or chat functionality is claimed until the upstream Android project is built and tested on a device.
