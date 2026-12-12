# NeroGram features inside the Telegram client

This is the agreed product specification. It is not a claim that these features are already implemented in the native Telegram client.

## Product rule

The target app should retain the familiar Telegram Android interface and real Telegram functionality. Telegram MTProto, account sessions, chats, contacts, calls, Telegram Stars, Premium, and Telegram collectibles remain Telegram-owned.

NeroGram features are an additional layer in Settings and the user's profile.

## Settings placement

1. Profile header.
2. NeroGram wallet: internal NeroGram coin balance and transaction history.
3. NeroGram contests: active and past contests, participation, winners.
4. NeroGram gifts: NeroGram-only collectible inventory.
5. NeroGram statistics and app information.
6. Standard Telegram settings and official Telegram features remain intact.
7. A small NeroGram brand/about entry.

## Currency separation

- NeroGram Stars (internal coins) are stored and operated only by the NeroGram Ktor/PostgreSQL backend.
- Telegram Stars remain Telegram's official product and use Telegram's own purchase/payment flows.
- Telegram Premium remains Telegram's official subscription.
- NeroGram coins must not be described as cash, withdrawable, or interchangeable with Telegram Stars.

## OWNER capabilities

The server-authenticated OWNER can:
- grant or revoke NeroGram coins with an audit record;
- create and manage NeroGram contests and prizes;
- manage NeroGram collectible gifts and supply;
- view users and platform statistics;
- moderate NeroGram accounts and review audit logs.

The server must authorize every privileged request. A hidden button, local role flag, or username is never sufficient. OWNER tools must never modify Telegram accounts or Telegram balances.

## Collectibles

- Telegram gifts, collectible gifts, collectible usernames, and ownership must come from genuine Telegram data and UI.
- NeroGram collectibles are separate NeroGram-issued items, visibly labelled as NeroGram, stored by the NeroGram backend, and never represented as Telegram NFT gifts.
- Animated profile media is supported only where the underlying Telegram client and platform genuinely support it.

## Account linking and privacy

Account linking must be explicit and revocable. Do not send Telegram login codes, passwords, 2FA secrets, or MTProto authorization keys to the NeroGram backend or bot.

## Implementation status

- [x] Official Telegram source imported as a pinned submodule.
- [x] Upstream Android APK baseline compiled in CI.
- [x] NeroGram app display labels applied to that baseline.
- [ ] Dedicated NeroGram application identity and push configuration.
- [ ] Secure NeroGram account-linking flow and Android service client.
- [ ] Native Telegram Settings/profile entry points for NeroGram features.
- [ ] Wallet, contests, gifts, and OWNER screens connected to server APIs.
- [ ] Device testing and production release.

The root `:app` module is still the old Compose messenger. The successful upstream baseline APK is not yet the completed NeroGram product.
