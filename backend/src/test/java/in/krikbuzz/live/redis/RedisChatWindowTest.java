package in.krikbuzz.live.redis;

import in.krikbuzz.live.shared.ChatWindow;
import java.util.ArrayList;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"app.ai.mode=MOCK", "app.simulation.enabled=false", "app.jobs.enabled=false"})
@ActiveProfiles("local")
@EnabledIfSystemProperty(named = "infra", matches = "true")
class RedisChatWindowTest {
    @Test
    void simultaneousRequestsShareExactlyFiveSlots(@Autowired StringRedisTemplate redis) throws Exception {
        long user = ThreadLocalRandom.current().nextLong(Long.MIN_VALUE, -1);
        var first = new RedisChatWindow(redis);
        var second = new RedisChatWindow(redis);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var attempts = new ArrayList<Future<ChatWindow.Decision>>();
            for (int i = 0; i < 20; i++) {
                var adapter = i % 2 == 0 ? first : second;
                attempts.add(pool.submit(() -> adapter.acquire(user)));
            }
            int accepted = 0;
            for (var request : attempts) {
                var decision = request.get(5, TimeUnit.SECONDS);
                if (decision.allowed()) accepted++;
                else assertThat(decision.retryAfter().toMillis()).isBetween(1L, 10000L);
            }
            assertThat(accepted).isEqualTo(5);
            assertThat(first.acquire(user + 1).allowed()).isTrue();
        }
    }
}
