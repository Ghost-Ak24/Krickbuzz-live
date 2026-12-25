package in.krikbuzz.live.match;

import in.krikbuzz.live.shared.*;
import in.krikbuzz.live.shared.JobQueue.Kind;
import in.krikbuzz.live.shared.LiveEvent.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("!test")
public class TickService {
    private final JdbcTemplate db;
    private final OutcomeSource outcomes;
    private final EventWriter events;
    private final OverSettlement settlement;
    private final JobQueue jobs;
    private final int interval;
    private static final int OVER_BREAK_MS = 7000;
    private static final int INNINGS_BREAK_MS = 15000;

    TickService(JdbcTemplate db, OutcomeSource outcomes, EventWriter events, OverSettlement settlement,
                JobQueue jobs, @Value("${app.simulation.interval-ms:2000}") int interval) {
        if (interval < 1) throw new IllegalArgumentException("Tick interval must be positive");
        this.db = db;
        this.outcomes = outcomes;
        this.events = events;
        this.settlement = settlement;
        this.jobs = jobs;
        this.interval = interval;
    }

    public record Tick(boolean advanced, long seq) {}
    private record Cursor(long cycle, int innings, long seq, LocalDateTime due) {}
    private record Active(DeliveryEngine.State state, Long replacement, long bowler, Long nextBowler,
                          int over, int overRuns, int attempt) {}

    boolean isDue(String id) {
        return Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM matches WHERE id=? AND next_due_at<=UTC_TIMESTAMP(6))", Boolean.class, id));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Tick advance(String id) {
        var cursor = db.query("""
                SELECT cycle_no, active_innings, last_seq, next_due_at FROM matches WHERE id=? FOR UPDATE
                """, (rs, n) -> new Cursor(rs.getLong(1), rs.getInt(2), rs.getLong(3),
                rs.getObject(4, LocalDateTime.class)), id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        // Database time in the locking statement could predate a wait for another node.
        var now = db.queryForObject("SELECT UTC_TIMESTAMP(6)", LocalDateTime.class);
        if (now.isBefore(cursor.due)) return new Tick(false, cursor.seq);

        long cycle = cursor.cycle;
        int innings = cursor.innings;
        boolean restart = innings == 2 && Boolean.TRUE.equals(db.queryForObject("""
                SELECT status='COMPLETE' FROM cycles WHERE match_id=? AND cycle_no=?
                """, Boolean.class, id, cycle));
        if (restart) {
            cycle++;
            innings = 1;
            db.update("""
                    INSERT INTO cycles (match_id,cycle_no,first_team_id,second_team_id,started_at)
                    SELECT match_id,?,first_team_id,second_team_id,? FROM cycles WHERE match_id=? AND cycle_no=?
                    """, cycle, now, id, cursor.cycle);
            openInnings(id, cycle, innings, null, now);
            // Give the new match its own opening prediction window before ball one.
            db.update("""
                    UPDATE matches SET cycle_no=?, active_innings=1,
                        next_due_at=TIMESTAMPADD(MICROSECOND,?,UTC_TIMESTAMP(6)) WHERE id=?
                    """, cycle, OVER_BREAK_MS * 1000L, id);
            events.append(new CycleStart(id,cycle,cursor.seq));
            return new Tick(false,cursor.seq);
        }
        long seq = cursor.seq + 1;
        var active = active(id, cycle, innings, seq);
        var before = active.state;
        var outcome = outcomes.next();
        var delivery = DeliveryEngine.apply(before, outcome, active.replacement);
        var after = delivery.after();
        var ball = new Ball(id, seq, cycle, innings, active.over, active.attempt, outcome,
                delivery.legal(), delivery.wicket(), delivery.bat(), delivery.extras(),
                before.striker(), before.partner(), active.bowler, after.runs(), after.wickets(),
                after.legal(), before.target(), delivery.overEnded(), delivery.inningsEnded(),
                now.toInstant(ZoneOffset.UTC));
        persist(active, delivery, ball, now);
        events.append(ball);
        jobs.enqueue(new JobQueue.Key(id, seq, Kind.COMMENTARY));
        if (ball.wicket()) jobs.enqueue(new JobQueue.Key(id, seq, Kind.PUSH));
        if (ball.overEnded()) {
            settlement.settle(new OverSettlement.ClosedOver(id, cycle, innings, active.over,
                    active.overRuns + delivery.total(), seq, ball.inningsEnded(), ball.occurredAt()));
        }
        if (ball.inningsEnded()) {
            events.append(new InningsEnd(id, cycle, innings, seq, after.runs(), after.wickets()));
            jobs.enqueue(new JobQueue.Key(id, seq, Kind.SUMMARY));
            if (innings == 1) {
                innings = 2;
                openInnings(id, cycle, innings, after.runs() + 1, now);
            } else {
                finish(ball, now);
            }
        }
        int delay = ball.inningsEnded() ? INNINGS_BREAK_MS : ball.overEnded() ? OVER_BREAK_MS : interval;
        db.update("""
                UPDATE matches SET cycle_no=?, active_innings=?, last_seq=?,
                    next_due_at=TIMESTAMPADD(MICROSECOND,?,UTC_TIMESTAMP(6)) WHERE id=?
                """, cycle, innings, seq, delay * 1000L, id);
        return new Tick(true, seq);
    }

    private Active active(String id, long cycle, int innings, long seq) {
        return db.queryForObject("""
                SELECT i.*, o.over_no, o.runs over_runs, o.started_seq, p.id replacement, n.bowler_id next_bowler
                FROM innings i JOIN match_overs o USING(match_id,cycle_no,innings_no)
                LEFT JOIN players p ON p.team_id=i.batting_team_id AND p.slot=i.next_slot
                LEFT JOIN match_overs n ON n.match_id=i.match_id AND n.cycle_no=i.cycle_no
                    AND n.innings_no=i.innings_no AND n.over_no=o.over_no+1
                WHERE i.match_id=? AND i.cycle_no=? AND i.innings_no=?
                    AND o.over_no=1+FLOOR(i.legal_balls/6)
                """, (rs, row) -> {
            var state = new DeliveryEngine.State(rs.getInt("runs"), rs.getInt("wickets"),
                    rs.getInt("legal_balls"), rs.getObject("target", Integer.class), rs.getLong("striker_id"),
                    rs.getLong("non_striker_id"), rs.getInt("next_slot"));
            Long start = rs.getObject("started_seq", Long.class);
            return new Active(state, rs.getObject("replacement", Long.class), rs.getLong("bowler_id"),
                    rs.getObject("next_bowler", Long.class), rs.getInt("over_no"), rs.getInt("over_runs"),
                    start == null ? 1 : Math.toIntExact(seq - start + 1));
        }, id, cycle, innings);
    }

    private void persist(Active active, DeliveryEngine.Delivery d, Ball b, LocalDateTime now) {
        var state = d.after();
        db.update("""
                INSERT INTO balls(match_id, seq, cycle_no, innings_no, over_no, attempt, striker_id, non_striker_id,
                    bowler_id, outcome, bat_runs, extra_runs, legal, wicket, runs_after, wickets_after, legal_after, occurred_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, b.matchId(), b.seq(), b.cycle(), b.innings(), b.over(), b.attempt(), b.strikerId(), b.nonStrikerId(),
                b.bowlerId(), b.outcome().name(), b.batRuns(), b.extraRuns(), b.legal(), b.wicket(), b.runsAfter(),
                b.wicketsAfter(), b.legalAfter(), now);
        db.update("""
                UPDATE match_overs SET runs=runs+?, legal_balls=legal_balls+?,
                    started_seq=COALESCE(started_seq,?), ended_seq=?
                WHERE match_id=? AND cycle_no=? AND innings_no=? AND over_no=?
                """, d.total(), b.legal(), b.seq(), b.overEnded() ? b.seq() : null,
                b.matchId(), b.cycle(), b.innings(), b.over());
        db.update("""
                UPDATE player_figures SET bat_runs=bat_runs+?, balls_faced=balls_faced+?,
                    fours=fours+?, sixes=sixes+?, dismissed=?
                WHERE match_id=? AND cycle_no=? AND innings_no=? AND player_id=?
                """, b.batRuns(), b.outcome() != Outcome.WIDE, b.batRuns() == 4, b.batRuns() == 6, b.wicket(),
                b.matchId(), b.cycle(), b.innings(), b.strikerId());
        db.update("""
                UPDATE player_figures SET balls_bowled=balls_bowled+?, conceded=conceded+?, wickets=wickets+?,
                    wides=wides+?, no_balls=no_balls+?
                WHERE match_id=? AND cycle_no=? AND innings_no=? AND player_id=?
                """, b.legal(), d.total(), b.wicket(), b.outcome() == Outcome.WIDE, b.outcome() == Outcome.NO_BALL,
                b.matchId(), b.cycle(), b.innings(), b.bowlerId());
        Long bowler = b.bowlerId();
        if (b.overEnded()) bowler = active.nextBowler;
        db.update("""
                UPDATE innings SET runs=?, extras=extras+?, wickets=?, legal_balls=?, striker_id=?, non_striker_id=?,
                    bowler_id=?, next_slot=?, ended_at=?, end_seq=?
                WHERE match_id=? AND cycle_no=? AND innings_no=?
                """, b.runsAfter(), b.extraRuns(), b.wicketsAfter(), b.legalAfter(),
                b.inningsEnded() ? null : state.striker(), b.inningsEnded() ? null : state.partner(),
                b.inningsEnded() ? null : bowler, state.nextSlot(), b.inningsEnded() ? now : null,
                b.inningsEnded() ? b.seq() : null, b.matchId(), b.cycle(), b.innings());
    }

    private void openInnings(String id, long cycle, int innings, Integer target, LocalDateTime now) {
        db.update("""
                INSERT INTO innings(match_id,cycle_no,innings_no,batting_team_id,bowling_team_id,
                                    target,striker_id,non_striker_id,bowler_id,started_at)
                SELECT c.match_id,c.cycle_no,?,s.team_id,b.team_id,?,s.id,p.id,b.id,?
                FROM cycles c
                JOIN players s ON s.team_id=IF(?=1,c.first_team_id,c.second_team_id) AND s.slot=1
                JOIN players p ON p.team_id=s.team_id AND p.slot=2
                JOIN players b ON b.team_id=IF(?=1,c.second_team_id,c.first_team_id) AND b.slot=7
                WHERE c.match_id=? AND c.cycle_no=?
                """, innings, target, now, innings, innings, id, cycle);
        db.update("""
                INSERT INTO player_figures(match_id,cycle_no,innings_no,player_id)
                SELECT i.match_id,i.cycle_no,i.innings_no,p.id FROM innings i
                JOIN players p ON p.team_id IN (i.batting_team_id,i.bowling_team_id)
                WHERE i.match_id=? AND i.cycle_no=? AND i.innings_no=?
                """, id, cycle, innings);
        db.update("""
                INSERT INTO match_overs(match_id,cycle_no,innings_no,over_no,bowler_id)
                WITH RECURSIVE overs(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM overs WHERE n<20)
                SELECT i.match_id,i.cycle_no,i.innings_no,n,p.id FROM innings i
                CROSS JOIN overs JOIN players p ON p.team_id=i.bowling_team_id AND p.slot=7+MOD(n-1,5)
                WHERE i.match_id=? AND i.cycle_no=? AND i.innings_no=?
                """, id, cycle, innings);
    }

    private void finish(Ball b, LocalDateTime now) {
        int gap = b.target() - b.runsAfter();
        Long winner = null;
        String result = "Tie";
        if (gap != 1) {
            var team = db.queryForMap("""
                    SELECT t.id,t.name FROM cycles c JOIN teams t ON t.id=IF(?,c.second_team_id,c.first_team_id)
                    WHERE c.match_id=? AND c.cycle_no=?
                    """, gap <= 0, b.matchId(), b.cycle());
            winner = (Long) team.get("id");
            int margin = gap <= 0 ? 10 - b.wicketsAfter() : gap - 1;
            result = team.get("name") + " won by " + margin + (gap <= 0 ? " wicket" : " run") + (margin == 1 ? "" : "s");
        }
        db.update("""
                UPDATE cycles SET ended_at=?, status='COMPLETE', winner_team_id=?, result=?
                WHERE match_id=? AND cycle_no=?
                """, now, winner, result, b.matchId(), b.cycle());
        events.append(new CycleEnd(b.matchId(), b.cycle(), b.seq(), result));
    }
}
