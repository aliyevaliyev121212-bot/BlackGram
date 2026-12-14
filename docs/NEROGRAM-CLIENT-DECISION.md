# NEROGRAM client and server decision

Status: source candidates selected; no NEROGRAM fork, deployment, branded APK, or end-to-end runtime test exists yet.

## Selected stack

- Server candidate: `owpengram/owpengram-server`, branch `main`.
- Android client candidate: `SandyTAP/owpengram-android-client`, branch `main`.
- Server source: https://github.com/owpengram/owpengram-server
- Android source: https://github.com/SandyTAP/owpengram-android-client
- Server license: Apache-2.0; preserve its license and notices.
- Android client license: GPL-2.0; any distributed derivative must retain notices and provide the corresponding source under the applicable GPL terms.

## Why this pair

The Android client README documents a multi-server sign-in flow with an Add server option. It accepts a host/IP and MTProto port; its documented defaults for a single-server deployment are Multi-DC off and main DC 2. The README says the default OwpenGram RSA key is built in, with a custom PEM key supported when an operator changes it.

The matching OwpenGram server README describes an MTProto backend intended to work with OwpenGram clients. It documents MTProto API layers 225-233, a same-port HTTP server-info endpoint, and self-configuration of the DC id, RSA key, and server identity. The server README also describes a first-run browser setup wizard and configurable external login-code delivery (SMS webhook or SMTP).

This matching client/server family is a stronger starting point than the previously considered unrelated `iamxvbaba/gramsrv` candidate. This is a source-level compatibility decision only, not proof that a built NEROGRAM client has connected successfully.

## Android source inspection findings

The Android source is a full Telegram-derived Java/NDK application, not a small wrapper. The repository has a dedicated server-selection flow (`ServerSelectFragment`), custom-server editor (`AddServerFragment`), server registry (`OwpengramServers`), and per-account server selection storage. The custom-server form supports host, port, optional RSA PEM, and single-/multi-DC configuration.

The current upstream branding is not yet NEROGRAM: the application ID is currently `com.sandydev.sumegram`, the app display name is `SumeGram`, and the Gradle APK output name is `SumeGram.apk`. Branding also appears in the server registry and many localized string resources. These are concrete files/areas that must be changed in a fork. The app uses native C++/JNI and a large Gradle build, so a simple string replacement is not enough.

**Build-security warning:** the inspected upstream `gradle.properties` contains signing-password values in source control. Do not copy those credentials or reuse the upstream release keystore. NEROGRAM must use a newly generated private signing key and secrets stored in GitHub Actions secrets (or a local untracked properties file). Treat any exposed upstream signing credentials as compromised.

## NEROGRAM implementation plan

1. Create a separate NEROGRAM-owned fork of the Android client; do not overwrite upstream.
2. Change app label, package/application ID, launcher icon, splash, theme, strings, and all user-facing branding to NEROGRAM.
3. Remove or replace upstream public-server presets so the distributed client defaults to NEROGRAM's own server.
4. Deploy the matching server and finish its first-run setup with a unique server identity and production credentials.
5. Configure a real login-code delivery provider. Do not expose development OTP codes or sample credentials on a public server.
6. Keep server identity, public address, MTProto port, DC id, and RSA key consistent between the server and client. Never reuse a public/test key for production.
7. Build a debug APK and test install/launch, server discovery, registration, sign-in, chats, media, groups, calls, push, and reconnect against the deployed NEROGRAM server.
8. Publish modified client source and required GPL-2.0 notices with any distributed APK.

## What is not done yet

- No NEROGRAM-owned client fork has been created.
- No NEROGRAM server is deployed.
- No private production IP/domain, OTP provider credentials, or admin credentials are configured.
- The Android client and server have not been built and tested together.
- The existing BlackGram/NEROGRAM Compose app remains separate and is not an MTProto client.
