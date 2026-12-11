-- Релизы APK: файлы лежат на сервере (не в /files), в БД — метаданные и контрольные суммы
CREATE TABLE app_releases (
    id           BIGSERIAL PRIMARY KEY,
    version_name VARCHAR(32)  NOT NULL,
    version_code INT          NOT NULL UNIQUE CHECK (version_code > 0),
    file_name    VARCHAR(96)  NOT NULL UNIQUE,
    size_bytes   BIGINT       NOT NULL CHECK (size_bytes > 0),
    sha256       VARCHAR(64)  NOT NULL,
    cert_sha256  VARCHAR(64),
    notes        TEXT         NOT NULL DEFAULT '',
    tg_file_id   TEXT,
    announced_at TIMESTAMPTZ,
    uploaded_by  BIGINT       REFERENCES users (id),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Подписчики уведомлений бота (личные чаты)
CREATE TABLE bot_subscribers (
    chat_id    BIGINT      PRIMARY KEY,
    subscribed BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
