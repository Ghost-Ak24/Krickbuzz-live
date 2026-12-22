package in.krikbuzz.live.identity;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"app.simulation.enabled=false", "app.jobs.enabled=false", "app.ai.mode=MOCK", "ADMIN_EMAIL=", "ADMIN_PASSWORD="})
@ActiveProfiles("local")
@AutoConfigureMockMvc(printOnlyOnFailure = false, print = org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
@Transactional
@EnabledIfSystemProperty(named = "infra", matches = "true")
class IdentityIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate sql;
    @Autowired EntityManager entityManager;
    @Autowired AccountRepository accounts;

    @Test
    void fanOnlySignupAndAccountReload() throws Exception {
        String email = UUID.randomUUID() + "@example.org";
        String credentials = "{\"email\":\" " + email.toUpperCase(java.util.Locale.ROOT)
                + " \",\"password\":\"example-password\"";
        String signup = credentials + ",\"name\":\"Asha\"";
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(signup + ",\"role\":\"ADMIN\"}")).andExpect(status().isBadRequest());
        var result = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(signup + "}")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("FAN"))
                .andExpect(jsonPath("$.user.email").doesNotExist()).andReturn();
        String bearer = "Bearer " + mapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
        assertThat(accounts.findByEmail(email).orElseThrow().passwordHash()).startsWith("$2a$12$");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credentials + "}")).andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credentials.replace("example-password", "incorrect-password") + "}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/matches/demo/simulate").header("Authorization", bearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/matches/demo/predictions/me").header("Authorization", bearer))
                .andExpect(status().isOk());
        sql.update("UPDATE users SET enabled=0 WHERE email=?", email);
        entityManager.clear();
        mvc.perform(get("/api/matches/demo/predictions/me").header("Authorization", bearer))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void bootstrapCreatesAdminOnceAndRejectsFanCollision() {
        String email = UUID.randomUUID() + "@example.org";
        var admin = new AccountService(accounts, email, "bootstrap-fixture");
        admin.run(null);
        admin.run(null);
        assertThat(accounts.findByEmail(email).orElseThrow().principal().role().name()).isEqualTo("ADMIN");
        sql.update("UPDATE users SET role='FAN' WHERE email=?", email);
        entityManager.clear();
        assertThatIllegalStateException().isThrownBy(() -> admin.run(null));
        assertThat(accounts.findByEmail(email).orElseThrow().principal().role().name()).isEqualTo("FAN");
    }
}
