# NEROGRAM client decision

Status: selected source candidate; not yet forked, rebranded, built, or runtime-tested.

## Selected stack

- Server candidate: `iamxvbaba/gramsrv`, branch `main`.
- Android client candidate: `SandyTAP/owpengram-android-client`, branch `main`.
- Client source: https://github.com/SandyTAP/owpengram-android-client
- Client license: GPL-2.0. Any distributed derivative must comply with GPL-2.0, retain notices, and provide the corresponding source code.
- Server license: Apache-2.0. Preserve its license and notices.

## Why this client

The client README documents a built-in server-selection flow with an `Add server` option. A self-hosted server can be entered by host/IP and MTProto port; for a single-server deployment, Multi-DC stays off and main DC defaults to 2. The client supports a custom RSA public key when the server uses one.

The gramsrv README documents its MTProto listener and an HTTP `/owpengram/server-info` endpoint that returns the public RSA key, home DC, and server identity. That makes the OwpenGram-family client a practical candidate for connecting to a private gramsrv deployment without hardcoding the endpoint into the app.

## NEROGRAM client work

1. Fork the Android client into a NEROGRAM-owned repository; do not overwrite upstream.
2. Change app label, package/application ID, launcher icon, splash, theme, strings, and user-facing branding to NEROGRAM.
3. Remove or replace upstream public-server presets so the shipped client defaults to NEROGRAM's own server. Keep a user-visible server-selection or support route only if intentionally desired.
4. Preserve the ability to retrieve the NEROGRAM server identity and RSA key from the server-info endpoint, or explicitly configure the generated public key.
5. Keep server identity, API endpoint, and cryptographic key material consistent with the deployed server. Never reuse a test key for production.
6. Build a debug APK and verify install/launch, server discovery, phone/email OTP, sign-up, sign-in, chat, media, group, push, and reconnect flows against the actual NEROGRAM server.
7. Publish all modified client source and GPL-2.0 notices with any distributed APK.

## Server decision caveat

The initial candidate remains `gramsrv` main because it has a documented monolithic Docker quick start and MTProto support. The upstream local quick start uses development OTP code `12345` and a shared public test RSA key. Those are local-test-only. Before public use, generate a private RSA identity, configure a real OTP delivery provider, use HTTPS for public links, lock down Admin/database/Redis ports, and configure backups.

## What is not done yet

- No NEROGRAM-owned client fork has been created.
- No NEROGRAM server is deployed.
- No private production IP/domain, OTP provider credentials, or admin credentials are configured.
- The Android client and server have not yet been built and tested together.
- The existing BlackGram/NEROGRAM Compose app remains separate and is not an MTProto client.
