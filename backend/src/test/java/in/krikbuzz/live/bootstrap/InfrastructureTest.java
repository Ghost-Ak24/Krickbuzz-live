package in.krikbuzz.live.bootstrap;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"app.ai.mode=MOCK", "app.simulation.enabled=false", "app.jobs.enabled=false"})
@ActiveProfiles("local")
@EnabledIfSystemProperty(named = "infra", matches = "true")
class InfrastructureTest {
    @Test
    void servicesRespond(@Autowired JdbcTemplate jdbc, @Autowired Flyway flyway,
                         @Autowired RedisConnectionFactory redis) {
        assertThat(jdbc.queryForObject("SELECT 1", Integer.class)).isEqualTo(1);
        flyway.validate();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history
                WHERE success AND version IN ('1','2','3','4','5')
                """, Long.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM match_overs
                WHERE match_id='demo' AND cycle_no=1 AND innings_no=1
                """, Long.class)).isEqualTo(20);
        try (var connection = redis.getConnection()) {
            assertThat(connection.ping()).isEqualTo("PONG");
        }
    }
}
