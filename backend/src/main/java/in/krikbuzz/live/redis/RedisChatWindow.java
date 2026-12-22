package in.krikbuzz.live.redis;

import in.krikbuzz.live.shared.ChatWindow;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
public class RedisChatWindow implements ChatWindow {
    private static final DefaultRedisScript<Long> ACQUIRE = new DefaultRedisScript<>("""
            local t = redis.call('TIME')
            local now = t[1] * 1000 + math.floor(t[2] / 1000)
            local key = KEYS[1]
            redis.call('ZREMRANGEBYSCORE', key, '-inf', now - 10000)
            if redis.call('ZCARD', key) >= 5 then
                local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
                return tonumber(oldest[2]) + 10000 - now
            end
            redis.call('ZADD', key, now, ARGV[1])
            redis.call('PEXPIRE', key, 10000)
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    public RedisChatWindow(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Decision acquire(long userId) {
        var delay = redis.execute(ACQUIRE, List.of("krikbuzz:chat:" + userId), UUID.randomUUID().toString());
        return new Decision(Duration.ofMillis(Objects.requireNonNull(delay, "Missing Redis response")));
    }
}
