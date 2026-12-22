package in.krikbuzz.live.push;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.shared.JobHandler;
import in.krikbuzz.live.shared.JobQueue;
import in.krikbuzz.live.shared.ScorecardQuery;
import java.util.ArrayList;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
class WicketHandler implements JobHandler {
    private final ScorecardQuery scores;
    private final JdbcTemplate db;
    private final SubscriptionSecrets secrets;
    private final PushGateway gateway;
    private final ObjectMapper mapper;

    WicketHandler(ScorecardQuery scores, JdbcTemplate db, SubscriptionSecrets secrets,
                  PushGateway gateway, ObjectMapper mapper) {
        this.scores = scores;
        this.db = db;
        this.secrets = secrets;
        this.gateway = gateway;
        this.mapper = mapper;
    }

    @Override
    public JobQueue.Kind kind() { return JobQueue.Kind.PUSH; }

    private record Destination(long id, byte[] digest, String endpoint, String key, String auth) {}

    @Override
    public Completion prepare(Claim claim) {
        if (gateway.publicKey() == null || !secrets.enabled()) return () -> {};
        var key = claim.key();
        var ball = scores.ball(key.matchId(), key.seq()).orElseThrow();
        if (!ball.wicket()) return () -> {};
        byte[] payload;
        try {
            payload = mapper.writeValueAsBytes(Map.of("type", "wicket", "matchId", key.matchId(),
                    "seq", key.seq(), "tag", key.matchId() + "-" + key.seq(),
                    "title", "Wicket!", "body", ball.runsAfter() + "/" + ball.wicketsAfter()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Invalid push payload");
        }
        var expired = new ArrayList<Long>();
        long cursor = 0;
        while (true) {
            var batch = db.query("""
                    SELECT id,endpoint_digest,endpoint,p256dh,auth_secret FROM push_subscriptions
                    WHERE match_id=? AND id>? ORDER BY id LIMIT 64
                    """, (rs, n) -> new Destination(rs.getLong(1), rs.getBytes(2), rs.getString(3),
                    rs.getString(4), rs.getString(5)), key.matchId(), cursor);
            if (batch.isEmpty()) break;
            for (var sub : batch) {
                cursor = sub.id;
                int status = gateway.send(secrets.open(sub.endpoint, sub.digest), sub.key,
                        secrets.open(sub.auth, sub.digest), payload);
                if (status == 404 || status == 410) expired.add(sub.id);
                else if (status == 429 || status >= 500) throw new IllegalStateException("Push unavailable");
            }
        }
        return () -> expired.forEach(id -> db.update("DELETE FROM push_subscriptions WHERE id=?", id));
    }
}
