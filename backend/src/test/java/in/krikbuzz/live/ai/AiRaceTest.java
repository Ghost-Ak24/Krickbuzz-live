package in.krikbuzz.live.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.ai.catalog.CommentaryCatalog;
import in.krikbuzz.live.shared.*;
import in.krikbuzz.live.shared.LiveEvent.*;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfSystemProperty(named="aiRace", matches="true")
class AiRaceTest {
    private static JdbcTemplate db;
    private static TransactionTemplate tx;

    @BeforeAll
    static void disposableDatabaseOnly() {
        var data = new DriverManagerDataSource(
                "jdbc:mysql://127.0.0.1:13319/migration_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true",
                "migration_test", Objects.requireNonNull(System.getenv("AI_TEST_PASSWORD")));
        db = new JdbcTemplate(data);
        tx = new TransactionTemplate(new DataSourceTransactionManager(data));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()",
                Integer.class)).isZero();
        Flyway.configure().dataSource(data).load().migrate();
    }

    @Test
    void expiredLeaseAndBlockedWorkersRecoverExactlyOnce() throws Exception {
        new CommentaryCatalog(db).run(null);
        var scores = mock(ScorecardQuery.class);
        for (int i=1;i<=12;i++) {
            db.update("""
                    INSERT INTO balls(match_id,seq,cycle_no,innings_no,over_no,attempt,striker_id,non_striker_id,
                    bowler_id,outcome,bat_runs,extra_runs,legal,wicket,runs_after,wickets_after,legal_after,occurred_at)
                    VALUES ('demo',?,1,1,1,?,1,2,18,'WIDE',0,1,false,false,?,0,0,UTC_TIMESTAMP())
                    """,i,i,i);
            when(scores.ball("demo",i)).thenReturn(Optional.of(new Ball("demo",i,1,1,1,i,Outcome.WIDE,
                    false,false,0,1,1,2,18,i,0,0,null,false,false,Instant.EPOCH)));
        }
        var model = mock(AiGateway.class);
        when(model.mode()).thenReturn(AiGateway.Mode.HYBRID);
        var committed = new CopyOnWriteArrayList<LiveEvent>();
        var slow = new CountDownLatch(4);
        var resume = new CountDownLatch(1);
        var handler = new CommentaryHandler(scores, e -> { committed.add(e); return committed.size(); },
                model,db,Set.of(Outcome.WICKET),5,id -> true);
        var delayed = new JobHandler() {
            public JobQueue.Kind kind() { return JobQueue.Kind.COMMENTARY; }
            public Completion prepare(Claim claim) {
                var finish = handler.prepare(claim);
                if (claim.attempt()==1 && claim.key().seq()<=4) {
                    slow.countDown();
                    try { if (!resume.await(30,TimeUnit.SECONDS)) throw new IllegalStateException("test timeout"); }
                    catch (InterruptedException ex) { throw new IllegalStateException(ex); }
                }
                return finish;
            }
        };
        var nodeA = new JobRunner(db,tx,List.of(delayed),1);
        var nodeB = new JobRunner(db,tx,List.of(handler),1);
        try {
            tx.executeWithoutResult(state -> {
                for (int i=1;i<=12;i++) {
                    var key = new JobQueue.Key("demo",i,JobQueue.Kind.COMMENTARY);
                    nodeA.enqueue(key);
                    nodeB.enqueue(key);
                }
            });
            ReflectionTestUtils.setField(nodeA,"enabled",true);
            for (int i=0;i<100 && slow.getCount()>0;i++) {
                nodeA.dispatch();
                Thread.sleep(40);
            }
            assertThat(slow.getCount()).isZero();
            assertThat(count("jobs WHERE status='READY'")).isEqualTo(8);
            assertThat(count("jobs WHERE status='RUNNING'")).isEqualTo(4);
            db.update("UPDATE jobs SET lease_until=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE seq=1");
            // Node B reclaims seq 1 and completes later balls before the original lease holders wake.
            ReflectionTestUtils.invokeMethod(nodeB,"drain",JobQueue.Kind.COMMENTARY);
            ReflectionTestUtils.invokeMethod(nodeB,"drain",JobQueue.Kind.COMMENTARY);
            assertThat(count("jobs WHERE status='DONE'")).isEqualTo(9);
            resume.countDown();
            for (int i=0;i<100 && count("jobs WHERE status='DONE'")<12;i++) Thread.sleep(30);
        } finally {
            resume.countDown();
            nodeA.shutdown();
            nodeB.shutdown();
        }
        assertThat(count("jobs WHERE status='DONE'")).isEqualTo(12);
        assertThat(count("jobs WHERE seq=1 AND attempts=2")).isOne();
        assertThat(committed).hasSize(12).extracting(e -> ((Commentary)e).seq()).doesNotHaveDuplicates();
        assertThat(count("commentary WHERE source='HYBRID' AND line LIKE '%Rohit%' AND line LIKE '%Wade%'")).isEqualTo(12);
        var ids = db.queryForList("SELECT template_id FROM commentary ORDER BY created_at,seq",Long.class);
        for (int i=1;i<ids.size();i++) assertThat(ids.subList(Math.max(0,i-5),i)).doesNotContain(ids.get(i));
        verify(model,never()).request(any(),any(),any(),anyBoolean());
    }

    int count(String from) {
        return db.queryForObject("SELECT COUNT(*) FROM "+from,Integer.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void concurrentLastSlotYesterdayUsageTimeoutAndIndependentClients() throws Exception {
        db.update("INSERT INTO ai_usage VALUES ('QA',UTC_DATE()-INTERVAL 1 DAY,99,99)");
        var http = mock(HttpClient.class);
        HttpResponse<String> ok = mock(HttpResponse.class);
        when(ok.statusCode()).thenReturn(200);
        when(ok.body()).thenReturn("{\"choices\":[{\"message\":{\"content\":\"SCORE\"}}]}");
        when(http.send(any(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(ok).thenThrow(new HttpTimeoutException("fixture"));
        var env = new MockEnvironment().withProperty("app.ai.mode","HYBRID")
                .withProperty("AI_EXTERNAL_ENABLED","true");
        for (var client : AiGateway.Client.values()) {
            env.setProperty("GROQ_"+client+"_MODEL",client.name()+"-model");
            env.setProperty("GROQ_"+client+"_API_KEY",client.name()+"-fixture");
            env.setProperty("GROQ_"+client+"_DAILY_REQUESTS",
                    switch (client) {case QA -> "1"; case COMMENTARY -> "4"; case MODERATION -> "0";});
        }
        var first = new GroqGateway(env,db,tx,new ObjectMapper(),new SimpleMeterRegistry(),d -> http);
        var second = new GroqGateway(env,db,tx,new ObjectMapper(),new SimpleMeterRegistry(),d -> http);
        var go = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var requests = List.of(first,second).stream().map(client -> pool.submit(() -> {
                go.await();
                return client.request(AiGateway.Client.QA,"fixture",Map.of(),false);
            })).toList();
            go.countDown();
            assertThat(List.of(requests.get(0).get(10,TimeUnit.SECONDS),requests.get(1).get(10,TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(Optional.of("SCORE"),Optional.empty());
        }
        assertThat(first.request(AiGateway.Client.MODERATION,"fixture",Map.of(),false)).isEmpty();
        assertThat(first.request(AiGateway.Client.COMMENTARY,"fixture",Map.of(),false)).isEmpty();
        assertThat(count("ai_usage WHERE client='QA' AND utc_day=UTC_DATE() AND attempts=1")).isOne();
        assertThat(count("ai_usage WHERE client='COMMENTARY' AND attempts=2")).isOne();
        assertThat(count("ai_usage WHERE client='MODERATION'")).isZero();
        verify(http,times(3)).send(any(),any());
    }
}
