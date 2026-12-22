package in.krikbuzz.live.prediction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Run via the isolated two-node script only, with an empty scratch database. */
@EnabledIfSystemProperty(named = "predictionRace", matches = "true")
class TwoNodePredictionTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient client = HttpClient.newHttpClient();
    private final DriverManagerDataSource data = new DriverManagerDataSource(
            "jdbc:mysql://127.0.0.1:13318/race_test", "race_test", System.getenv("MYSQL_PASSWORD"));
    private final JdbcTemplate sql = new JdbcTemplate(data);

    @Test
    void duplicateSignupAndPredictionRaces() throws Exception {
        assertThat(sql.queryForObject("SELECT last_seq FROM matches WHERE id='demo'", Long.class)).isZero();
        var email = UUID.randomUUID() + "@example.org";
        String password = UUID.randomUUID().toString();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var signup = new CountDownLatch(1);
            var a = pool.submit(() -> {
                signup.await();
                return send(0, "/auth/signup", null, Map.of("email", email, "password", password, "name", "Fan"));
            });
            var b = pool.submit(() -> {
                signup.await();
                return send(1, "/auth/signup", null, Map.of("email", email.toUpperCase(java.util.Locale.ROOT),
                        "password", password, "name", "Fan"));
            });
            signup.countDown();
            assertThat(List.of(a.get().statusCode(), b.get().statusCode())).containsExactlyInAnyOrder(201, 409);
            var login = send(1, "/auth/login", null, Map.of("email", email, "password", password));
            var auth = json(login, 200);
            assertThat(auth.at("/user/role").asText()).isEqualTo("FAN");
            String token = auth.get("token").asText();
            String simulate = "/matches/demo/simulate";
            json(send(0, simulate, null, Map.of()), 401);
            json(send(1, simulate, token, Map.of()), 403);
            var admin = json(send(0, "/auth/login", null, Map.of(
                    "email", System.getenv("ADMIN_EMAIL"), "password", System.getenv("ADMIN_PASSWORD"))), 200);
            assertThat(admin.at("/user/role").asText()).isEqualTo("ADMIN");
            sql.update("UPDATE matches SET next_due_at=UTC_TIMESTAMP()+INTERVAL 1 HOUR WHERE id='demo'");
            var earlyTick = json(send(1, simulate, admin.get("token").asText(), Map.of()), 200);
            assertThat(earlyTick.required("advanced").booleanValue()).isFalse();
            assertThat(earlyTick.required("seq").longValue()).isZero();
            var pick = Map.of("innings", 1, "over", 1, "bucket", "6-10");
            String path = "/matches/demo/predictions";
            assertThat(json(send(0, path, null, pick), 401).at("/error/code").asText()).isEqualTo("UNAUTHORIZED");
            json(send(1, path, token, Map.of("innings",1,"over",1,"bucket","bad")), 400);

            // Concurrent duplicates on both nodes before the opener.
            var responses = new ArrayList<Future<HttpResponse<String>>>();
            for (int i = 0; i < 20; i++) {
                int node = i % 2;
                responses.add(pool.submit(() -> send(node, path, token, pick)));
            }
            int accepted = 0;
            for (var response : responses) {
                var reply = response.get();
                if (reply.statusCode() == 201) {
                    var body = json(reply, 201);
                    assertThat(body.path("status").asText()).isEqualTo("PENDING");
                    assertThat(body.path("bucket").asText()).isEqualTo("6-10");
                    accepted++;
                } else json(reply, 409);
            }
            assertThat(accepted).isOne();
            assertThat(json(send(1, path + "/me", token, null), 200).path("picks").size()).isOne();

            // A distinct user has no duplicate key and must still be locked out.
            var second = json(send(0, "/auth/signup", null, Map.of("email", "b-" + email,
                    "password", password, "name", "Fan")), 201).get("token").asText();
            responses.clear();
            var started = new CountDownLatch(20);
            new TransactionTemplate(new DataSourceTransactionManager(data)).executeWithoutResult(tx -> {
                sql.queryForObject("SELECT cycle_no FROM matches WHERE id='demo' FOR UPDATE", Long.class);
                sql.update("UPDATE match_overs SET started_seq=1,runs=1 WHERE match_id='demo' AND over_no=1");
                sql.update("""
                        INSERT INTO balls(match_id,seq,cycle_no,innings_no,over_no,attempt,striker_id,non_striker_id,
                          bowler_id,outcome,bat_runs,extra_runs,legal,wicket,runs_after,wickets_after,legal_after,occurred_at)
                        VALUES ('demo',1,1,1,1,1,1,2,18,'WIDE',0,1,false,false,1,0,0,UTC_TIMESTAMP())
                        """);
                for (int i = 0; i < 20; i++) {
                    int node = i % 2;
                    responses.add(pool.submit(() -> {
                        started.countDown();
                        return send(node, path, second, pick);
                    }));
                }
                try {
                    assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                    Thread.sleep(300);
                    assertThat(responses).noneMatch(Future::isDone);
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
            });
            for (var response : responses) json(response.get(), 409);
            assertThat(sql.queryForObject("SELECT COUNT(*) FROM predictions", Integer.class)).isOne();
            var board = json(send(0, "/matches/demo/leaderboard", null, null), 200);
            assertThat(board.path("cycle").asLong()).isEqualTo(1);
            assertThat(board.path("entries").isArray()).isTrue();
        }
    }

    private HttpResponse<String> send(int node, String path, String token, Object body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + (18092 + node) + "/api" + path))
                .timeout(Duration.ofSeconds(30));
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode json(HttpResponse<String> response, int expected) throws Exception {
        assertThat(response.statusCode()).isEqualTo(expected);
        var value = mapper.readTree(response.body());
        if (expected >= 400) {
            assertThat(value.at("/error/code").asText()).isNotBlank();
            assertThat(value.at("/error/requestId").asText()).isNotBlank();
        }
        return value;
    }
}
