# NEROGRAM private-network architecture decision

Status: proposed implementation direction; no production server has been deployed yet.

## Decision

Use `iamxvbaba/gramsrv` branch `main` as the first server candidate, not `v2`.

Reasons:
- It implements MTProto server-side behavior, rather than only a Telegram-like REST API.
- The `main` branch is the monolithic deployment intended for simpler evaluation and smaller self-hosted deployments.
- The repository documents accounts, contacts, profiles, private chats, groups, channels, media, durable updates, gifts, Stars, bots, calls, and an Admin UI. Some advanced surfaces are explicitly experimental or compatibility-first.
- It is Apache-2.0 licensed. Preserve upstream license and attribution notices, and mark all NEROGRAM changes.

## Client direction

Evaluate the upstream gramsrv-compatible Android client before continuing the custom Compose-only client. The upstream server documentation says stock Telegram clients need an endpoint and RSA-key patch; a compatible client is required. Do not assume the current BlackGram Compose client can speak MTProto: its existing Ktor API is a different protocol.

The Android client repository currently identified is `iamxvbaba/gramsrv-telegram`. Its repository metadata reports GPL-2.0, so any derivative distribution must comply with that license and publish the corresponding source. Verify its exact private-server patches and build requirements before adopting it.

## Deployment direction

Start with the monolithic Docker deployment on a Linux VPS. Keep the Admin UI private or behind HTTPS and strong authentication. Use persistent volumes and configure backups before allowing real users. Never use the documented development login code or test RSA key in a public deployment.

The upstream quick-start is for local evaluation; a public deployment still needs a real domain/IP, TLS, firewall rules, production authentication/SMS or another supported delivery provider, push-notification configuration, and operational monitoring.

## Phases

1. Verify upstream server and compatible Android client build from clean sources.
2. Prepare a NEROGRAM fork/repository while preserving upstream notices and licenses.
3. Configure a private test server and Admin account; do not expose development credentials.
4. Point the Android client at the private server and verify registration, login, messaging, media, groups, and reconnect behavior.
5. Apply NEROGRAM branding and add custom OWNER/NFT/economy features only after core MTProto flows pass.
6. Build and install an APK, then test on a physical Android device before calling it ready.

## Current blockers

- No VPS access, domain, or deployment credentials have been provided in this work session.
- No production SMS/OTP provider or delivery credentials are configured.
- No successful build or runtime test of the upstream Android client has been performed here.
- No production migration has been performed; the existing BlackGram app and its current branch remain separate and unchanged by this decision record.
