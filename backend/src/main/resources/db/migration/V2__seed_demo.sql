INSERT INTO teams (id, name) VALUES (1, 'India'), (2, 'Australia');

INSERT INTO players (id, team_id, slot, name) VALUES
    (1, 1, 1, 'Rohit'),
    (2, 1, 2, 'Gill'),
    (3, 1, 3, 'Kohli'),
    (4, 1, 4, 'Suryakumar'),
    (5, 1, 5, 'Rahul'),
    (6, 1, 6, 'Hardik'),
    (7, 1, 7, 'Jadeja'),
    (8, 1, 8, 'Axar'),
    (9, 1, 9, 'Kuldeep'),
    (10, 1, 10, 'Bumrah'),
    (11, 1, 11, 'Arshdeep'),
    (12, 2, 1, 'Head'),
    (13, 2, 2, 'Warner'),
    (14, 2, 3, 'Marsh'),
    (15, 2, 4, 'Smith'),
    (16, 2, 5, 'Maxwell'),
    (17, 2, 6, 'Stoinis'),
    (18, 2, 7, 'Wade'),
    (19, 2, 8, 'Cummins'),
    (20, 2, 9, 'Starc'),
    (21, 2, 10, 'Zampa'),
    (22, 2, 11, 'Hazlewood');

INSERT INTO matches (id, cycle_no, active_innings, next_due_at)
VALUES ('demo', 1, 1, UTC_TIMESTAMP(6));

INSERT INTO cycles (match_id, cycle_no, first_team_id, second_team_id, started_at)
SELECT id, cycle_no, 1, 2, next_due_at FROM matches WHERE id = 'demo';

INSERT INTO innings (match_id, cycle_no, innings_no, batting_team_id, bowling_team_id,
                     striker_id, non_striker_id, bowler_id, started_at)
SELECT id, cycle_no, 1, 1, 2, 1, 2, 18, next_due_at FROM matches WHERE id = 'demo';

INSERT INTO player_figures (match_id, cycle_no, innings_no, player_id)
SELECT 'demo', 1, 1, id FROM players WHERE team_id IN (1, 2);

INSERT INTO match_overs (match_id, cycle_no, innings_no, over_no, bowler_id)
WITH RECURSIVE overs(n) AS (
    SELECT 1 UNION ALL SELECT n + 1 FROM overs WHERE n < 20
)
SELECT 'demo', 1, 1, n, 18 + MOD(n - 1, 5) FROM overs;
