-- Расширение BLACKGRAM: профиль, сессии, AUTH BOT коды, приветственный бонус 1000 STARS,
-- +888 кастомные номера, Premium, переводы подарков, жалобы маркета, чаты, медиа, уведомления и каталог ботов.

ALTER TABLE users
    ADD COLUMN display_name          VARCHAR(64) NOT NULL DEFAULT '',
    ADD COLUMN bio                   VARCHAR(300) NOT NULL DEFAULT '',
    ADD COLUMN avatar_file           VARCHAR(64) REFERENCES stored_files (name),
    ADD COLUMN is_banned             BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN ban_reason            VARCHAR(256),
    ADD COLUMN telegram_user_id      BIGINT UNIQUE,
    ADD COLUMN welcome_bonus_claimed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN updated_at            TIMESTAMPTZ NOT NULL DEFAULT now();

CREATE TABLE user_sessions (
    jti         VARCHAR(64) PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES users (id),
    device_info VARCHAR(128) NOT NULL DEFAULT 'Android',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ
);
CREATE INDEX idx_user_sessions_user ON user_sessions (user_id, created_at DESC);

CREATE TABLE auth_codes (
    id               BIGSERIAL   PRIMARY KEY,
    telegram_user_id BIGINT      NOT NULL,
    virtual_number   VARCHAR(20) NOT NULL,
    code_hash        VARCHAR(64) NOT NULL,
    purpose          VARCHAR(16) NOT NULL CHECK (purpose IN ('REGISTER', 'LOGIN')),
    attempts         INT         NOT NULL DEFAULT 0,
    max_attempts     INT         NOT NULL DEFAULT 5,
    expires_at       TIMESTAMPTZ NOT NULL,
    used_at          TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_auth_codes_tg ON auth_codes (telegram_user_id, created_at DESC);
CREATE INDEX idx_auth_codes_num ON auth_codes (virtual_number, created_at DESC);

ALTER TABLE regions
    ADD COLUMN min_digits   INT NOT NULL DEFAULT 8,
    ADD COLUMN max_digits   INT NOT NULL DEFAULT 10,
    ADD COLUMN allow_custom BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE regions SET min_digits = digits, max_digits = digits, allow_custom = FALSE WHERE code IN ('+1', '+52', '+222');
UPDATE regions SET min_digits = 4, max_digits = 10, allow_custom = TRUE WHERE code = '+888';

CREATE TABLE platform_settings (
    setting_key   VARCHAR(64) PRIMARY KEY,
    setting_value VARCHAR(128) NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO platform_settings (setting_key, setting_value) VALUES
    ('welcome_bonus_stars', '1000'),
    ('premium_price_stars', '300'),
    ('premium_duration_days', '30'),
    ('market_fee_percent', '5');

CREATE TABLE premium_subscriptions (
    id          BIGSERIAL   PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES users (id),
    days        INT         NOT NULL CHECK (days > 0),
    price_stars BIGINT      NOT NULL DEFAULT 0 CHECK (price_stars >= 0),
    granted_by  BIGINT      REFERENCES users (id),
    source      VARCHAR(16) NOT NULL CHECK (source IN ('PURCHASE', 'OWNER')),
    starts_at   TIMESTAMPTZ NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_premium_subs_user ON premium_subscriptions (user_id, created_at DESC);

ALTER TABLE collections
    ADD COLUMN description VARCHAR(500) NOT NULL DEFAULT '',
    ADD COLUMN is_active   BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE gift_models
    ADD COLUMN description VARCHAR(500) NOT NULL DEFAULT '',
    ADD COLUMN category    VARCHAR(32) NOT NULL DEFAULT 'COLLECTIBLE',
    ADD COLUMN is_active   BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE gift_transfers (
    id            BIGSERIAL   PRIMARY KEY,
    item_id       BIGINT      NOT NULL REFERENCES gift_items (id),
    from_user_id  BIGINT      REFERENCES users (id),
    to_user_id    BIGINT      NOT NULL REFERENCES users (id),
    transfer_type VARCHAR(16) NOT NULL CHECK (transfer_type IN ('MINT', 'GIFT', 'TRANSFER', 'MARKET_BUY', 'OWNER_GRANT')),
    price_stars   BIGINT,
    message       VARCHAR(256),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_gift_transfers_item ON gift_transfers (item_id, id DESC);

CREATE TABLE market_reports (
    id              BIGSERIAL   PRIMARY KEY,
    listing_id      BIGINT      NOT NULL REFERENCES listings (id),
    reporter_id     BIGINT      NOT NULL REFERENCES users (id),
    reason          VARCHAR(300) NOT NULL,
    status          VARCHAR(16) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'RESOLVED', 'DISMISSED')),
    reviewed_by     BIGINT      REFERENCES users (id),
    resolution_note VARCHAR(300),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at     TIMESTAMPTZ
);
CREATE INDEX idx_market_reports_status ON market_reports (status, id DESC);

CREATE TABLE chats (
    id              BIGSERIAL   PRIMARY KEY,
    user_a          BIGINT      NOT NULL REFERENCES users (id),
    user_b          BIGINT      NOT NULL REFERENCES users (id),
    last_message_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (user_a <> user_b)
);
CREATE UNIQUE INDEX uq_chats_pair ON chats (LEAST(user_a, user_b), GREATEST(user_a, user_b));
CREATE INDEX idx_chats_user_a ON chats (user_a, last_message_at DESC);
CREATE INDEX idx_chats_user_b ON chats (user_b, last_message_at DESC);

CREATE TABLE messages (
    id              BIGSERIAL   PRIMARY KEY,
    chat_id         BIGINT      NOT NULL REFERENCES chats (id),
    sender_id       BIGINT      NOT NULL REFERENCES users (id),
    client_msg_id   VARCHAR(64),
    body            TEXT        NOT NULL DEFAULT '',
    attachment_file VARCHAR(64) REFERENCES stored_files (name),
    attachment_type VARCHAR(16) NOT NULL DEFAULT 'NONE' CHECK (attachment_type IN ('NONE', 'PHOTO', 'VIDEO', 'DOCUMENT', 'GIFT')),
    attachment_name VARCHAR(255),
    attachment_size BIGINT,
    gift_item_id    BIGINT      REFERENCES gift_items (id),
    status          VARCHAR(16) NOT NULL DEFAULT 'SENT' CHECK (status IN ('SENT', 'DELIVERED', 'READ')),
    delivered_at    TIMESTAMPTZ,
    read_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_messages_chat ON messages (chat_id, id DESC);
CREATE UNIQUE INDEX uq_messages_client_id ON messages (sender_id, client_msg_id) WHERE client_msg_id IS NOT NULL;

CREATE TABLE media_access (
    file_name  VARCHAR(64) PRIMARY KEY REFERENCES stored_files (name),
    owner_id   BIGINT      NOT NULL REFERENCES users (id),
    chat_id    BIGINT      REFERENCES chats (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE notifications (
    id         BIGSERIAL    PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id),
    type       VARCHAR(32)  NOT NULL,
    title      VARCHAR(128) NOT NULL,
    body       TEXT         NOT NULL,
    is_read    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_notifications_user ON notifications (user_id, id DESC);

CREATE TABLE bots (
    id               BIGSERIAL    PRIMARY KEY,
    slug             VARCHAR(64)  NOT NULL UNIQUE,
    name             VARCHAR(64)  NOT NULL,
    username         VARCHAR(64)  NOT NULL UNIQUE,
    description      TEXT         NOT NULL,
    category         VARCHAR(24)  NOT NULL CHECK (category IN ('GAMES', 'ENTERTAINMENT', 'SHOPPING', 'TOOLS', 'FINANCE', 'MARKETPLACES', 'OTHER')),
    icon_file        VARCHAR(64)  REFERENCES stored_files (name),
    permissions_json TEXT         NOT NULL DEFAULT '["profile_read"]',
    age_restricted   BOOLEAN      NOT NULL DEFAULT FALSE,
    is_approved      BOOLEAN      NOT NULL DEFAULT TRUE,
    is_active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by       BIGINT       REFERENCES users (id),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO bots (slug, name, username, description, category, permissions_json, age_restricted, is_approved, is_active) VALUES
    ('blackgram-apk', 'BLACKGRAM APK BOT', 'BlackgramApkBot', 'Официальный бот выдачи актуальных APK-сборок, проверки SHA-256 и уведомлений о релизах.', 'TOOLS', '["release_read","notifications"]', FALSE, TRUE, TRUE),
    ('blackgram-auth', 'BLACKGRAM AUTH BOT', 'BlackgramAuthBot', 'Официальный бот выдачи внутренних виртуальных номеров и одноразовых кодов входа BLACKGRAM.', 'TOOLS', '["auth_codes","virtual_numbers"]', FALSE, TRUE, TRUE),
    ('star-market-helper', 'Market Radar', 'MarketRadarBot', 'Отслеживание новых лотов, редких коллекций и ценовых изменений на BLACKGRAM Marketplace.', 'MARKETPLACES', '["market_read","notifications"]', FALSE, TRUE, TRUE),
    ('star-vault', 'Star Ledger Bot', 'StarLedgerBot', 'Быстрый контроль истории транзакций BLACKGRAM STARS и аналитика расходов.', 'FINANCE', '["balance_read"]', FALSE, TRUE, TRUE),
    ('black-arcade', 'Black Arcade', 'BlackArcadeBot', 'Коллекционные мини-турниры и рейтинги внутри экосистемы BLACKGRAM.', 'GAMES', '["profile_read"]', FALSE, TRUE, TRUE);

CREATE TABLE bot_favorites (
    user_id    BIGINT NOT NULL REFERENCES users (id),
    bot_id     BIGINT NOT NULL REFERENCES bots (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, bot_id)
);

CREATE TABLE bot_user_permissions (
    user_id          BIGINT NOT NULL REFERENCES users (id),
    bot_id           BIGINT NOT NULL REFERENCES bots (id),
    permissions_json TEXT   NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, bot_id)
);

CREATE TABLE idempotency_keys (
    user_id         BIGINT      NOT NULL REFERENCES users (id),
    idempotency_key VARCHAR(64) NOT NULL,
    endpoint        VARCHAR(64) NOT NULL,
    status_code     INT         NOT NULL,
    response_json   TEXT        NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, idempotency_key, endpoint)
);

CREATE TABLE auth_bot_numbers (
    virtual_number   VARCHAR(20) PRIMARY KEY,
    region_code      VARCHAR(8)  NOT NULL REFERENCES regions (code),
    telegram_user_id BIGINT      NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (telegram_user_id, region_code)
);
CREATE INDEX idx_auth_bot_numbers_tg ON auth_bot_numbers (telegram_user_id);
