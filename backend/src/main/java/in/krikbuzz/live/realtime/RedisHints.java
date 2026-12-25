package in.krikbuzz.live.realtime;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.transaction.event.TransactionalEventListener;

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class RedisHints {
    private static final Logger log = LoggerFactory.getLogger(RedisHints.class);
    private final ThreadPoolExecutor outbound = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(64), new ThreadPoolExecutor.DiscardPolicy());
    private final StringRedisTemplate redis;
    private final LiveSockets sockets;

    RedisHints(StringRedisTemplate redis, LiveSockets sockets) {
        this.redis = redis;
        this.sockets = sockets;
    }

    @Bean
    RedisMessageListenerContainer hints(RedisConnectionFactory connections, SocketAudience audience) {
        var listener = new RedisMessageListenerContainer();
        listener.setConnectionFactory(connections);
        // Callbacks only coalesce wakeups. Never create a new platform thread per Redis message.
        listener.setTaskExecutor(Runnable::run);
        listener.setSubscriptionExecutor(new org.springframework.core.task.SimpleAsyncTaskExecutor("redis-hints-"));
        listener.addMessageListener((message, pattern) -> sockets.wake(), new PatternTopic("krikbuzz.*"));
        audience.subscribe(listener);
        return listener;
    }

    @TransactionalEventListener
    public void afterCommit(JdbcEventWriter.Hint hint) {
        sockets.wake();
        outbound.execute(() -> {
            try {
                redis.convertAndSend("krikbuzz." + hint.matchId(), Long.toString(hint.eventId()));
            } catch (DataAccessException ex) {
                log.debug("Redis wakeup unavailable, using ledger poll");
            }
        });
    }

    @PreDestroy
    void stop() {
        outbound.shutdownNow();
    }
}
