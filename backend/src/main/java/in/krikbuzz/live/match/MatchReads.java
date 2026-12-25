package in.krikbuzz.live.match;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import in.krikbuzz.live.shared.LiveEvent.Ball;
import in.krikbuzz.live.shared.OverSettlement.ClosedOver;
import in.krikbuzz.live.shared.ScorecardQuery;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("!test")
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class MatchReads implements ScorecardQuery {
    private final JdbcTemplate db;
    private final BallHistory history;
    private final ObjectMapper mapper;

    MatchReads(JdbcTemplate db, BallHistory history, ObjectMapper mapper) {
        this.db = db;
        this.history = history;
        this.mapper = mapper;
    }

    private static final String MATCH = """
            SELECT m.id,c.cycle_no,c.status,t.name,u.name,
                   IF(c.cycle_no=m.cycle_no,m.active_innings,2),m.last_seq,c.result
            FROM matches m JOIN cycles c ON c.match_id=m.id
            JOIN teams t ON t.id=c.first_team_id JOIN teams u ON u.id=c.second_team_id
            """;

    private List<Match> matches(String predicate, Object... args) {
        return db.query(MATCH + predicate, (rs, n) -> new Match(rs.getString(1), rs.getLong(2),
                Status.valueOf(rs.getString(3)), List.of(rs.getString(4), rs.getString(5)),
                rs.getInt(6), rs.getLong(7), rs.getString(8)), args);
    }

    public List<Match> all() {
        return matches("WHERE c.cycle_no=m.cycle_no ORDER BY m.id");
    }

    public long watermark(String id) {
        return db.query("SELECT last_seq FROM matches WHERE id=?", (rs, n) -> rs.getLong(1), id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @Override
    public Optional<Scorecard> current(String id) {
        return matches("WHERE m.id=? AND c.cycle_no=m.cycle_no", id).stream().findFirst().map(this::card);
    }

    @Override
    public Optional<Scorecard> cycle(String id, long cycle) {
        return matches("WHERE m.id=? AND c.cycle_no=?", id, cycle).stream().findFirst().map(this::card);
    }

    public ObjectNode annotated(String id, Long cycle) {
        var card = (cycle == null ? current(id) : cycle(id, cycle))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        ObjectNode json = mapper.valueToTree(card);
        json.set("recent", mapper.valueToTree(history.annotate(id, card.recent())));
        return json;
    }

    @Override
    public Optional<Ball> ball(String id, long seq) {
        if (seq < 1) return Optional.empty();
        return history.page(id, seq - 1, seq, 1).stream().findFirst();
    }

    @Override
    public Optional<ClosedOver> lastClosedOver(String id, long cycle, long throughSeq) {
        return db.query("""
                SELECT o.innings_no,o.over_no,o.runs,o.ended_seq,o.ended_seq=i.end_seq,b.occurred_at
                FROM match_overs o JOIN innings i USING(match_id,cycle_no,innings_no)
                JOIN balls b ON b.match_id=o.match_id AND b.seq=o.ended_seq
                WHERE o.match_id=? AND o.cycle_no=? AND o.ended_seq<=?
                ORDER BY o.ended_seq DESC LIMIT 1
                """, (rs, n) -> new ClosedOver(id, cycle, rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getLong(4),
                rs.getBoolean(5), rs.getObject(6, LocalDateTime.class).toInstant(ZoneOffset.UTC)), id, cycle, throughSeq)
                .stream().findFirst();
    }

    private Scorecard card(Match m) {
        var innings = db.query("""
                SELECT i.*,t.name batting,u.name bowling,s.highlights
                FROM innings i JOIN teams t ON t.id=i.batting_team_id JOIN teams u ON u.id=i.bowling_team_id
                LEFT JOIN summaries s USING(match_id,cycle_no,innings_no)
                WHERE i.match_id=? AND i.cycle_no=? ORDER BY i.innings_no
                """, (rs, n) -> {
            int number = rs.getInt("innings_no");
            int balls = rs.getInt("legal_balls");
            int runs = rs.getInt("runs");
            return new Innings(number, rs.getString("batting"), rs.getString("bowling"), runs,
                    rs.getInt("wickets"), rs.getInt("extras"), balls, balls / 6 + "." + balls % 6,
                    rate(6, runs, balls), rs.getObject("target", Integer.class),
                    rs.getObject("striker_id", Long.class), rs.getObject("non_striker_id", Long.class),
                    rs.getObject("bowler_id", Long.class), players(m, number), highlights(rs.getString("highlights")));
        }, m.id(), m.cycle());
        Target eligible = null;
        if (m.status() == Status.LIVE) {
            eligible = db.query("""
                    SELECT over_no FROM match_overs WHERE match_id=? AND cycle_no=? AND innings_no=?
                    AND started_seq IS NULL AND over_no=? LIMIT 1
                    """, (rs, n) -> new Target(m.cycle(), m.innings(), rs.getInt(1)),
                    m.id(), m.cycle(), m.innings(), 1 + innings.getLast().legalBalls()/6).stream().findFirst().orElse(null);
        }
        return new Scorecard(m, m.lastSeq(), innings, history.recent(m.id(), m.cycle()), eligible);
    }

    private List<Figures> players(Match m, int innings) {
        return db.query("""
                SELECT f.*,p.name,t.name team FROM player_figures f JOIN players p ON p.id=f.player_id
                JOIN teams t ON t.id=p.team_id WHERE f.match_id=? AND f.cycle_no=? AND f.innings_no=?
                ORDER BY t.id,p.slot
                """, (rs, n) -> {
            int runs = rs.getInt("bat_runs"), faced = rs.getInt("balls_faced");
            int conceded = rs.getInt("conceded"), bowled = rs.getInt("balls_bowled");
            return new Figures(rs.getLong("player_id"), rs.getString("name"), rs.getString("team"),
                    runs, faced, rs.getInt("fours"), rs.getInt("sixes"), rs.getBoolean("dismissed"),
                    rate(100, runs, faced), bowled, conceded, rs.getInt("wickets"), rate(6, conceded, bowled));
        }, m.id(), m.cycle(), innings);
    }

    private static BigDecimal rate(int factor, int runs, int balls) {
        return balls == 0 ? null : BigDecimal.valueOf((long) factor * runs)
                .divide(BigDecimal.valueOf(balls), 2, RoundingMode.HALF_UP);
    }

    private List<String> highlights(String json) {
        if (json == null) return null;
        try {
            return List.of(mapper.readValue(json, String[].class));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Invalid stored highlights", ex);
        }
    }
}
