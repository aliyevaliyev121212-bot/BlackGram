-- Виртуальные регионы Blackgram: внутренние номера для BLACKGRAM AUTH.
-- Это идентификаторы внутри приложения, а не телефонные номера операторов связи.
CREATE TABLE regions (
    code        VARCHAR(8)  PRIMARY KEY,
    title       VARCHAR(64) NOT NULL,
    price_stars BIGINT      NOT NULL DEFAULT 0 CHECK (price_stars >= 0),
    digits      INT         NOT NULL CHECK (digits BETWEEN 6 AND 12),
    enabled     BOOLEAN     NOT NULL DEFAULT TRUE
);

INSERT INTO regions (code, title, price_stars, digits, enabled) VALUES
    ('+1',   'Регион +1',   0,   10, TRUE),
    ('+52',  'Регион +52',  0,   10, TRUE),
    ('+222', 'Регион +222', 0,   8,  TRUE),
    ('+888', 'Регион +888', 500, 8,  TRUE);

CREATE TABLE virtual_numbers (
    number      VARCHAR(20) PRIMARY KEY,
    region_code VARCHAR(8)  NOT NULL REFERENCES regions (code),
    user_id     BIGINT      NOT NULL REFERENCES users (id),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, region_code)
);
CREATE INDEX idx_virtual_numbers_user ON virtual_numbers (user_id);
