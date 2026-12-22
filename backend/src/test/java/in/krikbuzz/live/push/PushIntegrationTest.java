package in.krikbuzz.live.push;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.shared.*;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.*;
import nl.martijndwars.webpush.Utils;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {"app.ai.mode=MOCK", "app.simulation.enabled=false", "app.jobs.enabled=false"})
@ActiveProfiles("local")
@EnabledIfSystemProperty(named = "infra", matches = "true")
@Transactional
class PushIntegrationTest {
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper mapper;

    @Test
    void ownershipWicketTagAndExpiredEndpointCleanup() throws Exception {
        String match = UUID.randomUUID().toString().substring(0, 12);
        db.update("INSERT INTO matches(id,cycle_no,active_innings,next_due_at) VALUES (?,1,1,NOW())", match);
        db.update("INSERT INTO users(email,password_hash,name) VALUES (?, 'fixture','Test')", match+"@example.org");
        long owner = db.queryForObject("SELECT id FROM users WHERE email=?", Long.class, match+"@example.org");
        var user = mock(CurrentUser.class);
        when(user.require()).thenReturn(new CurrentUser.Principal(owner, "Test", CurrentUser.Role.FAN));
        var keys = new SubscriptionSecrets(Base64.getEncoder().encodeToString(new byte[32]));
        var gateway = mock(PushGateway.class);
        when(gateway.publicKey()).thenReturn("public");
        var controller = new PushController(db, gateway, keys, user);

        Security.addProvider(new BouncyCastleProvider());
        var generator = KeyPairGenerator.getInstance("ECDH", "BC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        var encoder = Base64.getUrlEncoder().withoutPadding();
        String point = encoder.encodeToString(Utils.encode((ECPublicKey) generator.generateKeyPair().getPublic()));
        String auth = encoder.encodeToString(new byte[16]);
        String endpoint = "https://web.push.apple.com/fixture";
        var request = new PushController.Subscription(endpoint, new PushController.Keys(point, auth));
        long id = controller.subscribe(match, request).get("id");
        assertThat(controller.subscribe(match, request).get("id")).isEqualTo(id);
        assertThat(db.queryForObject("SELECT endpoint FROM push_subscriptions WHERE id=?", String.class, id))
                .isNotEqualTo(endpoint);
        when(user.require()).thenReturn(new CurrentUser.Principal(owner+1, "Other", CurrentUser.Role.FAN));
        assertThatThrownBy(() -> controller.delete(match,id)).isInstanceOf(ResponseStatusException.class);

        var scores = mock(ScorecardQuery.class);
        var claim = new JobHandler.Claim(1, new JobQueue.Key(match, 2, JobQueue.Kind.PUSH),
                1, UUID.randomUUID(), Instant.now().plusSeconds(60));
        var handler = new WicketHandler(scores,db,keys,gateway,mapper);
        var ball = mock(LiveEvent.Ball.class);
        when(scores.ball(match,2)).thenReturn(Optional.of(ball));
        handler.prepare(claim).persist();
        verify(gateway, never()).send(any(),any(),any(),any());
        when(ball.wicket()).thenReturn(true);
        when(gateway.send(eq(endpoint),eq(point),eq(auth),any())).thenAnswer(call -> {
            byte[] payload = call.getArgument(3);
            assertThat(mapper.readTree(payload).get("tag").asText()).isEqualTo(match + "-2");
            return 410;
        });
        handler.prepare(claim).persist();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM push_subscriptions WHERE id=?",Integer.class,id)).isZero();
    }
}
