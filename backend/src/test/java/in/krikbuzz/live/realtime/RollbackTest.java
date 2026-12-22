package in.krikbuzz.live.realtime;

import in.krikbuzz.live.match.TickService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"app.ai.mode=MOCK", "app.simulation.enabled=false", "app.jobs.enabled=false"})
@ActiveProfiles("local")
@EnabledIfSystemProperty(named = "infra", matches = "true")
class RollbackTest {
    @Test
    void rollbackDiscardsScoreBallEventsAndJobs(@Autowired JdbcTemplate db,
            @Autowired TickService ticks, @Autowired TransactionTemplate tx) {
        var before = db.queryForMap("SELECT * FROM matches WHERE id='demo'");
        long nextSeq = ((Number)before.get("last_seq")).longValue() + 1;
        tx.executeWithoutResult(state -> {
            db.update("UPDATE matches SET next_due_at=UTC_TIMESTAMP(6) WHERE id='demo'");
            assertThat(ticks.advance("demo").advanced()).isTrue();
            assertThat(ticks.advance("demo").advanced()).isFalse();
            state.setRollbackOnly();
        });
        assertThat(db.queryForMap("SELECT * FROM matches WHERE id='demo'")).isEqualTo(before);
        for (var table : List.of("balls","jobs")) {
            assertThat(db.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE match_id='demo' AND seq=?",
                    Long.class,nextSeq)).isZero();
        }
        assertThat(db.queryForObject("SELECT COUNT(*) FROM events WHERE match_id='demo' AND ball_seq=?",
                Long.class,nextSeq)).isZero();
    }
}
