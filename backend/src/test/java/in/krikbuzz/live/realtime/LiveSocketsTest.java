package in.krikbuzz.live.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.match.BallHistory;
import in.krikbuzz.live.shared.LiveEvent;
import java.net.URI;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LiveSocketsTest {
    @Test
    @SuppressWarnings("unchecked")
    void liveEventDuringBlockedReplayIsDeliveredOnceAfterReady() throws Exception {
        var mapper = new ObjectMapper().findAndRegisterModules();
        var jdbc = mock(JdbcTemplate.class);
        var history = mock(BallHistory.class);
        var sockets = new LiveSockets(jdbc, history, mapper);
        var ws = mock(WebSocketSession.class);
        when(ws.getId()).thenReturn("socket");
        when(ws.getUri()).thenReturn(URI.create("ws://localhost/ws?matchId=demo&since=0"));
        when(ws.isOpen()).thenReturn(true);
        var output = new LinkedBlockingQueue<String>();
        doAnswer(call -> {
            output.add(((TextMessage) call.getArgument(0)).getPayload());
            return null;
        }).when(ws).sendMessage(any(TextMessage.class));

        var reading = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var dispatched = new CountDownLatch(1);
        when(history.page("demo",0,1,256)).thenAnswer(call -> {
            reading.countDown();
            if (!release.await(5,TimeUnit.SECONDS)) throw new IllegalStateException();
            return List.of(ball(1));
        });
        when(jdbc.query(startsWith("SELECT last_seq"), any(RowMapper.class), eq("demo")))
                .thenAnswer(call -> {
                    var row = mock(ResultSet.class);
                    when(row.getLong(1)).thenReturn(1L);
                    when(row.getLong(2)).thenReturn(5L);
                    return List.of(((RowMapper<?>)call.getArgument(1)).mapRow(row,0));
                });
        when(jdbc.query(contains("FROM events"), any(RowMapper.class), eq("demo"), eq(5L)))
                .thenAnswer(call -> {
                    var row = mock(ResultSet.class);
                    when(row.getLong(1)).thenReturn(6L);
                    when(row.getLong(2)).thenReturn(2L);
                    when(row.getString(3)).thenReturn(mapper.writeValueAsString(ball(2)));
                    dispatched.countDown();
                    return List.of(((RowMapper<?>)call.getArgument(1)).mapRow(row,0));
                });
        try {
            sockets.afterConnectionEstablished(ws);
            assertThat(reading.await(5,TimeUnit.SECONDS)).isTrue();
            assertThat(sockets.watching("demo")).isTrue();
            assertThat(sockets.watching("other")).isFalse();
            sockets.wake();
            assertThat(dispatched.await(5,TimeUnit.SECONDS)).isTrue();
            assertThat(output).isEmpty();
            release.countDown();
            assertThat(mapper.readTree(output.poll(5,TimeUnit.SECONDS)).path("seq").asLong()).isOne();
            assertThat(mapper.readTree(output.poll(5,TimeUnit.SECONDS)).path("throughSeq").asLong()).isOne();
            assertThat(mapper.readTree(output.poll(5,TimeUnit.SECONDS)).path("seq").asLong()).isEqualTo(2);
            sockets.wake();
            assertThat(output.poll(250,TimeUnit.MILLISECONDS)).isNull();
            sockets.afterConnectionClosed(ws, org.springframework.web.socket.CloseStatus.NORMAL);
            assertThat(sockets.watching("demo")).isFalse();
        } finally {
            release.countDown();
            sockets.stop();
        }
    }

    private LiveEvent.Ball ball(int seq) {
        return new LiveEvent.Ball("demo", seq, 1, 1, 1, seq, LiveEvent.Outcome.DOT, true, false,
                0, 0, 1, 2, 18, 0, 0, seq, null, false, false, Instant.EPOCH);
    }
}
