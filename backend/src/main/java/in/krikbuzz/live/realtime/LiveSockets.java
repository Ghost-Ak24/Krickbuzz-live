package in.krikbuzz.live.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.match.BallHistory;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.PongMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

@Component
@Profile("!test")
class LiveSockets extends TextWebSocketHandler {
    private static final Logger log = LoggerFactory.getLogger(LiveSockets.class);
    private static final CloseStatus RETRY = new CloseStatus(1013, "Reconnect with last applied sequence");
    private final JdbcTemplate jdbc;
    private final BallHistory history;
    private final ObjectMapper mapper;
    private final ExecutorService dispatcher = Executors.newSingleThreadExecutor();
    // Keep the serialized dispatcher available for drains and disconnects during a reconnect storm.
    private final Semaphore registrations = new Semaphore(512);
    private final AtomicBoolean scheduled = new AtomicBoolean();
    private final Map<String, Room> rooms = new HashMap<>(); // dispatcher thread only
    private final Map<String, Client> clients = new ConcurrentHashMap<>();

    private record Cursor(long seq, long eventId) {}
    private record Frame(long id, long ball, String body) {}

    private static class Room {
        long cursor;
        final Map<String, Client> members = new HashMap<>();
        Room(long cursor) { this.cursor = cursor; }
    }

    LiveSockets(JdbcTemplate jdbc, BallHistory history, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.history = history;
        this.mapper = mapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        var params = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams();
        String match = params.getFirst("matchId");
        String since = params.getFirst("since");
        if (match == null || !match.matches("[A-Za-z0-9_-]{1,32}") || params.get("matchId").size() != 1 ||
                (params.containsKey("since") && (since == null || params.get("since").size() != 1)) ||
                (since != null && !since.matches("[0-9]{1,19}"))) {
            close(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        try {
            long cursor = since == null ? 0 : Long.parseLong(since);
            if (!registrations.tryAcquire()) {
                close(session, RETRY);
                return;
            }
            try {
                dispatcher.execute(() -> {
                    try {
                        if (session.isOpen()) register(session, match, cursor);
                    } finally {
                        registrations.release();
                    }
                });
            } catch (RejectedExecutionException shuttingDown) {
                registrations.release();
                close(session, CloseStatus.GOING_AWAY);
            }
        } catch (NumberFormatException ex) {
            close(session, CloseStatus.POLICY_VIOLATION);
        }
    }

    int connected() { return clients.size(); }

    boolean watching(String match) {
        return clients.values().stream().anyMatch(c -> c.match.equals(match)
                && !c.closing.get() && c.socket.isOpen());
    }

    int largestBacklog() {
        return clients.values().stream().mapToInt(c -> c.pending.size()).max().orElse(0);
    }

    private void register(WebSocketSession session, String match, long since) {
        try {
            var heads = jdbc.query("SELECT last_seq,last_event_id FROM matches WHERE BINARY id=?",
                    (rs, n) -> new Cursor(rs.getLong(1), rs.getLong(2)), match);
            if (heads.isEmpty() || since > heads.getFirst().seq()) {
                close(session, CloseStatus.POLICY_VIOLATION);
                return;
            }
            if (!session.isOpen()) return;
            Cursor cut = heads.getFirst();
            var room = rooms.computeIfAbsent(match, ignored -> new Room(cut.eventId()));
            var client = new Client(session, match, cut);
            room.members.put(session.getId(), client);
            clients.put(session.getId(), client);
            Thread.startVirtualThread(() -> client.write(since));
        } catch (RuntimeException ex) {
            close(session, RETRY);
        }
    }

    @Scheduled(fixedDelay = 200)
    public void wake() {
        if (clients.isEmpty() || !scheduled.compareAndSet(false, true)) return;
        dispatcher.execute(() -> {
            try {
                rooms.forEach(this::drain);
            } catch (RuntimeException ex) {
                log.warn("Ledger poll failed, retrying on next wakeup: {}", ex.getClass().getSimpleName());
            } finally {
                scheduled.set(false);
            }
        });
    }

    private void drain(String match, Room room) {
        var frames = jdbc.query("""
                SELECT event_id, IF(kind='ball',ball_seq,0), payload
                FROM events WHERE match_id=? AND event_id>? ORDER BY event_id LIMIT 256
                """, (rs, n) -> new Frame(rs.getLong(1), rs.getLong(2), rs.getString(3)), match, room.cursor);
        for (Frame frame : frames) {
            if (frame.id != room.cursor + 1) return;
            for (Client client : room.members.values()) {
                if (frame.id > client.cut.eventId && !client.pending.offer(frame)) {
                    client.disconnect(RETRY);
                }
            }
            room.cursor = frame.id;
        }
    }

    private final class Client {
        final WebSocketSession socket;
        final String match;
        final Cursor cut;
        final ArrayBlockingQueue<Frame> pending = new ArrayBlockingQueue<>(512);
        final AtomicBoolean closing = new AtomicBoolean();
        volatile long pong = System.nanoTime();

        Client(WebSocketSession socket, String match, Cursor cut) {
            this.socket = socket;
            this.match = match;
            this.cut = cut;
        }

        // A single writer owns the socket from initial replay through all queued and future frames.
        void write(long since) {
            try {
                replay(since, cut.seq);
                pong = System.nanoTime();
                send(mapper.writeValueAsString(Map.of("type","ready","matchId",match,"throughSeq",cut.seq)));
                long last = cut.seq;
                long nextPing = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
                while (socket.isOpen() && !closing.get()) {
                    Frame frame = pending.poll(1, TimeUnit.SECONDS);
                    if (frame != null) {
                        if (frame.ball > 0) {
                            if (frame.ball <= last) continue;
                            if (frame.ball > last + 1) replay(last, frame.ball - 1);
                            last = frame.ball;
                        }
                        send(frame.body);
                    }
                    long now = System.nanoTime();
                    if (now - pong > TimeUnit.SECONDS.toNanos(45)) break;
                    if (now >= nextPing) {
                        socket.sendMessage(new PingMessage());
                        nextPing = now + TimeUnit.SECONDS.toNanos(20);
                    }
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException ex) {
                log.debug("Socket writer stopped: {}", ex.getClass().getSimpleName());
            } finally {
                disconnect(RETRY);
            }
        }

        void replay(long last, long through) throws IOException {
            while (last < through) {
                var page = history.page(match, last, through, 256);
                if (page.isEmpty()) throw new IOException("Missing replay page");
                for (var ball : page) {
                    if (ball.seq() != ++last) throw new IOException("Noncontiguous replay");
                    send(mapper.writeValueAsString(ball));
                }
            }
        }

        void send(String json) throws IOException {
            if (closing.get()) throw new IOException("Socket closed");
            socket.sendMessage(new TextMessage(json));
        }

        void disconnect(CloseStatus status) {
            if (!closing.compareAndSet(false, true)) return;
            clients.remove(socket.getId());
            dispatcher.execute(() -> {
                Room room = rooms.get(match);
                room.members.remove(socket.getId());
                if (room.members.isEmpty()) rooms.remove(match);
            });
            close(socket, status);
        }
    }

    @Override
    protected void handlePongMessage(WebSocketSession session, PongMessage message) {
        Client client = clients.get(session.getId());
        if (client != null) client.pong = System.nanoTime();
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage ignored) {
        close(session, CloseStatus.POLICY_VIOLATION);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Client client = clients.get(session.getId());
        if (client != null) client.disconnect(status);
    }

    private static void close(WebSocketSession session, CloseStatus status) {
        if (session.isOpen()) Thread.startVirtualThread(() -> {
            try { session.close(status); } catch (IOException ignored) { }
        });
    }

    @PreDestroy
    void stop() {
        clients.values().forEach(client -> client.disconnect(CloseStatus.GOING_AWAY));
        dispatcher.shutdown();
    }
}
