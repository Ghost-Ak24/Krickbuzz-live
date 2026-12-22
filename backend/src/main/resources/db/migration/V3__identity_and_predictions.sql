CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    name VARCHAR(60) NOT NULL,
    role VARCHAR(32) NOT NULL DEFAULT 'FAN' CHECK (role IN ('FAN','ADMIN')),
    enabled BOOLEAN NOT NULL DEFAULT TRUE CHECK (enabled IN (0, 1)),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE predictions (
    match_id VARCHAR(32) NOT NULL,
    cycle_no BIGINT NOT NULL,
    innings_no INT NOT NULL,
    over_no INT NOT NULL,
    user_id BIGINT NOT NULL,
    bucket VARCHAR(4) NOT NULL CHECK (bucket IN ('0-5','6-10','11+')),
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    points INT,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    resolved_at DATETIME(6),
    PRIMARY KEY (match_id, cycle_no, innings_no, over_no, user_id),
    INDEX ix_standings (match_id, cycle_no, status, user_id, points),
    INDEX ix_user_picks (user_id, match_id, cycle_no),
    FOREIGN KEY (match_id, cycle_no, innings_no, over_no)
        REFERENCES match_overs(match_id, cycle_no, innings_no, over_no),
    FOREIGN KEY (user_id) REFERENCES users(id),
    CHECK ((status = 'PENDING' AND points IS NULL AND resolved_at IS NULL)
        OR (status = 'VOID' AND points IS NULL AND resolved_at IS NOT NULL)
        OR (status = 'SCORED' AND points IS NOT NULL AND points IN (0,3,10) AND resolved_at IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
