package in.krikbuzz.live.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties={"app.ai.mode=MOCK","app.jobs.enabled=false","app.simulation.enabled=false"})
@ActiveProfiles("local")
@EnabledIfSystemProperty(named="infra",matches="true")
@Transactional
class AiBudgetTest {
    @Autowired JdbcTemplate db;
    @Autowired TransactionTemplate tx;
    @Autowired ObjectMapper mapper;

    @Test
    @SuppressWarnings("unchecked")
    void unlimitedOptInStillCountsRequestsAndHonoursProviderCooldown() throws Exception {
        var env = new MockEnvironment().withProperty("app.ai.mode","HYBRID")
                .withProperty("AI_EXTERNAL_ENABLED","true")
                .withProperty("AI_UNLIMITED_REQUESTS","true")
                .withProperty("GROQ_COMMENTARY_MODEL","fixture")
                .withProperty("GROQ_COMMENTARY_API_KEY","fixture");
        var http = mock(HttpClient.class);
        HttpResponse<String> ok = mock(HttpResponse.class);
        when(ok.statusCode()).thenReturn(200);
        when(ok.body()).thenReturn("{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}");
        HttpResponse<String> limited = mock(HttpResponse.class);
        when(limited.statusCode()).thenReturn(429);
        when(limited.headers()).thenReturn(HttpHeaders.of(Map.of("Retry-After",List.of("60")),(k,v)->true));
        when(http.send(any(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(ok,limited);
        var client = AiGateway.Client.COMMENTARY;
        var gateway = new GroqGateway(env,db,tx,mapper,new SimpleMeterRegistry(),d -> http);
        assertThat(gateway.request(client,"test",Map.of(),false)).contains("ok");
        assertThat(gateway.request(client,"test",Map.of(),false)).isEmpty();
        assertThat(gateway.request(client,"test",Map.of(),false)).isEmpty();
        verify(http,times(2)).send(any(),any());
        assertThat(db.queryForObject("SELECT attempts FROM ai_usage WHERE client='COMMENTARY' AND utc_day=UTC_DATE()",
                Integer.class)).isEqualTo(2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void twoClientsShareSlotsReserveSummaryAndRespectCooldownWithoutNetwork() throws Exception {
        // SQL changes are rolled back. Both gateways use the same mock HTTP transport.
        var http = mock(HttpClient.class);
        HttpResponse<String> ok = mock(HttpResponse.class);
        when(ok.statusCode()).thenReturn(200);
        when(ok.body()).thenReturn("""
                {"choices":[{"message":{"content":"TOTAL,BAT,LENGTH"}}]}
                """);
        HttpResponse<String> busy = mock(HttpResponse.class);
        when(busy.statusCode()).thenReturn(429);
        when(busy.headers()).thenReturn(HttpHeaders.of(Map.of("Retry-After",List.of("30")),(k,v)->true));
        when(http.send(any(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(ok,ok,busy);
        var env = new MockEnvironment().withProperty("app.ai.mode","HYBRID")
                .withProperty("AI_EXTERNAL_ENABLED","true");
        for (String client : List.of("COMMENTARY","QA")) {
            env.setProperty("GROQ_"+client+"_MODEL","fixture");
            env.setProperty("GROQ_"+client+"_API_KEY","fixture");
            env.setProperty("GROQ_"+client+"_DAILY_REQUESTS","2");
        }
        env.setProperty("GROQ_COMMENTARY_SUMMARY_RESERVE","1");
        var first = new GroqGateway(env,db,tx,mapper,new SimpleMeterRegistry(),d -> http);
        var second = new GroqGateway(env,db,tx,mapper,new SimpleMeterRegistry(),d -> http);
        var lines = AiGateway.Client.COMMENTARY;
        assertThat(first.request(lines,"fixture",Map.of(),false)).isPresent();
        assertThat(second.request(lines,"fixture",Map.of(),false)).isEmpty();
        assertThat(second.request(lines,"fixture",Map.of(),true)).isPresent();
        assertThat(first.request(lines,"fixture",Map.of(),true)).isEmpty();
        assertThat(first.request(AiGateway.Client.QA,"fixture",Map.of(),false)).isEmpty();
        assertThat(second.request(AiGateway.Client.QA,"fixture",Map.of(),false)).isEmpty();
        verify(http,times(3)).send(any(),any());
        assertThat(db.queryForObject("SELECT attempts FROM ai_usage WHERE client='QA' AND utc_day=UTC_DATE()",
                Integer.class)).isEqualTo(1);
    }
}
