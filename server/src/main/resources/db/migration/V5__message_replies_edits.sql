-- Message replies, edits and soft deletion for NeroGram.
ALTER TABLE messages
    ADD COLUMN reply_to_message_id BIGINT REFERENCES messages(id) ON DELETE SET NULL,
    ADD COLUMN edited_at TIMESTAMPTZ,
    ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_messages_reply_to ON messages(reply_to_message_id) WHERE reply_to_message_id IS NOT NULL;
