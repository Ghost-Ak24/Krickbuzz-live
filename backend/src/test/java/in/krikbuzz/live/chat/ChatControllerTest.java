package in.krikbuzz.live.chat;

import in.krikbuzz.live.ai.AiGateway;
import in.krikbuzz.live.shared.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatControllerTest {
    private final ChatWindow window = mock(ChatWindow.class);
    private final AiGateway ai = mock(AiGateway.class);
    private final EventWriter events = mock(EventWriter.class);
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final ChatController api = new ChatController(db,null,events,
            () -> new CurrentUser.Principal(1,"Fan",CurrentUser.Role.FAN),window,ai);

    @BeforeEach
    void setup() {
        when(db.queryForObject(anyString(),eq(Boolean.class),eq("demo"))).thenReturn(true);
        when(window.acquire(1)).thenReturn(new ChatWindow.Decision(Duration.ZERO));
    }

    @Test
    void mockRejectsAbuseBeforePersistence() {
        when(ai.mode()).thenReturn(AiGateway.Mode.MOCK);
        assertThat(api.send("demo",Map.of("text","You idiot!")).getStatusCode().value()).isEqualTo(422);
        verifyNoInteractions(events);
    }

    @Test
    void cooldownRoundsUpAndSkipsProvider() {
        when(window.acquire(1)).thenReturn(new ChatWindow.Decision(Duration.ofMillis(1200)));
        var result = api.send("demo",Map.of("text","Great shot"));
        assertThat(result.getStatusCode().value()).isEqualTo(429);
        assertThat(result.getHeaders().getFirst("Retry-After")).isEqualTo("2");
        verifyNoInteractions(ai,events);
    }

    @Test
    void redisAndProviderOutagesFailClosed() {
        when(ai.mode()).thenReturn(AiGateway.Mode.HYBRID);
        when(ai.request(any(),any(),any(),anyBoolean())).thenReturn(Optional.of("ALLOW maybe"));
        assertThat(api.send("demo",Map.of("text","Great shot")).getStatusCode().value()).isEqualTo(503);
        when(window.acquire(1)).thenThrow(new IllegalStateException("Unavailable"));
        assertThat(api.send("demo",Map.of("text","Good")).getStatusCode().value()).isEqualTo(503);
        verifyNoInteractions(events);
    }

    @Test
    void invalidAndCrossMatchRequestsDoNotChargeUser() {
        assertThat(api.send("demo",Map.of("text","   ")).getStatusCode().value()).isEqualTo(400);
        assertThat(api.send("wrong",Map.of("text","Hi")).getStatusCode().value()).isEqualTo(404);
        verifyNoInteractions(window,ai,events);
    }
}
