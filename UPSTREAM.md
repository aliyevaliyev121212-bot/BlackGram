# BlackGram — upstream source

BlackGram is based on the **official Telegram for Android** source repository:

- Upstream: https://github.com/DrKLO/Telegram
- Canonical repository: https://github.com/TelegramMessenger/Telegram-Android
- Default branch: `master`

## BlackGram branding

- Application name: BlackGram
- Android application ID: `com.blackgram.messenger`
- Author label: BlackGram
- App icon: original BlackGram artwork (not Telegram's standard logo)

## Important build requirements

The upstream README currently requires Android Studio 2025.1.4, Android SDK 36, and Android NDK 27.2.12479018. It also requires the developer's own Telegram API ID/hash, Firebase configuration, and signing configuration for a distributable build.

Keep API credentials, Firebase private configuration, and signing passwords out of source control. Configure secrets in GitHub Actions only when the build workflow is ready.

## Licensing and identity

Telegram's upstream README asks derivative app developers to publish their modified source code, obtain their own API ID, make clear that the app is unofficial, and not use Telegram's standard logo as the app logo. BlackGram must be clearly identified as an unofficial independent client.

## Current repository status

This repository is **not yet a buildable Android project**. The official upstream source has not yet been imported, and no BlackGram APK has been built. The next engineering step is to import the official upstream repository (including submodules), then make and test the minimal branding changes before adding an automated APK build.
