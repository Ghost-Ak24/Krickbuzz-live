package in.krikbuzz.live.push;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.shared.CurrentUser;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import nl.martijndwars.webpush.Utils;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"app.simulation.enabled=false", "app.jobs.enabled=false", "app.ai.mode=MOCK",
        "ADMIN_EMAIL=", "ADMIN_PASSWORD=", "PUSH_STORAGE_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("local")
@EnabledIfSystemProperty(named="infra",matches="true")
@Transactional
class PushHttpTest {
    @Autowired MockMvc http;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper mapper;
    @MockitoBean PushGateway gateway;
    @MockitoBean CurrentUser user;

    @Test
    @WithMockUser(roles="FAN")
    void createAndDeleteOwnSubscriptionWithoutNetwork() throws Exception {
        String email = UUID.randomUUID()+"@example.org";
        db.update("INSERT INTO users(email,password_hash,name) VALUES (?, 'fixture','Fan')",email);
        long id = db.queryForObject("SELECT id FROM users WHERE email=?",Long.class,email);
        when(user.require()).thenReturn(new CurrentUser.Principal(id,"Fan",CurrentUser.Role.FAN));
        when(gateway.publicKey()).thenReturn("fixture");
        String path = "/api/matches/demo/push";
        http.perform(get(path+"/key")).andExpect(status().isOk()).andExpect(jsonPath("$.publicKey").value("fixture"));
        Security.addProvider(new BouncyCastleProvider());
        var generator = KeyPairGenerator.getInstance("ECDH", "BC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        var encoder = Base64.getUrlEncoder().withoutPadding();
        var keys = Map.of("auth",encoder.encodeToString(new byte[16]),"p256dh",
                encoder.encodeToString(Utils.encode((ECPublicKey)generator.generateKeyPair().getPublic())));
        var data = mapper.writeValueAsString(Map.of("keys",keys,"endpoint","https://web.push.apple.com/"+UUID.randomUUID()));
        http.perform(post(path).contentType("application/json").content(data.replace("web.push.apple.com","localhost")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.requestId").isNotEmpty());
        var result = http.perform(post(path).contentType("application/json").content(data))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber()).andReturn();
        long sub = mapper.readTree(result.getResponse().getContentAsString()).get("id").longValue();
        http.perform(delete(path+"/"+sub)).andExpect(status().isNoContent()).andExpect(content().string(""));
        http.perform(delete(path+"/"+sub)).andExpect(status().isNotFound());
        verify(gateway,never()).send(any(),any(),any(),any());
    }

    @Test
    void readinessReportsAllComponentsOnlyOnLoopback() throws Exception {
        db.update("UPDATE matches SET last_seq=1,next_due_at=UTC_TIMESTAMP(6)+INTERVAL 10 SECOND WHERE id='demo'");
        http.perform(get("/api/ready")).andExpect(status().isOk())
                .andExpect(jsonPath("$.database").value(true)).andExpect(jsonPath("$.redis").value(true))
                .andExpect(jsonPath("$.simulator").value(true));
        db.update("UPDATE matches SET next_due_at=UTC_TIMESTAMP(6)-INTERVAL 10 SECOND WHERE id='demo'");
        http.perform(get("/api/ready")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.simulator").value(false));
        http.perform(get("/api/ready").with(req->{req.setRemoteAddr("192.0.2.10");return req;}))
                .andExpect(status().isUnauthorized());
    }
}
