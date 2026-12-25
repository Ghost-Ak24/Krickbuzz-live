package in.krikbuzz.live.match;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.shared.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.http.*;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static in.krikbuzz.live.shared.LiveEvent.Outcome.*;

// Explicitly opt in only on a fresh disposable database. At most four provider calls.
@EnabledIfSystemProperty(named="groqSmoke",matches="true")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "app.simulation.enabled=false","app.jobs.enabled=false","app.ai.mode=HYBRID",
        "GROQ_COMMENTARY_MAX_RETRIES=0","GROQ_QA_MAX_RETRIES=0","GROQ_MODERATION_MAX_RETRIES=0"})
@ActiveProfiles("local")
class GroqSmokeTest {
    @MockitoBean OutcomeSource outcomes;
    @Autowired TickService ticks;
    @Autowired JdbcTemplate db;
    @Autowired ScorecardQuery scores;
    @Autowired MatchAudience audience;
    @Autowired List<JobHandler> handlers;
    @Autowired TransactionTemplate tx;
    @Autowired ObjectMapper json;
    @LocalServerPort int port;
    private final HttpClient client=HttpClient.newHttpClient();
    private String token;

    private HttpResponse<String> post(String path,String body) throws Exception {
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/"+path))
                .header("Content-Type","application/json");
        if(token!=null) builder.header("Authorization","Bearer "+token);
        return client.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }

    private void deliver(){
        db.update("UPDATE matches SET next_due_at=UTC_TIMESTAMP(6) WHERE id='demo'");
        assertThat(ticks.advance("demo").advanced()).isTrue();
    }

    private void job(JobQueue.Kind kind,long seq){
        var handler=handlers.stream().filter(h->h.kind()==kind).findFirst().orElseThrow();
        var finish=handler.prepare(new JobHandler.Claim(1,new JobQueue.Key("demo",seq,kind),1,UUID.randomUUID(),Instant.MAX));
        tx.executeWithoutResult(s->finish.persist());
    }

    @Test void check() throws Exception {
        assertThat(db.queryForObject("SELECT DATABASE()",String.class)).isEqualTo("ask_fixture");
        assertThat(scores.current("demo").orElseThrow().asOfSeq()).isZero();
        var registration=post("auth/signup",json.writeValueAsString(Map.of("email","test@example.org","name","Fan",
                "password",UUID.randomUUID().toString())));
        assertThat(registration.statusCode()).isEqualTo(201);
        token=json.readTree(registration.body()).path("token").asText();
        when(outcomes.next()).thenReturn(FOUR, DOT, DOT, DOT, DOT, DOT, WICKET);
        for(int i=0;i<6;i++) deliver();
        assertThat(scores.current("demo").orElseThrow().eligible().over()).isEqualTo(2);
        assertThat(db.queryForObject("SELECT TIMESTAMPDIFF(SECOND,UTC_TIMESTAMP(),next_due_at) FROM matches WHERE id='demo'",Integer.class)).isBetween(5,8);
        String base="matches/demo/";
        String pick="{\"innings\":1,\"over\":2,\"bucket\":\"6-10\"}";
        assertThat(post(base+"predictions",pick.replace(":2",":3")).statusCode()).isEqualTo(409);
        assertThat(post(base+"predictions",pick).statusCode()).isEqualTo(201);
        var ready = new java.util.concurrent.CountDownLatch(1);
        var ws=client.newWebSocketBuilder().header("Origin","http://localhost:5173")
                .buildAsync(URI.create("ws://127.0.0.1:"+port+"/ws?matchId=demo&since=6"),new WebSocket.Listener(){
                    public java.util.concurrent.CompletionStage<?> onText(WebSocket socket,CharSequence data,boolean last){
                        if(data.toString().contains("\"ready\"")) ready.countDown();
                        socket.request(1);
                        return null;
                    }
                }).join();
        HttpResponse<String> chat,ask;
        try {
            assertThat(ready.await(5,java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThat(audience.watching("demo")).isTrue();
            chat=post(base+"chat","{\"text\":\"Great shot by Rohit!\"}");
            ask=post(base+"ask","{\"question\":\"Compare Rohit Sharma and Gill with the bat\"}");
            job(JobQueue.Kind.COMMENTARY,1);
            for(int i=0;i<10;i++) deliver();
            job(JobQueue.Kind.SUMMARY,16);
        } finally { ws.abort(); }
        var source=db.queryForObject("SELECT source FROM commentary WHERE seq=1",String.class);
        var summary=db.queryForObject("SELECT source FROM summaries WHERE innings_no=1",String.class);
        System.out.println("Smoke results chat="+chat.statusCode()+" ask="+ask.statusCode()+" commentary="+source+" summary="+summary);
        assertThat(scores.current("demo").orElseThrow().innings().getFirst().highlights()).hasSize(3);
        assertThat(chat.statusCode()).isEqualTo(201);
        assertThat(ask.statusCode()).isEqualTo(200);
        assertThat(json.readTree(ask.body()).path("answer").asText()).contains("Rohit","Gill");
        assertThat(source).isEqualTo("AI");
        assertThat(summary).isEqualTo("AI");
    }
}
