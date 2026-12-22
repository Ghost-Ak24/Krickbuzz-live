package in.krikbuzz.live.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.match.BallHistory;
import java.net.URI;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BackpressureTest {
    private WebSocketSession session(String id) {
        var socket = mock(WebSocketSession.class);
        when(socket.getId()).thenReturn(id);
        when(socket.getUri()).thenReturn(URI.create("ws://localhost/ws?matchId=demo&since=0"));
        when(socket.isOpen()).thenReturn(true);
        return socket;
    }

    @Test
    @SuppressWarnings("unchecked")
    void stalledWriterIsShedAtCapacityWhilePeerSeesContinuousLedger() throws Exception {
        var jdbc = mock(JdbcTemplate.class);
        var mapper = new ObjectMapper();
        var hub = new LiveSockets(jdbc, mock(BallHistory.class), mapper);
        var slow = session("slow");
        var fast = session("fast");
        var stalled = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var output = new LinkedBlockingQueue<Long>();
        var limit = new AtomicInteger();

        when(jdbc.query(startsWith("SELECT last_seq"), any(RowMapper.class), eq("demo")))
                .thenAnswer(call -> List.of(((RowMapper<?>)call.getArgument(1)).mapRow(mock(ResultSet.class),0)));
        when(jdbc.query(contains("FROM events"), any(RowMapper.class), eq("demo"), anyLong()))
                .thenAnswer(call -> {
                    RowMapper<?> map = call.getArgument(1);
                    long cursor = call.getArgument(3);
                    var frames = new ArrayList<>();
                    for (long id=cursor+1; id<=Math.min(cursor+256, limit.get()); id++) {
                        var row = mock(ResultSet.class);
                        when(row.getLong(1)).thenReturn(id);
                        when(row.getLong(2)).thenReturn(id);
                        when(row.getString(3)).thenReturn("{\"type\":\"ball\",\"seq\":" + id + "}");
                        frames.add(map.mapRow(row,frames.size()));
                    }
                    return frames;
                });
        doAnswer(call -> {
            stalled.countDown();
            release.await(20, TimeUnit.SECONDS);
            return null;
        }).when(slow).sendMessage(any(TextMessage.class));
        doAnswer(call -> {
            TextMessage message = call.getArgument(0);
            output.add(mapper.readTree(message.getPayload()).path("seq").asLong());
            return null;
        }).when(fast).sendMessage(any(TextMessage.class));
        // Standalone handlers have no Spring scheduler. Match production polling so a hint
        // coalesced during the prior drain is recovered on the next 200 ms poll.
        var poller = Executors.newSingleThreadScheduledExecutor();
        try {
            poller.scheduleWithFixedDelay(hub::wake, 200, 200, TimeUnit.MILLISECONDS);
            hub.afterConnectionEstablished(slow);
            hub.afterConnectionEstablished(fast);
            assertThat(stalled.await(5,TimeUnit.SECONDS)).isTrue();
            assertThat(output.poll(5,TimeUnit.SECONDS)).isZero(); // ready
            int delivered = 0;
            for (int end : new int[]{128,256,384,512,513,514}) {
                limit.set(end);
                hub.wake();
                hub.wake(); // repeated hints must not duplicate frames
                while (delivered < end) {
                    Long next = output.poll(5,TimeUnit.SECONDS);
                    assertThat(next).as("next frame after %s", delivered).isEqualTo((long)++delivered);
                }
                if (end == 512) {
                    assertThat(hub.largestBacklog()).isEqualTo(512);
                    verify(slow,never()).close(any(CloseStatus.class));
                }
            }
            verify(slow,timeout(3000)).close(argThat(status -> status.getCode()==1013));
            verify(fast,never()).close(any(CloseStatus.class));
            assertThat(hub.connected()).isOne();
        } finally {
            poller.shutdownNow();
            release.countDown();
            hub.stop();
        }
    }
}
