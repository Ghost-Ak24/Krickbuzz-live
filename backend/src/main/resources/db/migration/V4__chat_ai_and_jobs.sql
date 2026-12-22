CREATE TABLE chat_messages (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    match_id VARCHAR(32) NOT NULL,
    user_id BIGINT NOT NULL,
    body VARCHAR(500) NOT NULL CHECK (CHAR_LENGTH(TRIM(body)) > 0),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX ix_chat_history (match_id, id),
    FOREIGN KEY (match_id) REFERENCES matches(id),
    FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE commentary_templates (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    catalog_version VARCHAR(32) NOT NULL,
    outcome VARCHAR(32) NOT NULL CHECK (outcome IN
        ('DOT','ONE','TWO','THREE','FOUR','SIX','WICKET','WIDE','NO_BALL')),
    variant INT NOT NULL CHECK (variant BETWEEN 1 AND 20),
    pattern VARCHAR(300) NOT NULL,
    provenance VARCHAR(200) NOT NULL,
    approved BOOLEAN NOT NULL DEFAULT FALSE CHECK (approved IN (0,1)),
    UNIQUE (catalog_version, outcome, variant),
    UNIQUE (catalog_version, outcome, pattern)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE commentary (
    match_id VARCHAR(32) NOT NULL,
    seq BIGINT NOT NULL,
    line VARCHAR(300) NOT NULL,
    source VARCHAR(32) NOT NULL CHECK (source IN ('AI','HYBRID','MOCK','FALLBACK')),
    template_id BIGINT,
    outcome VARCHAR(32) NOT NULL CHECK (outcome IN
        ('DOT','ONE','TWO','THREE','FOUR','SIX','WICKET','WIDE','NO_BALL')),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (match_id, seq),
    INDEX ix_recent_templates (match_id, outcome, created_at, seq),
    FOREIGN KEY (match_id, seq) REFERENCES balls(match_id, seq),
    FOREIGN KEY (template_id) REFERENCES commentary_templates(id),
    CHECK ((source = 'HYBRID') = (template_id IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ai_clients (
    client VARCHAR(32) PRIMARY KEY CHECK (client IN ('COMMENTARY','QA','MODERATION')),
    blocked_until DATETIME(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO ai_clients (client) VALUES ('COMMENTARY'), ('QA'), ('MODERATION');

CREATE TABLE ai_usage (
    client VARCHAR(32) NOT NULL,
    utc_day DATE NOT NULL,
    attempts INT NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    non_summary_attempts INT NOT NULL DEFAULT 0,
    PRIMARY KEY (client, utc_day),
    FOREIGN KEY (client) REFERENCES ai_clients(client),
    CHECK (non_summary_attempts BETWEEN 0 AND attempts)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE summaries (
    match_id VARCHAR(32) NOT NULL,
    cycle_no BIGINT NOT NULL,
    innings_no INT NOT NULL,
    highlights JSON NOT NULL,
    source VARCHAR(32) NOT NULL CHECK (source IN ('AI','MOCK','FALLBACK')),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (match_id, cycle_no, innings_no),
    FOREIGN KEY (match_id, cycle_no, innings_no) REFERENCES innings(match_id, cycle_no, innings_no),
    CHECK (JSON_TYPE(highlights) = 'ARRAY' AND JSON_LENGTH(highlights) = 3)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE jobs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    match_id VARCHAR(32) NOT NULL,
    seq BIGINT NOT NULL,
    kind VARCHAR(32) NOT NULL CHECK (kind IN ('COMMENTARY','SUMMARY','PUSH')),
    status VARCHAR(32) NOT NULL DEFAULT 'READY' CHECK (status IN ('READY','RUNNING','DONE','FAILED')),
    attempts INT NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    available_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    lease_until DATETIME(6),
    lease_token CHAR(36),
    error_code VARCHAR(32),
    UNIQUE (match_id, seq, kind),
    INDEX ix_job_claim (status, available_at, id),
    INDEX ix_job_expiry (status, lease_until),
    FOREIGN KEY (match_id, seq) REFERENCES balls(match_id, seq),
    CHECK ((status = 'RUNNING' AND lease_until IS NOT NULL AND lease_token IS NOT NULL)
        OR (status <> 'RUNNING' AND lease_until IS NULL AND lease_token IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
