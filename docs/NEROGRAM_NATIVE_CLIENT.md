# NeroGram native Android client

This branch starts the Android app from the OpenGram O10 client, which is itself based on Telegram for Android 13.2.1 / MTProto layer 233. The goal is to preserve the native Telegram interaction model instead of presenting a separate Compose imitation.

## Build

The `.github/workflows/nerogram-native.yml` workflow checks out OpenGram O10 with its submodules, applies the NeroGram application ID and display-name branding, then builds the standalone universal APK.

Required repository Actions secrets:
- `NEROGRAM_API_ID`: API ID from your own app at https://my.telegram.org
- `NEROGRAM_API_HASH`: API hash from that same app

The workflow deliberately fails if these are absent; it does not reuse another app's API credentials.

## Scope

This is the native Telegram-like client foundation. NeroGram Stars, gifts/NFT marketplace, casino, OWNER panel, virtual-number service, and the NeroGram private server are separate integrations and are not made live merely by rebasing the client. Telegram network accounts and NeroGram private-server accounts must remain clearly separated.
