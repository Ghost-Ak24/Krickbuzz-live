CREATE TABLE teams (
    id BIGINT PRIMARY KEY,
    name VARCHAR(64) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE players (
    id BIGINT PRIMARY KEY,
    team_id BIGINT NOT NULL,
    slot INT NOT NULL CHECK (slot BETWEEN 1 AND 11),
    name VARCHAR(80) NOT NULL,
    UNIQUE (team_id, slot),
    FOREIGN KEY (team_id) REFERENCES teams(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE matches (
    id VARCHAR(32) PRIMARY KEY,
    cycle_no BIGINT NOT NULL CHECK (cycle_no > 0),
    active_innings INT NOT NULL CHECK (active_innings IN (1, 2)),
    last_seq BIGINT NOT NULL DEFAULT 0 CHECK (last_seq >= 0),
    last_event_id BIGINT NOT NULL DEFAULT 0 CHECK (last_event_id >= 0),
    next_due_at DATETIME(6) NOT NULL,
    INDEX ix_due (next_due_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE cycles (
    match_id VARCHAR(32) NOT NULL,
    cycle_no BIGINT NOT NULL CHECK (cycle_no > 0),
    first_team_id BIGINT NOT NULL,
    second_team_id BIGINT NOT NULL,
    started_at DATETIME(6) NOT NULL,
    ended_at DATETIME(6),
    status VARCHAR(32) NOT NULL DEFAULT 'LIVE',
    winner_team_id BIGINT,
    result VARCHAR(128),
    PRIMARY KEY (match_id, cycle_no),
    FOREIGN KEY (match_id) REFERENCES matches(id),
    FOREIGN KEY (first_team_id) REFERENCES teams(id),
    FOREIGN KEY (second_team_id) REFERENCES teams(id),
    FOREIGN KEY (winner_team_id) REFERENCES teams(id),
    CHECK (first_team_id <> second_team_id),
    CHECK (winner_team_id IS NULL OR winner_team_id IN (first_team_id, second_team_id)),
    CHECK ((status = 'LIVE' AND ended_at IS NULL AND result IS NULL AND winner_team_id IS NULL)
        OR (status = 'COMPLETE' AND ended_at IS NOT NULL AND ended_at >= started_at AND result IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE innings (
    match_id VARCHAR(32) NOT NULL,
    cycle_no BIGINT NOT NULL,
    innings_no INT NOT NULL CHECK (innings_no IN (1, 2)),
    batting_team_id BIGINT NOT NULL,
    bowling_team_id BIGINT NOT NULL,
    runs INT NOT NULL DEFAULT 0 CHECK (runs >= 0),
    extras INT NOT NULL DEFAULT 0,
    wickets INT NOT NULL DEFAULT 0 CHECK (wickets BETWEEN 0 AND 10),
    legal_balls INT NOT NULL DEFAULT 0 CHECK (legal_balls BETWEEN 0 AND 120),
    target INT,
    striker_id BIGINT,
    non_striker_id BIGINT,
    bowler_id BIGINT,
    next_slot INT NOT NULL DEFAULT 3 CHECK (next_slot BETWEEN 3 AND 12),
    started_at DATETIME(6) NOT NULL,
    ended_at DATETIME(6),
    end_seq BIGINT,
    PRIMARY KEY (match_id, cycle_no, innings_no),
    FOREIGN KEY (match_id, cycle_no) REFERENCES cycles(match_id, cycle_no),
    FOREIGN KEY (batting_team_id) REFERENCES teams(id),
    FOREIGN KEY (bowling_team_id) REFERENCES teams(id),
    FOREIGN KEY (striker_id) REFERENCES players(id),
    FOREIGN KEY (non_striker_id) REFERENCES players(id),
    FOREIGN KEY (bowler_id) REFERENCES players(id),
    CHECK (extras BETWEEN 0 AND runs),
    CHECK (batting_team_id <> bowling_team_id),
    CHECK (striker_id <> non_striker_id),
    CHECK ((innings_no = 1 AND target IS NULL) OR (innings_no = 2 AND target IS NOT NULL AND target > 0)),
    CHECK ((ended_at IS NULL AND end_seq IS NULL)
        OR (ended_at IS NOT NULL AND ended_at >= started_at AND end_seq IS NOT NULL AND end_seq > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE match_overs (
    match_id VARCHAR(32) NOT NULL,
    cycle_no BIGINT NOT NULL,
    innings_no INT NOT NULL,
    over_no INT NOT NULL CHECK (over_no BETWEEN 1 AND 20),
    bowler_id BIGINT NOT NULL,
    runs INT NOT NULL DEFAULT 0 CHECK (runs >= 0),
    legal_balls INT NOT NULL DEFAULT 0 CHECK (legal_balls BETWEEN 0 AND 6),
    started_seq BIGINT CHECK (started_seq > 0),
    ended_seq BIGINT,
    settled_at DATETIME(6),
    PRIMARY KEY (match_id, cycle_no, innings_no, over_no),
    FOREIGN KEY (match_id, cycle_no, innings_no) REFERENCES innings(match_id, cycle_no, innings_no),
    FOREIGN KEY (bowler_id) REFERENCES players(id),
    CHECK (ended_seq IS NULL OR (started_seq IS NOT NULL AND ended_seq >= started_seq)),
    CHECK (settled_at IS NULL OR ended_seq IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE player_figures (
    match_id VARCHAR(32) NOT NULL,
    cycle_no BIGINT NOT NULL,
    innings_no INT NOT NULL,
    player_id BIGINT NOT NULL,
    bat_runs INT NOT NULL DEFAULT 0 CHECK (bat_runs >= 0),
    balls_faced INT NOT NULL DEFAULT 0 CHECK (balls_faced >= 0),
    fours INT NOT NULL DEFAULT 0 CHECK (fours >= 0),
    sixes INT NOT NULL DEFAULT 0 CHECK (sixes >= 0),
    dismissed BOOLEAN NOT NULL DEFAULT 0 CHECK (dismissed IN (0, 1)),
    balls_bowled INT NOT NULL DEFAULT 0 CHECK (balls_bowled BETWEEN 0 AND 24),
    conceded INT NOT NULL DEFAULT 0 CHECK (conceded >= 0),
    wickets INT NOT NULL DEFAULT 0 CHECK (wickets BETWEEN 0 AND 10),
    wides INT NOT NULL DEFAULT 0 CHECK (wides >= 0),
    no_balls INT NOT NULL DEFAULT 0 CHECK (no_balls >= 0),
    PRIMARY KEY (match_id, cycle_no, innings_no, player_id),
    FOREIGN KEY (match_id, cycle_no, innings_no) REFERENCES innings(match_id, cycle_no, innings_no),
    FOREIGN KEY (player_id) REFERENCES players(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE balls (
    match_id VARCHAR(32) NOT NULL,
    seq BIGINT NOT NULL CHECK (seq > 0),
    cycle_no BIGINT NOT NULL,
    innings_no INT NOT NULL,
    over_no INT NOT NULL,
    attempt INT NOT NULL CHECK (attempt > 0),
    striker_id BIGINT NOT NULL,
    non_striker_id BIGINT NOT NULL,
    bowler_id BIGINT NOT NULL,
    outcome VARCHAR(32) NOT NULL,
    bat_runs INT NOT NULL,
    extra_runs INT NOT NULL,
    legal BOOLEAN NOT NULL,
    wicket BOOLEAN NOT NULL,
    runs_after INT NOT NULL CHECK (runs_after >= 0),
    wickets_after INT NOT NULL CHECK (wickets_after BETWEEN 0 AND 10),
    legal_after INT NOT NULL CHECK (legal_after BETWEEN 0 AND 120),
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (match_id, seq),
    UNIQUE (match_id, cycle_no, innings_no, over_no, attempt),
    INDEX ix_innings_seq (match_id, cycle_no, innings_no, seq),
    FOREIGN KEY (match_id, cycle_no, innings_no, over_no)
        REFERENCES match_overs(match_id, cycle_no, innings_no, over_no),
    FOREIGN KEY (striker_id) REFERENCES players(id),
    FOREIGN KEY (non_striker_id) REFERENCES players(id),
    FOREIGN KEY (bowler_id) REFERENCES players(id),
    CHECK (striker_id <> non_striker_id),
    CHECK (outcome IN ('DOT','ONE','TWO','THREE','FOUR','SIX','WICKET','WIDE','NO_BALL')),
    CHECK (bat_runs = CASE outcome WHEN 'ONE' THEN 1 WHEN 'TWO' THEN 2 WHEN 'THREE' THEN 3
        WHEN 'FOUR' THEN 4 WHEN 'SIX' THEN 6 ELSE 0 END),
    CHECK (extra_runs = (outcome IN ('WIDE','NO_BALL')) AND legal = 1 - extra_runs),
    CHECK (wicket = (outcome = 'WICKET')),
    CHECK (runs_after >= bat_runs + extra_runs AND wickets_after >= wicket AND legal_after >= legal)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE events (
    match_id VARCHAR(32) NOT NULL,
    event_id BIGINT NOT NULL CHECK (event_id > 0),
    kind VARCHAR(32) NOT NULL CHECK (kind IN
        ('ball','commentary','leaderboard','chat','inningsEnd','summary','cycleEnd','cycleStart')),
    ball_seq BIGINT,
    payload JSON NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (match_id, event_id),
    INDEX ix_ball_kind (match_id, ball_seq, kind),
    FOREIGN KEY (match_id) REFERENCES matches(id),
    FOREIGN KEY (match_id, ball_seq) REFERENCES balls(match_id, seq),
    CHECK (kind <> 'ball' OR ball_seq IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
