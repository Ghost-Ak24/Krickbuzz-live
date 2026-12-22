package in.krikbuzz.live.match;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import in.krikbuzz.live.shared.LiveEvent.Ball;
import in.krikbuzz.live.shared.LiveEvent.Outcome;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("!test")
public class BallHistory {
    private static final String SQL = """
            SELECT b.*,i.target,i.end_seq=b.seq innings_ended,o.ended_seq=b.seq over_ended
            FROM balls b JOIN innings i USING(match_id,cycle_no,innings_no)
            JOIN match_overs o USING(match_id,cycle_no,innings_no,over_no)
            """;
    private static final String PAGE = """
            WHERE b.match_id=? AND b.seq>? AND b.seq<=? ORDER BY b.seq LIMIT ?
            """;

    private final JdbcTemplate db;
    private final ObjectMapper mapper;

    BallHistory(JdbcTemplate db, ObjectMapper mapper) {
        this.db = db;
        this.mapper = mapper;
    }

    public List<Ball> page(String matchId, long since, long throughSeq, int limit) {
        return db.query(SQL + PAGE, BallHistory::ball, matchId, since, throughSeq, limit);
    }

    List<Ball> recent(String id, long cycle) {
        return db.query(SQL + " WHERE b.match_id=? AND b.cycle_no=? ORDER BY b.seq DESC LIMIT 12",
                BallHistory::ball, id, cycle).reversed();
    }

    List<ObjectNode> annotated(String id, long since, long through, int limit) {
        var page = page(id, since, through, limit);
        if (page.isEmpty()) return List.of();
        return annotate(id, page);
    }

    List<ObjectNode> annotate(String id, List<Ball> balls) {
        if (balls.isEmpty()) return List.of();
        var rows = new java.util.HashMap<Long, ObjectNode>();
        db.query("""
                SELECT seq,line,source FROM commentary WHERE match_id=? AND seq BETWEEN ? AND ?
                """, rs -> {
            long seq = rs.getLong("seq");
            rows.put(seq, mapper.createObjectNode().put("seq", seq)
                    .put("line", rs.getString("line")).put("source", rs.getString("source")));
        }, id, balls.getFirst().seq(), balls.getLast().seq());
        return balls.stream().map(b -> {
            ObjectNode result = mapper.valueToTree(b);
            result.set("commentary", rows.get(b.seq()));
            return result;
        }).toList();
    }

    private static Ball ball(ResultSet rs, int n) throws SQLException {
        return new Ball(rs.getString("match_id"), rs.getLong("seq"), rs.getLong("cycle_no"),
                rs.getInt("innings_no"), rs.getInt("over_no"), rs.getInt("attempt"),
                Outcome.valueOf(rs.getString("outcome")), rs.getBoolean("legal"), rs.getBoolean("wicket"),
                rs.getInt("bat_runs"), rs.getInt("extra_runs"), rs.getLong("striker_id"),
                rs.getLong("non_striker_id"), rs.getLong("bowler_id"), rs.getInt("runs_after"),
                rs.getInt("wickets_after"), rs.getInt("legal_after"), rs.getObject("target", Integer.class),
                rs.getBoolean("over_ended"), rs.getBoolean("innings_ended"),
                rs.getObject("occurred_at", LocalDateTime.class).toInstant(ZoneOffset.UTC));
    }
}
