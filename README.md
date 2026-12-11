# BlackGram

BlackGram is an independent Android messaging-client project.

## Repositories

- [Android client source](https://github.com/aliyevaliyev121212-bot/BlackGram-source) — Android application source, currently based on upstream Telegram for Android.
- [Numbers bot](https://github.com/aliyevaliyev121212-bot/BlackGram-Numbers-Bot) — separate Telegram bot for BlackGram-specific account identifiers and login-code delivery.
- This repository is the project hub. The ZIP archive currently stored here is being preserved until its contents are inspected and compared with the source repositories.

## Build automation

A draft [Android debug-build workflow PR](https://github.com/aliyevaliyev121212-bot/BlackGram-source/pull/1) has been opened in the Android source repository. It is not yet merged or verified. After it is merged, run it from the Actions tab to build and download a debug APK artifact.

## Important status

The repositories have not yet been proven to form one working product. In particular:

- The Android client still needs BlackGram branding and a verified build configuration.
- The numbers bot depends on a BlackGram API that must be implemented, deployed, and security-tested.
- A successful APK build and end-to-end login test have not yet been verified.

See [PROJECT_STATUS.md](PROJECT_STATUS.md) for the current audit and next steps.

## Security

Never commit bot tokens, API secrets, signing keys, Firebase private configuration, or production credentials. Use GitHub Actions secrets and hosting environment variables.
