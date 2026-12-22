package in.krikbuzz.live.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.shared.CurrentUser;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"app.ai.mode=MOCK","app.jobs.enabled=false","app.simulation.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
@EnabledIfSystemProperty(named="infra",matches="true")
@Transactional
class FanApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    private static final String CHAT = "/api/matches/fan-fixture/chat";
    private static final String ASK = "/api/matches/fan-fixture/ask";
    private RequestPostProcessor fan;

    @BeforeEach
    void isolatedFixture() {
        db.update("INSERT INTO users(email,password_hash,name) VALUES (?, 'fixture','Fan')",UUID.randomUUID()+"@example.org");
        var userId = db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        var principal = new CurrentUser.Principal(userId,"Fan", CurrentUser.Role.FAN);
        fan = authentication(new UsernamePasswordAuthenticationToken(principal,null,List.of(new SimpleGrantedAuthority("ROLE_FAN"))));
        db.update("INSERT INTO matches(id,cycle_no,active_innings,next_due_at) VALUES ('fan-fixture',1,1,UTC_TIMESTAMP())");
        db.update("INSERT INTO cycles(match_id,cycle_no,first_team_id,second_team_id,started_at) VALUES ('fan-fixture',1,1,2,UTC_TIMESTAMP())");
        db.update("""
                INSERT INTO innings(match_id,cycle_no,innings_no,batting_team_id,bowling_team_id,started_at)
                VALUES ('fan-fixture',1,1,1,2,UTC_TIMESTAMP())
                """);
    }

    @Test
    void acceptedMessagePublishedOnceAndRejectedMessagesAbsent() throws Exception {
        mvc.perform(post(CHAT).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(post(CHAT).with(fan).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"  \"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));
        var first = mvc.perform(post(CHAT).with(fan).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\" Great shot \"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Fan"))
                .andExpect(jsonPath("$.matchId").value("fan-fixture")).andExpect(jsonPath("$.userId").isNumber())
                .andExpect(jsonPath("$.text").value("Great shot")).andExpect(jsonPath("$.createdAt").isString())
                .andReturn().getResponse().getContentAsString();
        for (int i=0; i<4; i++) {
            mvc.perform(post(CHAT).with(fan).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Idiot!\"}"))
                    .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.error.code").value("ABUSIVE_CONTENT"));
        }
        mvc.perform(post(CHAT).with(fan).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Good!\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
        var persisted = db.queryForObject("SELECT payload FROM events WHERE match_id='fan-fixture' AND kind='chat'",String.class);
        assertThat(json.readTree(persisted).path("message")).isEqualTo(json.readTree(first));
        mvc.perform(get(CHAT)).andExpect(status().isOk()).andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].text").value("Great shot"));
        mvc.perform(get(CHAT).param("before",json.readTree(first).path("id").asText())).andExpect(jsonPath("$.messages").isEmpty());
        mvc.perform(get(CHAT).param("before","0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/matches/absent/chat")).andExpect(status().isNotFound());
    }

    @Test
    void askReturnsVerifiedSnapshotAndRefusesZeroDenominator() throws Exception {
        mvc.perform(post(ASK).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(post(ASK).with(fan).contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"Score?\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.answer").value("India are 0/0 in 0.0 overs."))
                .andExpect(jsonPath("$.asOfSeq").value(0));
        mvc.perform(post(ASK).with(fan).contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"Run rate?\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.answer").value("I can only answer questions supported by the current match scorecard."));
        mvc.perform(post(ASK).with(fan).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/matches/absent/ask").with(fan).contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"Score?\"}")).andExpect(status().isNotFound());
    }
}
