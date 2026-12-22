package in.krikbuzz.live.bootstrap;

import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("!test")
class ReadinessController {
    private final JdbcTemplate db;
    private final RedisConnectionFactory redis;

    ReadinessController(JdbcTemplate db, RedisConnectionFactory redis) {
        this.db = db;
        this.redis = redis;
    }

    @GetMapping("/api/ready")
    ResponseEntity<Map<String, Boolean>> ready() {
        boolean database = false, cache = false, simulator = false;
        try {
            simulator = Boolean.TRUE.equals(db.queryForObject("""
                    SELECT last_seq > 0 AND next_due_at > UTC_TIMESTAMP(6) - INTERVAL 3 SECOND
                    FROM matches WHERE id='demo'
                    """, Boolean.class));
            database = true;
        } catch (RuntimeException unavailable) {
            // Return component status without exposing connection details.
        }
        try (var conn = redis.getConnection()) {
            cache = "PONG".equals(conn.ping());
        } catch (RuntimeException unavailable) {
            // Polling still serves balls, but chat cannot be admitted.
        }
        return ResponseEntity.status(database && cache && simulator ? 200 : 503)
                .body(Map.of("database", database, "redis", cache, "simulator", simulator));
    }
}
