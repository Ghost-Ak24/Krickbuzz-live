package in.krikbuzz.live.realtime;

import in.krikbuzz.live.shared.MatchAudience;
import jakarta.annotation.PreDestroy;
import java.util.UUID;
import java.util.concurrent.*;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;

/** Ask peers for fresh evidence instead of keeping viewer counts that can survive a crashed JVM. */
@Component
@Profile("!test")
class SocketAudience implements MatchAudience {
    private static final String QUERY = "krikbuzz:audience:query";
    private static final String REPLY = "krikbuzz:audience:reply";
    private final LiveSockets sockets;
    private final StringRedisTemplate redis;
    private final ConcurrentMap<String,CountDownLatch> pending = new ConcurrentHashMap<>();
    // Never block the Redis listener or match dispatcher on network I/O.
    private final ThreadPoolExecutor sends = new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(32), new ThreadPoolExecutor.DiscardPolicy());

    SocketAudience(LiveSockets sockets, StringRedisTemplate redis) {
        this.sockets = sockets;
        this.redis = redis;
    }

    void subscribe(RedisMessageListenerContainer listener) {
        listener.addMessageListener((message, pattern) -> {
            String probe = redis.getStringSerializer().deserialize(message.getBody());
            int split = probe.indexOf(':');
            if (split < 1) return;
            String match = probe.substring(0,split);
            if (sockets.watching(match)) sends.execute(() -> {
                if (sockets.watching(match)) publish(REPLY,probe);
            });
        }, new ChannelTopic(QUERY));
        listener.addMessageListener((message, pattern) -> {
            var confirmation = pending.get(redis.getStringSerializer().deserialize(message.getBody()));
            if (confirmation != null) confirmation.countDown();
        }, new ChannelTopic(REPLY));
    }

    @Override
    public boolean watching(String matchId) {
        if (sockets.watching(matchId)) return true;
        String probe = matchId + ":" + UUID.randomUUID();
        var confirmation = new CountDownLatch(1);
        pending.put(probe,confirmation);
        try {
            sends.execute(() -> {
                if (pending.containsKey(probe)) publish(QUERY,probe);
            });
            return confirmation.await(150,TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            pending.remove(probe);
        }
    }

    private void publish(String channel, String probe) {
        try {
            redis.convertAndSend(channel,probe);
        } catch (DataAccessException unavailable) {
            // Without confirmation the caller uses local templates.
        }
    }

    @PreDestroy
    void stop() { sends.shutdownNow(); }
}
