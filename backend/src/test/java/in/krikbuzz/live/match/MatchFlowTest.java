package in.krikbuzz.live.match;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.shared.CurrentUser;
import in.krikbuzz.live.shared.JobQueue;
import in.krikbuzz.live.shared.LiveEvent;
import in.krikbuzz.live.shared.OverSettlement;
import in.krikbuzz.live.shared.ScorecardQuery;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static in.krikbuzz.live.shared.LiveEvent.Outcome.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@SpringBootTest(classes = MatchFlowTest.Config.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("local")
@EnabledIfSystemProperty(named = "infra", matches = "true")
@Transactional
class MatchFlowTest {
    @Configuration
    @EnableAutoConfiguration
    static class Config {}

    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;

    private String newMatch() {
        String id = UUID.randomUUID().toString().replace("-", "");
        db.update("INSERT INTO matches VALUES (?,1,1,0,0,UTC_TIMESTAMP(6))", id);
        db.update("INSERT INTO cycles(match_id,cycle_no,first_team_id,second_team_id,started_at) VALUES (?,1,1,2,UTC_TIMESTAMP(6))", id);
        db.update("""
                INSERT INTO innings(match_id,cycle_no,innings_no,batting_team_id,bowling_team_id,striker_id,
                non_striker_id,bowler_id,started_at) VALUES (?,1,1,1,2,1,2,18,UTC_TIMESTAMP(6))
                """, id);
        db.update("INSERT INTO player_figures(match_id,cycle_no,innings_no,player_id) SELECT ?,1,1,id FROM players", id);
        db.update("""
                INSERT INTO match_overs(match_id,cycle_no,innings_no,over_no,bowler_id)
                SELECT ?,1,1,over_no,bowler_id FROM match_overs WHERE match_id='demo' AND cycle_no=1 AND innings_no=1
                """, id);
        return id;
    }

    @Test
    void chaseOnIllegalOpenerAndRolloverKeepHistory() throws Exception {
        String id = newMatch();
        var outcomes = mock(OutcomeSource.class);
        when(outcomes.next()).thenReturn(WICKET,WICKET,WICKET,WICKET,WICKET,WICKET,WICKET,WICKET,WICKET,WICKET,WIDE,NO_BALL);
        var frames = new ArrayList<LiveEvent>();
        var jobs = new ArrayList<JobQueue.Key>();
        var settled = new ArrayList<OverSettlement.ClosedOver>();
        var ticks = new TickService(db, outcomes, e -> { frames.add(e); return frames.size(); }, settled::add, jobs::add, 60000);
        var history = new BallHistory(db, json);
        var reads = new MatchReads(db, history, json);
        assertThat(reads.current(id).orElseThrow().eligible().over()).isOne();
        for (int seq = 1; seq <= 12; seq++) {
            if (seq == 12) {
                db.update("UPDATE matches SET next_due_at=UTC_TIMESTAMP(6) WHERE id=?", id);
                assertThat(ticks.advance(id)).isEqualTo(new TickService.Tick(false,11));
                assertThat(reads.current(id).orElseThrow().eligible().over()).isOne();
            }
            db.update("UPDATE matches SET next_due_at=UTC_TIMESTAMP(6) WHERE id=?", id);
            assertThat(ticks.advance(id)).isEqualTo(new TickService.Tick(true, seq));
            assertThat(ticks.advance(id)).isEqualTo(new TickService.Tick(false, seq));
        }
        var archive = reads.cycle(id, 1).orElseThrow();
        assertFigures(archive, history.page(id, 0, 11, 256));
        assertThat(archive.match().result()).isEqualTo("Australia won by 10 wickets");
        assertThat(archive.eligible()).isNull();
        assertThat(archive.innings().getFirst().wickets()).isEqualTo(10);
        assertThat(archive.innings().getLast().legalBalls()).isZero();
        assertThat(archive.innings().getLast().extras()).isOne();
        assertThat(archive.innings().getLast().target()).isOne();
        var current = reads.current(id).orElseThrow();
        assertThat(current.match().cycle()).isEqualTo(2);
        assertThat(current.eligible().over()).isEqualTo(2);
        assertThat(current.innings().getFirst().players().getFirst().ballsFaced()).isOne();
        assertThat(current.innings().getFirst().players().get(17).conceded()).isOne();
        assertThat(reads.annotated(id, null).at("/recent/0/type").asText()).isEqualTo("ball");
        assertThat(history.page(id, 0, 12, 12)).containsExactlyElementsOf(
                frames.stream().filter(LiveEvent.Ball.class::isInstance).map(LiveEvent.Ball.class::cast).toList());
        assertThat(history.page(id, 10, 12, 1).getFirst().seq()).isEqualTo(11);
        assertThat(reads.lastClosedOver(id,1,11).orElseThrow()).isEqualTo(settled.getLast());
        assertThat(settled).hasSize(3);
        assertThat(jobs).hasSize(24);
        assertThat(frames).hasSize(16);

        db.update("""
                INSERT INTO commentary(match_id,seq,line,source,outcome) VALUES (?,12,'No ball','MOCK','NO_BALL')
                """, id);
        var controller = new MatchController(reads, history, ticks,
                () -> new CurrentUser.Principal(1, "fan", CurrentUser.Role.FAN), json);
        assertThat(controller.card(id, null).at("/recent/0/commentary/source").asText()).isEqualTo("MOCK");
        var response = new MockHttpServletResponse();
        controller.balls(id, 10, response);
        var result = json.readTree(response.getContentAsByteArray());
        assertThat(result.get("balls").size()).isEqualTo(2);
        assertThat(result.at("/balls/0/seq").asLong()).isEqualTo(11);
        assertThat(result.at("/balls/1/commentary/line").asText()).isEqualTo("No ball");
        assertThatThrownBy(() -> controller.balls(id, 13, new MockHttpServletResponse()))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
        assertThatThrownBy(() -> controller.simulate(id))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(403));
    }

    @Test
    void fullLengthTieAndPagedHistoryRemainAccurateAfterRollover() throws Exception {
        String id = newMatch();
        var outcomes = new OutcomeSource() {
            final LiveEvent.Outcome[] over = {WIDE, NO_BALL, ONE, TWO, THREE, FOUR, SIX, DOT};
            int cursor;

            @Override LiveEvent.Outcome next() {
                return over[cursor++ % over.length];
            }
        };
        var settled = new ArrayList<OverSettlement.ClosedOver>();
        var ticks = new TickService(db, outcomes, e -> 1L, settled::add, job -> {}, 60000);
        var history = new BallHistory(db, json);
        var reads = new MatchReads(db, history, json);
        for (int seq = 1; seq <= 321; seq++) {
            if (seq == 321) {
                db.update("UPDATE matches SET next_due_at=UTC_TIMESTAMP(6) WHERE id=?", id);
                assertThat(ticks.advance(id)).isEqualTo(new TickService.Tick(false,320));
            }
            db.update("UPDATE matches SET next_due_at=UTC_TIMESTAMP(6) WHERE id=?", id);
            assertThat(ticks.advance(id)).isEqualTo(new TickService.Tick(true, seq));
        }
        var archive = reads.cycle(id, 1).orElseThrow();
        assertThat(archive.match().status()).isEqualTo(ScorecardQuery.Status.COMPLETE);
        assertThat(archive.match().result()).isEqualTo("Tie");
        assertThat(archive.recent()).hasSize(12).allMatch(ball -> ball.cycle() == 1);
        assertThat(archive.recent().getLast().seq()).isEqualTo(320);
        assertThat(archive.innings()).hasSize(2).allSatisfy(inning -> {
            assertThat(inning.runs()).isEqualTo(360);
            assertThat(inning.extras()).isEqualTo(40);
            assertThat(inning.overs()).isEqualTo("20.0");
            assertThat(inning.runRate()).isEqualByComparingTo("18.00");
        });
        assertThat(settled).hasSize(40).allMatch(over -> over.runs() == 18);
        assertFigures(archive, history.page(id, 0, 320, 320));

        var controller = new MatchController(reads, history, ticks,
                () -> new CurrentUser.Principal(1, "admin", CurrentUser.Role.ADMIN), json);
        assertThat(controller.matches().get("matches")).anyMatch(m -> m.id().equals(id) && m.cycle() == 2);
        assertThat(controller.card(id, 1L).at("/match/result").asText()).isEqualTo("Tie");
        var response = new MockHttpServletResponse();
        controller.balls(id, 0, response);
        var balls = json.readTree(response.getContentAsByteArray()).get("balls");
        assertThat(balls.size()).isEqualTo(321);
        for (int i = 0; i < balls.size(); i++) {
            assertThat(balls.get(i).get("seq").asInt()).isEqualTo(i + 1);
        }
        assertThat(balls.get(320).get("cycle").asInt()).isEqualTo(2);
        var empty = new MockHttpServletResponse();
        controller.balls(id, 321, empty);
        assertThat(empty.getContentAsString()).isEqualTo("{\"balls\":[]}");
        assertThatThrownBy(() -> controller.balls(id, -1, new MockHttpServletResponse()))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
        assertThatThrownBy(() -> controller.card(id, 3L))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
        assertThatThrownBy(() -> controller.simulate("absent-" + id.substring(0, 20)))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
    }

    private void assertFigures(ScorecardQuery.Scorecard card, List<LiveEvent.Ball> history) {
        for (var inning : card.innings()) {
            var balls = history.stream().filter(ball -> ball.innings() == inning.innings()).toList();
            assertThat(inning.runs()).isEqualTo(balls.stream().mapToInt(b -> b.batRuns() + b.extraRuns()).sum());
            assertThat(inning.wickets()).isEqualTo((int) balls.stream().filter(LiveEvent.Ball::wicket).count());
            assertThat(inning.legalBalls()).isEqualTo((int) balls.stream().filter(LiveEvent.Ball::legal).count());
            assertThat(inning.players()).hasSize(22);
            for (var player : inning.players()) {
                var batting = balls.stream().filter(b -> b.strikerId() == player.playerId()).toList();
                var bowling = balls.stream().filter(b -> b.bowlerId() == player.playerId()).toList();
                assertThat(player.batRuns()).isEqualTo(batting.stream().mapToInt(LiveEvent.Ball::batRuns).sum());
                assertThat(player.ballsFaced()).isEqualTo((int) batting.stream().filter(b -> b.outcome() != WIDE).count());
                assertThat(player.fours()).isEqualTo((int) batting.stream().filter(b -> b.outcome() == FOUR).count());
                assertThat(player.sixes()).isEqualTo((int) batting.stream().filter(b -> b.outcome() == SIX).count());
                assertThat(player.dismissed()).isEqualTo(batting.stream().anyMatch(LiveEvent.Ball::wicket));
                assertThat(player.ballsBowled()).isLessThanOrEqualTo(24)
                        .isEqualTo((int) bowling.stream().filter(LiveEvent.Ball::legal).count());
                assertThat(player.conceded()).isEqualTo(bowling.stream().mapToInt(b -> b.batRuns() + b.extraRuns()).sum());
                assertThat(player.wickets()).isEqualTo((int) bowling.stream().filter(LiveEvent.Ball::wicket).count());
            }
        }
    }
}
