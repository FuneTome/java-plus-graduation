CREATE TABLE IF NOT EXISTS users_reviews (
    rater_id BIGINT NOT NULL,
    target_id BIGINT NOT NULL,
    event_id BIGINT NOT NULL,
    score INT NOT NULL CHECK (score >= 1 AND score <= 5),
    comment VARCHAR(200),
    CONSTRAINT pk_users_reviews PRIMARY KEY (rater_id, target_id, event_id)
);

CREATE INDEX IF NOT EXISTS idx_users_reviews_target ON users_reviews (target_id);
CREATE INDEX IF NOT EXISTS idx_users_reviews_event ON users_reviews (event_id);

CREATE TABLE IF NOT EXISTS events_reviews (
    rater_id BIGINT NOT NULL,
    event_id BIGINT NOT NULL,
    score INT NOT NULL CHECK (score >= 1 AND score <= 5),
    comment VARCHAR(200),
    CONSTRAINT pk_events_reviews PRIMARY KEY (rater_id, event_id)
);

CREATE INDEX IF NOT EXISTS idx_events_reviews_event ON events_reviews (event_id);
