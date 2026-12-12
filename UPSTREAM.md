# NeroGram — upstream and project notes

NeroGram is an independent Android messenger project. Its current Android client is implemented with Kotlin and Jetpack Compose, with a Kotlin/Ktor backend and PostgreSQL database.

## Current identity
- Application display name: NeroGram
- Android namespace and application ID remain unchanged for compatibility with existing installs.
- Backend service and repository slugs retain their historical BlackGram names; these are deployment identifiers, not user-facing branding.
- NeroGram is an independent service. It is not Telegram and does not synchronize chats with Telegram.

## Important product boundaries
- Internal virtual numbers are NeroGram account identifiers, not SIM cards; they cannot receive ordinary SMS or calls.
- Authentication and account features depend on the configured NeroGram backend and Telegram authentication bot.
- Features not implemented or verified in the current release must not be described as production-ready.
