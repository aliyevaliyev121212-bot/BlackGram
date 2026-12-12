# NeroGram features inside the Telegram client

This specification records the agreed product behavior for the native Telegram-based NeroGram client. It does not claim that these screens are already integrated.

## Product rule

The app should look and behave like the normal Telegram Android client. Do not replace Telegram's chat list, chat screen, contacts, calls, profile, or standard settings with a Compose imitation. Keep Telegram MTProto, Telegram account sessions, and Telegram-owned features connected to Telegram.

NeroGram features are an additional layer inside Settings and the user's profile.

## Settings placement

Keep the familiar Telegram settings structure:

1. Profile header at the top, centered in the NeroGram settings presentation.
2. NeroGram wallet — internal NeroGram coin balance and transaction history.
3. NeroGram contests — active and past giveaways, participation, winners.
4. NeroGram gifts — NeroGram-only collectible items and inventory.
5. NeroGram statistics and app information.
6. Standard Telegram settings remain available: Telegram Premium, Telegram Stars purchase, privacy, notifications, data/storage, appearance, language, devices, and help.
7. A small NeroGram entry/brand panel may appear at the bottom.

The precise position and visual grouping can be tuned after the Telegram source is imported. Do not relabel Telegram Stars as NeroGram currency.

## Currency separation

- NeroGram Stars (internal coins) are stored and operated only by the NeroGram Ktor/PostgreSQL backend.
- Telegram Stars remain Telegram's official product and use Telegram's own purchase and payment flows.
- Telegram Premium remains Telegram's official subscription and must not be sold or represented as an official Telegram subscription by NeroGram.
- Never imply NeroGram coins are withdrawable, redeemable for cash, or interchangeable with Telegram Stars unless a separately reviewed compliant payment system is implemented.

## OWNER capabilities

The authenticated OWNER role, verified by the NeroGram server on every privileged request, can:
- grant or revoke internal NeroGram coins with an audit entry;
- create and manage NeroGram contests and prizes;
- manage NeroGram collectible gifts and their supply;
- view users and platform statistics;
- moderate NeroGram accounts and review the audit log.

Do not trust a local app flag, username, or hidden button as authorization. The server remains authoritative. Never allow an OWNER action to modify Telegram accounts or Telegram balances.

## Collectibles and NFT-like profile display

There are two distinct types:

- Telegram collectibles / gifts / collectible usernames: show the genuine Telegram account data and Telegram-supported UI provided by the Telegram client/API. Do not fabricate ownership or NFT status.
- NeroGram collectibles: separately minted/issued by NeroGram, visibly labelled as NeroGram items, stored by the NeroGram backend, and never represented as Telegram NFT gifts.

Support animated profile media only where the underlying Telegram client and platform API genuinely support it.

## Account linking and privacy

If a Telegram account is linked to a NeroGram account, use an explicit, revocable linking flow. Do not send Telegram login codes, passwords, 2FA secrets, or MTProto authorization keys to the NeroGram backend or bot.

## Implementation order

- [ ] Import and pin a buildable Telegram Android source revision (the previously inspected FaceGram archive is not currently attached).
- [ ] Build the untouched Telegram client before modifying it.
- [ ] Apply NeroGram branding without replacing Telegram core screens or networking.
- [ ] Add a separate NeroGram service module/client for wallet, contests, gifts, and OWNER features.
- [ ] Add the NeroGram sections to the existing Telegram settings/profile UI.
- [ ] Integrate server-authorized wallet, contest, gift, and OWNER actions.
- [ ] Verify that Telegram Stars, Premium, collectible gifts, profile collectibles, and animated avatars continue to use real Telegram capabilities.
- [ ] Run CI, install, account login, chat, media, settings, and privileged-action tests before publishing an APK.

## Current implementation boundary

The current repository already contains NeroGram-side foundations for an internal STARS ledger/transfers, OWNER administration, and collectible gift catalog. Those are not yet integrated into a native Telegram client. The current Compose app is not the target final interface. The native Telegram source must be imported before the agreed Telegram settings/profile integration can be implemented safely.
