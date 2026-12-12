ALTER TABLE chats
    ADD COLUMN is_group BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN title VARCHAR(64);

CREATE TABLE chat_members (
    chat_id BIGINT NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(16) NOT NULL DEFAULT 'MEMBER' CHECK (role IN ('OWNER', 'ADMIN', 'MEMBER')),
    joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (chat_id, user_id)
);

CREATE INDEX idx_chat_members_user ON chat_members(user_id, chat_id);

INSERT INTO chat_members (chat_id, user_id, role)
SELECT id, user_a, 'MEMBER' FROM chats
ON CONFLICT (chat_id, user_id) DO NOTHING;

INSERT INTO chat_members (chat_id, user_id, role)
SELECT id, user_b, 'MEMBER' FROM chats
ON CONFLICT (chat_id, user_id) DO NOTHING;
