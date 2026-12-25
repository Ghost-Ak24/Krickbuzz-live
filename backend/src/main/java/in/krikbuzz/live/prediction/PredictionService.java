package in.krikbuzz.live.prediction;

import in.krikbuzz.live.shared.EventWriter;
import in.krikbuzz.live.shared.LiveEvent;
import in.krikbuzz.live.shared.OverSettlement;
import java.sql.Timestamp;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("!test")
class PredictionService implements OverSettlement {
    record Pick(long cycle, int innings, int over, String bucket, String status, Integer points) {}
    record Board(long cycle, List<LiveEvent.Entry> entries) {}
    private record Match(long cycle, int innings) {}

    private final JdbcTemplate sql;
    private final EventWriter events;

    PredictionService(JdbcTemplate sql, EventWriter events) {
        this.sql = sql;
        this.events = events;
    }

    private Match match(String id, boolean lock) {
        return sql.query("SELECT cycle_no, active_innings FROM matches WHERE id=?" + (lock ? " FOR UPDATE" : ""),
                (rs, n) -> new Match(rs.getLong(1), rs.getInt(2)), id).stream()
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Pick submit(String id, long userId, PredictionController.Request request) {
        var current = match(id, true);
        if ((request.cycle() != null && request.cycle() != current.cycle())
                || request.innings() != current.innings()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        // The simulator takes the same match lock before writing started_seq, including on extras.
        Integer eligible = sql.queryForObject("""
                SELECT MIN(o.over_no) FROM match_overs o
                JOIN innings i USING (match_id, cycle_no, innings_no)
                JOIN cycles c USING (match_id, cycle_no)
                WHERE o.match_id=? AND o.cycle_no=? AND o.innings_no=? AND o.started_seq IS NULL
                  AND o.over_no=1+FLOOR(i.legal_balls/6)
                  AND c.status='LIVE' AND i.ended_at IS NULL
                """, Integer.class, id, current.cycle(), current.innings());
        if (eligible == null || eligible != request.over()) throw new ResponseStatusException(HttpStatus.CONFLICT);
        try {
            sql.update("""
                    INSERT INTO predictions(match_id,cycle_no,innings_no,over_no,user_id,bucket)
                    VALUES (?,?,?,?,?,?)
                    """, id, current.cycle(), current.innings(), eligible, userId, request.bucket());
        } catch (DuplicateKeyException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        return new Pick(current.cycle(), current.innings(), eligible, request.bucket(), "PENDING", null);
    }

    @Transactional(readOnly = true)
    public List<Pick> own(String id, long userId) {
        var current = match(id, false);
        return sql.query("""
                SELECT cycle_no, innings_no, over_no, bucket, status, points FROM predictions
                WHERE match_id=? AND cycle_no=? AND user_id=? ORDER BY innings_no, over_no
                """, (rs, n) -> new Pick(rs.getLong(1), rs.getInt(2), rs.getInt(3), rs.getString(4),
                        rs.getString(5), rs.getObject(6, Integer.class)), id, current.cycle(), userId);
    }

    @Transactional(readOnly = true)
    public Board board(String id, Long cycle) {
        long selected = cycle == null ? match(id, false).cycle() : cycle;
        if (cycle != null && sql.queryForObject("SELECT COUNT(*) FROM cycles WHERE match_id=? AND cycle_no=?",
                Integer.class, id, selected) == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return new Board(selected, standings(id, selected, false));
    }

    private List<LiveEvent.Entry> standings(String id, long cycle, boolean topTen) {
        return sql.query("""
                SELECT p.user_id, u.name, SUM(p.points) AS total FROM predictions p
                JOIN users u ON u.id=p.user_id
                WHERE p.match_id=? AND p.cycle_no=? AND p.status='SCORED'
                GROUP BY p.user_id, u.name ORDER BY total DESC, p.user_id
                """ + (topTen ? " LIMIT 10" : ""),
                (rs, n) -> new LiveEvent.Entry(n + 1, rs.getLong(1), rs.getString(2), rs.getLong(3)), id, cycle);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void settle(ClosedOver over) {
        var time = Timestamp.from(over.endedAt());
        int updated = sql.update("""
                UPDATE match_overs SET settled_at=?
                WHERE match_id=? AND cycle_no=? AND innings_no=? AND over_no=? AND ended_seq=?
                  AND settled_at IS NULL
                """, time, over.matchId(), over.cycle(), over.innings(), over.over(), over.throughSeq());
        if (updated == 0) return;
        int actual = over.runs() <= 5 ? 0 : over.runs() <= 10 ? 1 : 2;
        sql.update("""
                UPDATE predictions
                SET status='SCORED', resolved_at=?,
                    points=CASE ABS((CASE bucket WHEN '0-5' THEN 0 WHEN '6-10' THEN 1 ELSE 2 END) - ?)
                           WHEN 0 THEN 10 WHEN 1 THEN 3 ELSE 0 END
                WHERE match_id=? AND cycle_no=? AND innings_no=? AND over_no=? AND status='PENDING'
                """, time, actual, over.matchId(), over.cycle(), over.innings(), over.over());
        if (over.inningsEnded()) {
            sql.update("""
                    UPDATE predictions SET status='VOID', resolved_at=?
                    WHERE match_id=? AND cycle_no=? AND innings_no=? AND over_no>? AND status='PENDING'
                    """, time, over.matchId(), over.cycle(), over.innings(), over.over());
        }
        events.append(new LiveEvent.Leaderboard(over.matchId(), over.cycle(), over.throughSeq(),
                standings(over.matchId(), over.cycle(), true)));
    }
}
