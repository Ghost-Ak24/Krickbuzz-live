CREATE TABLE push_subscriptions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    match_id VARCHAR(32) NOT NULL,
    endpoint TEXT NOT NULL,
    endpoint_digest BINARY(32) NOT NULL,
    p256dh VARCHAR(160) NOT NULL,
    auth_secret VARCHAR(128) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE (match_id, endpoint_digest),
    INDEX ix_match_subscriptions (match_id, id),
    INDEX ix_user_subscriptions (user_id, match_id),
    FOREIGN KEY (match_id) REFERENCES matches(id),
    FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
