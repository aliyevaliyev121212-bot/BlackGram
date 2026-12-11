# BlackGram

BlackGram is an independent Android messaging-client project.

## Repository layout

- `BlackGram-source` is the Android client source repository, currently based on the upstream Telegram for Android codebase.
- `BlackGram-Numbers-Bot` is a separate Telegram bot project for BlackGram-specific account identifiers and login-code delivery.
- This repository is the project hub. The ZIP archive currently stored here is being preserved until its contents are inspected and compared with the source repositories.

## Important status

The repositories have not yet been proven to form one working product. In particular:

- The Android client still needs BlackGram branding and a verified build configuration.
- The numbers bot depends on a BlackGram API that must be implemented, deployed, and security-tested.
- A successful APK build and end-to-end login test have not yet been verified.

See [PROJECT_STATUS.md](PROJECT_STATUS.md) for the current audit and next steps.

## Security

Never commit bot tokens, API secrets, signing keys, Firebase private configuration, or production credentials. Use GitHub Actions secrets and hosting environment variables.
