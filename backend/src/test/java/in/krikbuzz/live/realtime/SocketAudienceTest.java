package in.krikbuzz.live.realtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@SpringBootTest(properties={"app.ai.mode=MOCK","app.jobs.enabled=false","app.simulation.enabled=false"})
@ActiveProfiles("local")
@EnabledIfSystemProperty(named="infra",matches="true")
class SocketAudienceTest {
    @Autowired SocketAudience worker;
    @Autowired StringRedisTemplate redis;

    @Test
    void remoteViewerIsMatchSpecificAndNeverCachedAfterDisconnect() {
        var sockets = mock(LiveSockets.class);
        var peer = new SocketAudience(sockets,redis);
        var hints = new RedisHints(redis,sockets);
        var listener = hints.hints(redis.getConnectionFactory(),peer);
        listener.afterPropertiesSet();
        listener.start();
        try {
            assertThat(worker.watching("demo")).isFalse();
            when(sockets.watching("demo")).thenReturn(true);
            assertThat(peer.watching("demo")).isTrue();
            assertThat(worker.watching("other")).isFalse();
            assertThat(worker.watching("demo")).isTrue();
            when(sockets.watching("demo")).thenReturn(false);
            assertThat(worker.watching("demo")).isFalse();
        } finally {
            listener.stop();
            peer.stop();
            hints.stop();
        }
    }
}
