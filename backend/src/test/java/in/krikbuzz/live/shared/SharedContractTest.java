package in.krikbuzz.live.shared;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

@JsonTest
@ActiveProfiles("test")
class SharedContractTest {
    @Autowired ObjectMapper mapper;

    @Test
    void documentedBallRoundTripsWithoutExtraFields() throws Exception {
        String frame = """
                {"type":"ball","seq":42,"matchId":"demo","cycle":1,"innings":1,
                 "over":7,"attempt":4,"outcome":"WIDE","legal":false,"wicket":false,
                 "batRuns":0,"extraRuns":1,"strikerId":1,"nonStrikerId":3,"bowlerId":19,
                 "runsAfter":65,"wicketsAfter":1,"legalAfter":39,"target":null,
                 "overEnded":false,"inningsEnded":false,"occurredAt":"2026-01-01T00:01:24Z"}
                """;
        var ball = (LiveEvent.Ball) mapper.readValue(frame, LiveEvent.class);
        assertThat(ball.outcome()).isEqualTo(LiveEvent.Outcome.WIDE);
        assertThat(mapper.readTree(mapper.writeValueAsString(ball))).isEqualTo(mapper.readTree(frame));
        var card = new ScorecardQuery.Scorecard(
                new ScorecardQuery.Match("demo", 1, ScorecardQuery.Status.LIVE,
                        List.of("India", "Australia"), 1, 42, null),
                42, List.of(), List.of(ball), new ScorecardQuery.Target(1, 1, 8));
        var json = mapper.readTree(mapper.writeValueAsString(card));
        assertThat(json.at("/recent/0/type").asText()).isEqualTo("ball");
        assertThat(json.at("/eligible/over").asInt()).isEqualTo(8);
    }

    @Test
    void secondaryFramesHaveStableTypeAndMatch() throws Exception {
        Map<String, LiveEvent> events = Map.of(
                "commentary", new LiveEvent.Commentary("demo", 42, "Wide", LiveEvent.Source.MOCK),
                "chat", new LiveEvent.Chat("demo", new LiveEvent.Message(1, "demo", 2, "Fan", "Hi", Instant.EPOCH)),
                "leaderboard", new LiveEvent.Leaderboard("demo", 1, 42, List.of(new LiveEvent.Entry(1, 2, "Fan", 10))),
                "inningsEnd", new LiveEvent.InningsEnd("demo", 1, 1, 42, 65, 10),
                "summary", new LiveEvent.Summary("demo", 1, 1, 42, List.of("a","b","c"), LiveEvent.Source.MOCK),
                "cycleEnd", new LiveEvent.CycleEnd("demo", 1, 120, "Tie"),
                "cycleStart", new LiveEvent.CycleStart("demo", 2, 121));
        for (var entry : events.entrySet()) {
            String frame = mapper.writeValueAsString(entry.getValue());
            assertThat(mapper.readTree(frame).get("type").asText()).isEqualTo(entry.getKey());
            assertThat(mapper.readTree(frame).get("matchId").asText()).isEqualTo("demo");
            assertThat(mapper.readValue(frame, LiveEvent.class)).isEqualTo(entry.getValue());
        }
    }

    @Test
    void admissionAndRetryAreMutuallyExclusive() {
        assertThat(new ChatWindow.Decision(Duration.ZERO).allowed()).isTrue();
        assertThat(new ChatWindow.Decision(Duration.ofMillis(1)).allowed()).isFalse();
        assertThatIllegalArgumentException().isThrownBy(() -> new ChatWindow.Decision(Duration.ofMillis(-1)));
    }
}
