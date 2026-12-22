package in.krikbuzz.live.prediction;

import in.krikbuzz.live.shared.OverSettlement.ClosedOver;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"app.simulation.enabled=false", "app.jobs.enabled=false", "app.ai.mode=MOCK", "ADMIN_EMAIL=", "ADMIN_PASSWORD="})
@AutoConfigureMockMvc(printOnlyOnFailure = false, print = MockMvcPrint.NONE)
@ActiveProfiles("local")
@Transactional
@EnabledIfSystemProperty(named = "infra", matches = "true")
class PredictionIntegrationTest {
    @Autowired JdbcTemplate sql;
    @Autowired PredictionService service;
    private final String id = UUID.randomUUID().toString().replace("-", "");
    private final long[] users = new long[3];

    @BeforeEach
    void fixture() {
        sql.update("INSERT INTO matches(id,cycle_no,active_innings,next_due_at) VALUES (?,1,1,UTC_TIMESTAMP())", id);
        sql.update("INSERT INTO cycles(match_id,cycle_no,first_team_id,second_team_id,started_at) VALUES (?,1,1,2,UTC_TIMESTAMP())", id);
        sql.update("INSERT INTO innings(match_id,cycle_no,innings_no,batting_team_id,bowling_team_id,started_at) VALUES (?,1,1,1,2,UTC_TIMESTAMP())", id);
        for (int i = 1; i <= 6; i++) {
            sql.update("INSERT INTO match_overs(match_id,cycle_no,innings_no,over_no,bowler_id) VALUES (?,1,1,?,18)", id, i);
        }
        for (int i = 0; i < users.length; i++) {
            sql.update("INSERT INTO users(name,email,password_hash) VALUES ('Asha',?,'fixture')", id + i + "@example.org");
            users[i] = sql.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        }
    }

    @Test
    void illegalOpenerLocksImmediatelyAndRejectsStaleOrDuplicatePicks() {
        var first = new PredictionController.Request(null, 1, 1, "6-10");
        service.submit(id, users[0], first);
        assertThatThrownBy(() -> service.submit(id, users[0], first)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.submit(id, users[1], new PredictionController.Request(2L, 1, 1, "11+")))
                .isInstanceOf(ResponseStatusException.class);
        sql.update("UPDATE match_overs SET started_seq=1,runs=1 WHERE match_id=? AND over_no=1", id);
        assertThatThrownBy(() -> service.submit(id, users[1], first)).isInstanceOf(ResponseStatusException.class);
        service.submit(id, users[1], new PredictionController.Request(1L, 1, 2, "11+"));
        service.submit(id, users[0], new PredictionController.Request(null, 1, 2, "0-5"));
        close(1, 1, true);
        assertThat(service.own(id, users[0])).extracting(PredictionService.Pick::status)
                .containsExactly("SCORED", "VOID");
    }

    @Test
    void settlementRollsBackWithItsEventAndCanBeRetried() {
        service.submit(id, users[0], new PredictionController.Request(null, 1, 1, "6-10"));
        sql.execute((ConnectionCallback<Void>) connection -> {
            var before = connection.setSavepoint();
            close(1, 7, false);
            assertThat(service.own(id, users[0]).getFirst().points()).isEqualTo(10);
            connection.rollback(before);
            return null;
        });
        assertThat(service.own(id, users[0]).getFirst().status()).isEqualTo("PENDING");
        assertThat(sql.queryForObject("SELECT COUNT(*) FROM events WHERE match_id=?", Integer.class, id)).isZero();
        assertThat(sql.queryForObject("SELECT last_event_id FROM matches WHERE id=?", Long.class, id)).isZero();
        close(1, 7, false);
        assertThat(service.board(id, null).entries().getFirst().points()).isEqualTo(10);
        assertThat(sql.queryForObject("SELECT COUNT(*) FROM events WHERE match_id=?", Integer.class, id)).isOne();
    }

    @Test
    void tieBreaksByIdAndBroadcastContainsOnlyTopTen() {
        for (int i = 0; i < 12; i++) {
            sql.update("INSERT INTO users(name,email,password_hash) VALUES ('Fan',?,'fixture')", id + "-tie-" + i + "@example.org");
            long user = sql.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            service.submit(id, user, new PredictionController.Request(1L, 1, 1, "11+"));
        }
        close(1, 0, true);
        var entries = service.board(id, 1L).entries();
        assertThat(entries).hasSize(12).allMatch(entry -> entry.points() == 0);
        assertThat(entries).extracting(entry -> entry.userId()).isSorted().doesNotHaveDuplicates();
        assertThat(sql.queryForObject("SELECT JSON_LENGTH(payload,'$.entries') FROM events WHERE match_id=? AND kind='leaderboard'",
                Integer.class, id)).isEqualTo(10);
    }

    @Test
    void allBucketsAndBoundariesSettleOnce() {
        int[] runs = {0, 5, 6, 10, 11};
        int[][] expected = {{10,3,0},{10,3,0},{3,10,3},{3,10,3},{0,3,10}};
        String[] buckets = {"0-5", "6-10", "11+"};
        for (int i = 0; i < runs.length; i++) {
            for (int j = 0; j < buckets.length; j++) {
                service.submit(id, users[j], new PredictionController.Request(1L, 1, i + 1, buckets[j]));
            }
            close(i + 1, runs[i], i == 4);
            for (int j = 0; j < buckets.length; j++) {
                assertThat(service.own(id, users[j]).get(i).points()).isEqualTo(expected[i][j]);
            }
        }
        assertThat(sql.queryForObject("SELECT COUNT(*) FROM events WHERE match_id=? AND kind='leaderboard'",
                Integer.class, id)).isEqualTo(5);
        assertThat(service.board(id, null).entries()).extracting("points").containsExactly(29L, 26L, 16L);
    }

    private void close(int number, int runs, boolean terminal) {
        sql.update("UPDATE match_overs SET started_seq=?,ended_seq=?,runs=? WHERE match_id=? AND over_no=?",
                number, number, runs, id, number);
        var over = new ClosedOver(id, 1, 1, number, runs, number, terminal, Instant.now());
        service.settle(over);
        service.settle(over);
    }
}
