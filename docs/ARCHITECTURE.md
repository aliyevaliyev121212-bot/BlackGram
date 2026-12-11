# Архитектура BLACKGRAM

```
Android (Jetpack Compose, 20 экранов)
   ├── HTTPS / REST JSON ───────────► Ktor Server ──► PostgreSQL (Flyway V1..V4, Exposed, HikariCP)
   ├── WebSocket /ws/chat ──────────► ChatHub     ──► Приватное и публичное хранилище /data/files
   │
   └── Telegram API (Server Polling)
         ├── BLACKGRAM APK BOT  ──► /data/releases (подписанные APK + SHA-256)
         └── BLACKGRAM AUTH BOT ──► auth_bot_numbers + auth_codes (одноразовые коды BLACKGRAM)
```

## Ключевые инварианты
- **Атомарная экономика**: все изменения балансов проходят через `changeStars` с `SELECT ... FOR UPDATE`, запретом отрицательного баланса и записью в `star_ledger`.
- **Единократный бонус 1000 STARS**: `grantWelcomeBonusIfEligible` проверяет флаг `welcome_bonus_claimed` и `star_ledger` в транзакции создания аккаунта; привязка `telegram_user_id` блокирует повторную регистрацию через AUTH BOT.
- **Идемпотентность**: критические денежные операции (`stars_transfer`, `gifts_buy`, `client_msg_id`) поддерживают ключи идемпотентности.
- **Безопасность файлов**: определение типа по magic bytes (`sniffType`), блокировка HTML/SVG, публичный доступ к `/files/*` только для каталога/аватаров и строгая проверка участия в чате для `/api/media/*`.
- **RBAC**: права `OWNER` и блокировка `is_banned` проверяются по БД при каждом HTTP/WebSocket-запросе; токены поддерживают отзыв по `jti` (`user_sessions`).
