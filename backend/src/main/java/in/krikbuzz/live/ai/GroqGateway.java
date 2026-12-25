package in.krikbuzz.live.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadLocalRandom;

@Component
@Profile("!test")
final class GroqGateway implements AiGateway {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GroqGateway.class);
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final ObjectMapper mapper;
    private final Mode mode;
    private final MeterRegistry metrics;
    private final Map<Client, Transport> clients = new EnumMap<>(Client.class);

    @Autowired
    GroqGateway(Environment env, JdbcTemplate db, TransactionTemplate tx, ObjectMapper mapper, MeterRegistry metrics) {
        this(env, db, tx, mapper, metrics, timeout -> HttpClient.newBuilder().connectTimeout(timeout).build());
    }

    GroqGateway(Environment env, JdbcTemplate db, TransactionTemplate tx, ObjectMapper mapper, MeterRegistry metrics,
                Function<Duration,HttpClient> factory) {
        this.db = db;
        this.tx = tx;
        this.mapper = mapper;
        this.metrics = metrics;
        mode = env.getProperty("app.ai.mode", Mode.class, Mode.HYBRID);
        if (mode != Mode.MOCK && env.getProperty("AI_EXTERNAL_ENABLED", Boolean.class, false)) {
            for (Client client : Client.values()) {
                Transport transport = new Transport(env, client, factory);
                if (transport.configured()) clients.put(client, transport);
            }
        }
    }

    public Mode mode() { return mode; }

    @Override
    public Optional<String> request(Client client, String instructions, Object facts, boolean summary) {
        Transport transport = clients.get(client);
        if (transport == null || !transport.permits.tryAcquire()) return Optional.empty();
        try {
            var payload = new LinkedHashMap<String,Object>();
            payload.put("model",transport.model);
            payload.put("max_completion_tokens", client == Client.QA ? 1024 : 512);
            payload.put("temperature",0.1);
            if (transport.model.startsWith("openai/gpt-oss-")) payload.put("reasoning_effort","low");
            payload.put("messages", List.of(Map.of("role","system","content", instructions),
                    Map.of("role","user","content", mapper.writeValueAsString(facts))));
            String body = mapper.writeValueAsString(payload);
            for (int i = 0; i <= transport.retries; i++) {
                if (!reserve(client, transport, summary)) break;
                metrics.counter("krikbuzz.ai.attempts","client",client.name()).increment();
                try {
                    HttpResponse<String> response = transport.post(body);
                    int status = response.statusCode();
                    if (status != 200) log.warn("Groq {} returned HTTP {}",client,status);
                    if (status == 429 || status == 402) {
                        cooldown(client, response.headers().firstValue("Retry-After").orElse(""));
                        break;
                    }
                    if (status >= 500 && status < 600) continue;
                    if (status != 200 || response.body().length() > 32768) break;
                    var content = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                            .readTree(response.body()).at("/choices/0/message/content");
                    if (content.isTextual() && !content.textValue().isBlank()) return Optional.of(content.textValue().strip());
                    break;
                } catch (com.fasterxml.jackson.core.JsonProcessingException malformed) {
                    break;
                } catch (IOException transientFailure) {
                    log.warn("Groq {} transport failed ({})",client,transientFailure.getClass().getSimpleName());
                    // The next iteration must reserve another slot before retrying.
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception unavailable) {
            // Do not log provider bodies, user data or credentials.
        } finally {
            transport.permits.release();
        }
        metrics.counter("krikbuzz.ai.unavailable","client",client.name()).increment();
        return Optional.empty();
    }

    private void cooldown(Client client, String value) {
        long delay;
        try {
            delay = Long.parseLong(value);
        } catch (NumberFormatException malformed) {
            try {
                delay = Duration.between(Instant.now(), ZonedDateTime.parse(value,
                        DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).toSeconds()+1;
            } catch (DateTimeException missing) {
                delay = ThreadLocalRandom.current().nextLong(10, 31);
            }
        }
        db.update("""
                UPDATE ai_clients SET blocked_until=GREATEST(COALESCE(blocked_until,UTC_TIMESTAMP(6)),
                    TIMESTAMPADD(SECOND,?,UTC_TIMESTAMP(6))) WHERE client=?
                """, Math.max(1,delay), client.name());
    }

    private boolean reserve(Client client, Transport config, boolean summary) {
        return Boolean.TRUE.equals(tx.execute(state -> {
            String name = client.name();
            boolean available = Boolean.TRUE.equals(db.queryForObject("""
                    SELECT blocked_until IS NULL OR blocked_until <= UTC_TIMESTAMP(6)
                    FROM ai_clients WHERE client=? FOR UPDATE
                    """, Boolean.class, name));
            if (!available) return false;
            var date = db.queryForObject("SELECT UTC_DATE()", LocalDate.class);
            db.update("INSERT IGNORE INTO ai_usage(client,utc_day) VALUES (?,?)", name, date);
            return db.update("""
                    UPDATE ai_usage SET attempts=attempts+1, non_summary_attempts=non_summary_attempts+?
                    WHERE client=? AND utc_day=? AND
                      (? OR (attempts < ? AND (? OR non_summary_attempts < ?)))
                    """, summary ? 0 : 1, name, date, config.unlimited, config.limit,
                    summary, config.limit - config.reserve) == 1;
        }));
    }

    private static final class Transport {
        final String key, model;
        final int limit, reserve, retries;
        final boolean unlimited;
        final Duration timeout;
        final HttpClient http;
        final Semaphore permits = new Semaphore(4);

        Transport(Environment env, Client client, Function<Duration,HttpClient> factory) {
            String prefix = "GROQ_" + client + "_";
            key = env.getProperty(prefix + "API_KEY", "").strip();
            model = env.getProperty(prefix + "MODEL", "openai/gpt-oss-20b").strip();
            limit = env.getProperty(prefix + "DAILY_REQUESTS", Integer.class, 0);
            // Explicit client caps (including zero) always override the local opt-in.
            unlimited = env.getProperty("AI_UNLIMITED_REQUESTS", Boolean.class, false)
                    && !env.containsProperty(prefix + "DAILY_REQUESTS");
            reserve = client == Client.COMMENTARY
                    ? env.getProperty(prefix + "SUMMARY_RESERVE", Integer.class, 0) : 0;
            timeout = Duration.ofMillis(env.getProperty(prefix + "TIMEOUT_MS", Integer.class, 1800));
            retries = env.getProperty(prefix + "MAX_RETRIES", Integer.class, client == Client.COMMENTARY ? 1 : 0);
            if (reserve < 0 || limit < reserve || retries < 0 || retries > 3 || timeout.toMillis() < 1
                    || timeout.toMillis() > 5000) throw new IllegalArgumentException("Invalid " + client + " limits");
            http = factory.apply(timeout);
        }

        boolean configured() { return (unlimited || limit > 0) && !key.isBlank() && !model.isBlank(); }

        HttpResponse<String> post(String body) throws IOException, InterruptedException {
            var request = HttpRequest.newBuilder(URI.create("https://api.groq.com/openai/v1/chat/completions"))
                    .timeout(timeout).header("Authorization","Bearer " + key)
                    .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}
