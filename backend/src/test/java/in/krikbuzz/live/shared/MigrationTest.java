package in.krikbuzz.live.shared;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "MIGRATION_TEST_PASSWORD", matches = ".+")
class MigrationTest {
    private final DataSource database = new DriverManagerDataSource(
            "jdbc:mysql://127.0.0.1:13307/migration_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true",
            "migration_test", System.getenv("MIGRATION_TEST_PASSWORD"));
    private final JdbcTemplate sql = new JdbcTemplate(database);

    @Test
    void cleanSeedThenConcurrentUpgrade() throws Exception {
        assertThat(count("information_schema.tables WHERE table_schema = DATABASE()")).isZero();
        var seed = Flyway.configure().dataSource(database).target("2").load();
        assertThat(seed.migrate().migrationsExecuted).isEqualTo(2);
        assertThat(count("players WHERE team_id = 1")).isEqualTo(11);
        assertThat(count("players WHERE team_id = 2")).isEqualTo(11);
        assertThat(count("player_figures")).isEqualTo(22);
        assertThat(count("match_overs WHERE started_seq IS NULL AND bowler_id = 18 + MOD(over_no-1,5)"))
                .isEqualTo(20);
        assertThat(count("matches WHERE id='demo' AND last_seq=0 AND last_event_id=0")).isOne();

        // Prove V3–V5 preserve already populated data.
        sql.update("INSERT INTO teams VALUES (99, 'Upgrade fixture')");
        var start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> migrate(start));
            var second = workers.submit(() -> migrate(start));
            start.countDown();
            assertThat(first.get(60, TimeUnit.SECONDS) + second.get(60, TimeUnit.SECONDS)).isEqualTo(3);
        }

        var latest = Flyway.configure().dataSource(database).load();
        latest.validate();
        assertThat(latest.migrate().migrationsExecuted).isZero();
        assertThat(count("flyway_schema_history WHERE success AND version IS NOT NULL")).isEqualTo(5);
        assertThat(count("teams WHERE id=99")).isOne();
        assertThat(count("ai_clients")).isEqualTo(3);
        assertThat(count("users")).isZero();
        assertThat(count("balls")).isZero();
        verifyPredictionConstraints();
        verifyBallAndJobConstraints();
    }

    private int migrate(CountDownLatch start) throws InterruptedException {
        var flyway = Flyway.configure().dataSource(database).load();
        start.await();
        return flyway.migrate().migrationsExecuted;
    }

    private void verifyPredictionConstraints() {
        sql.update("INSERT INTO users(id,email,password_hash,name) VALUES (1,'fan@example.org','fixture','Fan')");
        assertThat(count("users WHERE role='FAN' AND enabled")).isOne();
        String pick = "INSERT INTO predictions(match_id,cycle_no,innings_no,over_no,user_id,bucket) "
                + "VALUES ('demo',1,1,1,1,'6-10')";
        sql.update(pick);
        rejects(pick, 1062);
        rejects("UPDATE predictions SET over_no=21", 1452);
        rejects("UPDATE predictions SET bucket='7'", 3819);
        rejects("UPDATE predictions SET status='SCORED', resolved_at=UTC_TIMESTAMP()", 3819);
        sql.update("UPDATE predictions SET status='SCORED', points=10, resolved_at=UTC_TIMESTAMP()");
        rejects("UPDATE predictions SET points=5", 3819);
    }

    private void verifyBallAndJobConstraints() {
        String wide = """
                INSERT INTO balls(match_id,seq,cycle_no,innings_no,over_no,attempt,striker_id,non_striker_id,
                  bowler_id,outcome,bat_runs,extra_runs,legal,wicket,runs_after,wickets_after,legal_after,occurred_at)
                VALUES ('demo',1,1,1,1,1,1,2,18,'WIDE',0,1,false,false,1,0,0,UTC_TIMESTAMP())
                """;
        sql.update(wide);
        rejects("UPDATE balls SET legal=true, legal_after=1", 3819);
        rejects("UPDATE balls SET outcome='WICKET'", 3819);
        rejects("INSERT INTO events(match_id,event_id,kind,ball_seq,payload) VALUES ('demo',1,'ball',2,'{}')", 1452);
        String job = "INSERT INTO jobs(match_id,seq,kind) VALUES ('demo',1,'COMMENTARY')";
        sql.update(job);
        rejects(job, 1062);
        rejects("UPDATE jobs SET status='RUNNING'", 3819);
        rejects("INSERT INTO summaries(match_id,cycle_no,innings_no,highlights,source) "
                + "VALUES ('demo',1,1,'[]','MOCK')", 3819);
        rejects("INSERT INTO ai_usage VALUES ('QA',UTC_DATE(),1,2)", 3819);
    }

    private int count(String from) {
        return sql.queryForObject("SELECT COUNT(*) FROM " + from, Integer.class);
    }

    private void rejects(String statement, int errorCode) {
        assertThatThrownBy(() -> sql.update(statement))
                .isInstanceOfSatisfying(DataAccessException.class, failure -> {
                    var cause = (java.sql.SQLException) failure.getMostSpecificCause();
                    assertThat(cause.getErrorCode()).isEqualTo(errorCode);
                });
    }
}
