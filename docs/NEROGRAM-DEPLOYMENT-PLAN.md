# NEROGRAM private network: deployment and client integration

This is an implementation runbook, not a claim that a server has already been deployed.

## Selected base

- Server: `iamxvbaba/gramsrv`, branch `main` (monolithic deployment).
- Candidate Android client: `iamxvbaba/gramsrv-telegram`, branch `master`.
- Server license: Apache-2.0.
- Android client repository README identifies it as Telegram for Android source and says forks must use their own API ID/hash, must not misrepresent themselves as Telegram, must not use Telegram's standard logo, and must publish corresponding source under the applicable license. Verify the exact fork license and obligations before distributing a derivative APK.

## Important compatibility rule

The current BlackGram/NeroGram Compose app uses a custom Ktor HTTP API. It is not an MTProto client and cannot connect to gramsrv by merely changing the base URL. The Android client must be the gramsrv-compatible patched client (or another client explicitly confirmed compatible with this server). Keep the existing app branch intact while validating the candidate client.

The gramsrv README says stock Telegram clients need both an endpoint and RSA-key patch. Do not point an unmodified stock Telegram APK at a private server.

## Local smoke test

Upstream documents a local Docker quick start:

```powershell
git clone --branch main --single-branch https://github.com/iamxvbaba/gramsrv.git
Set-Location gramsrv
.\scripts\start-docker.ps1
```

The upstream quick start uses development authentication code `12345`, listens on loopback by default, and includes a public test RSA key. This is for local evaluation only. Never expose that setup to the public internet or reuse its development code/test key for a real NEROGRAM deployment.

## Public deployment prerequisites

Before opening access to users:
1. A Linux VPS with Docker Engine/Compose and sufficient RAM/disk for the Go server, PostgreSQL, Redis, media, and optional SFU/TURN.
2. A stable public IPv4 address and a domain with DNS pointing to the VPS.
3. HTTPS for public web links and secure administration; firewall rules limiting database, Redis, and Admin API to localhost/private networks.
4. Unique random production secrets for PostgreSQL, Redis, Admin API token, Admin UI password/session key, TURN, and OTP webhook.
5. A generated private server RSA identity; do not use upstream's public test key.
6. A real OTP delivery integration. The example config defaults to development delivery; public registration must not rely on the fixed development code. Configure a verified SMS provider or a protected OTP webhook supported by the server.
7. Persistent volumes, automated encrypted backups, restore test, log monitoring, and update procedure.

The upstream Docker example requires values including `TELESRV_ADVERTISE_IP`, `TELESRV_PUBLIC_BASE_URL`, `TELESRV_PUBLIC_WEB_BASE_URL`, `TELESRV_PUBLIC_LISTEN_HOST`, `TELESRV_POSTGRES_DSN`, `TELESRV_REDIS_PASSWORD`, `TELESRV_ADMIN_API_TOKEN`, `TELESRV_TURN_SECRET`, `TELESRV_SFU_ADVERTISE_IP`, `TELESRV_TURN_ADVERTISE_IP`, and `TELESRV_LIVESTREAM_RTMP_URL`. Generate secrets on the server; do not commit a populated `.env` file to GitHub.

## Client integration checklist

1. Build the candidate client from a clean checkout using its documented Android SDK/NDK/Android Studio versions.
2. Identify and document every server endpoint, RSA public-key fingerprint, app/API ID/hash, package ID, Firebase/push configuration, and link scheme that must be customized.
3. Set NEROGRAM app name, package ID, icon, colors, and Russian localization while retaining upstream attribution and required license notices.
4. Configure only the private server endpoint and its generated public RSA key.
5. Install on a physical Android device and test account registration, login/OTP, private messages, offline delivery, media upload/download, contacts, groups, channels, push, and reconnect.
6. Only after those pass, add NEROGRAM-specific OWNER tools, Stars/gifts/NFT presentation, and custom marketplace logic. Do not assume server support for every feature is complete; test each path.
7. Publish the modified client source and notices required by its license when distributing the APK.

## Current blockers and handoff

- No VPS, domain, or server credentials have been supplied in this task. No public service has been deployed.
- No SMS/OTP provider credentials are configured.
- The upstream server's local quick start and candidate Android client have not yet been built and tested together in this environment.
- The current BlackGram Compose client is a separate HTTP app; it is not yet a working MTProto private-network client.
- Do not publish a public APK or invite users until production secrets, RSA identity, OTP, HTTPS, and device-level tests are complete.
