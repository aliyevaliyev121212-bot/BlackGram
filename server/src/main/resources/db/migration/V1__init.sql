CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    username      VARCHAR(32)  NOT NULL UNIQUE,
    password_hash TEXT         NOT NULL,
    role          VARCHAR(16)  NOT NULL DEFAULT 'USER' CHECK (role IN ('USER', 'OWNER')),
    stars         BIGINT       NOT NULL DEFAULT 0 CHECK (stars >= 0),
    premium_until TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE stored_files (
    name          VARCHAR(64)  PRIMARY KEY,
    content_type  VARCHAR(64)  NOT NULL,
    size_bytes    BIGINT       NOT NULL,
    uploaded_by   BIGINT       REFERENCES users (id),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE collections (
    id          BIGSERIAL PRIMARY KEY,
    slug        VARCHAR(64)  NOT NULL UNIQUE,
    title       VARCHAR(128) NOT NULL,
    cover_file  VARCHAR(64)  REFERENCES stored_files (name),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE gift_models (
    id             BIGSERIAL PRIMARY KEY,
    collection_id  BIGINT       NOT NULL REFERENCES collections (id),
    name           VARCHAR(128) NOT NULL,
    rarity         VARCHAR(16)  NOT NULL DEFAULT 'COMMON'
                   CHECK (rarity IN ('COMMON', 'UNCOMMON', 'RARE', 'EPIC', 'LEGENDARY')),
    image_file     VARCHAR(64)  NOT NULL REFERENCES stored_files (name),
    animation_file VARCHAR(64)  REFERENCES stored_files (name),
    supply_limit   INT          CHECK (supply_limit IS NULL OR supply_limit > 0),
    minted         INT          NOT NULL DEFAULT 0 CHECK (minted >= 0),
    price_stars    BIGINT       CHECK (price_stars IS NULL OR price_stars > 0),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (supply_limit IS NULL OR minted <= supply_limit)
);
CREATE INDEX idx_gift_models_collection ON gift_models (collection_id);

CREATE TABLE gift_items (
    id         BIGSERIAL PRIMARY KEY,
    model_id   BIGINT      NOT NULL REFERENCES gift_models (id),
    serial     INT         NOT NULL CHECK (serial > 0),
    owner_id   BIGINT      NOT NULL REFERENCES users (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (model_id, serial)
);
CREATE INDEX idx_gift_items_owner ON gift_items (owner_id);

CREATE TABLE listings (
    id         BIGSERIAL PRIMARY KEY,
    item_id    BIGINT      NOT NULL REFERENCES gift_items (id),
    seller_id  BIGINT      NOT NULL REFERENCES users (id),
    price      BIGINT      NOT NULL CHECK (price > 0),
    status     VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SOLD', 'CANCELLED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    closed_at  TIMESTAMPTZ
);
-- Один предмет не может быть выставлен дважды одновременно
CREATE UNIQUE INDEX uq_listings_active_item ON listings (item_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_listings_active ON listings (id DESC) WHERE status = 'ACTIVE';

CREATE TABLE star_ledger (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id),
    delta      BIGINT      NOT NULL,
    reason     VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_star_ledger_user ON star_ledger (user_id, id DESC);

CREATE TABLE audit_log (
    id         BIGSERIAL PRIMARY KEY,
    actor_id   BIGINT      REFERENCES users (id),
    action     VARCHAR(64) NOT NULL,
    details    TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
