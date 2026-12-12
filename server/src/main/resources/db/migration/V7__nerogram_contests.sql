CREATE TABLE contests (
 id BIGSERIAL PRIMARY KEY,
 title VARCHAR(120) NOT NULL,
 description VARCHAR(1000) NOT NULL DEFAULT '',
 prize VARCHAR(200) NOT NULL,
 status VARCHAR(16) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','FINISHED','CANCELLED')),
 winner_user_id BIGINT REFERENCES users(id),
 created_by BIGINT NOT NULL REFERENCES users(id),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 finished_at TIMESTAMPTZ
);
CREATE TABLE contest_entries (
 contest_id BIGINT NOT NULL REFERENCES contests(id) ON DELETE CASCADE,
 user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 PRIMARY KEY (contest_id,user_id)
);
CREATE INDEX idx_contests_status_created ON contests(status,created_at DESC);
CREATE INDEX idx_contest_entries_user ON contest_entries(user_id);
