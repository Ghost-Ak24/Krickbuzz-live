package in.krikbuzz.live.push;

import in.krikbuzz.live.shared.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import nl.martijndwars.webpush.Utils;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("!test")
@RequestMapping("/api/matches/{match}/push")
class PushController {
    private final JdbcTemplate db;
    private final PushGateway gateway;
    private final SubscriptionSecrets secrets;
    private final CurrentUser user;

    PushController(JdbcTemplate db, PushGateway gateway, SubscriptionSecrets secrets, CurrentUser user) {
        this.db = db;
        this.gateway = gateway;
        this.secrets = secrets;
        this.user = user;
    }

    record Keys(@NotBlank @Size(max=160) String p256dh, @NotBlank @Size(max=32) String auth) {}
    record Subscription(@NotBlank @Size(max=4096) String endpoint, @Valid @NotNull Keys keys) {}

    @GetMapping("/key")
    Map<String,String> key(@PathVariable String match) {
        if (!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM matches WHERE id=?)",
                Boolean.class, match))) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (!secrets.enabled() || gateway.publicKey() == null)
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        return Map.of("publicKey", gateway.publicKey());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String,Long> subscribe(@PathVariable String match, @Valid @RequestBody Subscription request)
            throws GeneralSecurityException {
        long owner = user.require().id();
        key(match);
        try {
            WebPushGateway.destination(request.endpoint());
            var decoder = Base64.getUrlDecoder();
            var point = decoder.decode(request.keys().p256dh());
            if (point.length != 65 || point[0] != 4 || decoder.decode(request.keys().auth()).length != 16)
                throw new IllegalArgumentException();
            Utils.loadPublicKey(point);
        } catch (GeneralSecurityException | IllegalArgumentException invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(request.endpoint().getBytes(StandardCharsets.UTF_8));
        db.update("""
                INSERT INTO push_subscriptions(user_id,match_id,endpoint,endpoint_digest,p256dh,auth_secret)
                VALUES(?,?,?,?,?,?) AS incoming ON DUPLICATE KEY UPDATE
                p256dh=IF(push_subscriptions.user_id=incoming.user_id,incoming.p256dh,push_subscriptions.p256dh),
                auth_secret=IF(push_subscriptions.user_id=incoming.user_id,incoming.auth_secret,push_subscriptions.auth_secret)
                """, owner, match, secrets.seal(request.endpoint(), digest), digest, request.keys().p256dh(),
                secrets.seal(request.keys().auth(), digest));
        var id = db.queryForList("""
                SELECT id FROM push_subscriptions WHERE match_id=? AND endpoint_digest=? AND user_id=?
                """, Long.class, match, digest, owner);
        if (id.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT);
        return Map.of("id", id.getFirst());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String match, @PathVariable long id) {
        if (db.update("DELETE FROM push_subscriptions WHERE match_id=? AND id=? AND user_id=?",
                match, id, user.require().id()) == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
