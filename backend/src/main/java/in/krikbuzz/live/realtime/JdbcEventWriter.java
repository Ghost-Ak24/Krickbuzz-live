package in.krikbuzz.live.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.shared.EventWriter;
import in.krikbuzz.live.shared.LiveEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("!test")
class JdbcEventWriter implements EventWriter {
    record Hint(String matchId, long eventId) {}

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final ApplicationEventPublisher events;

    JdbcEventWriter(JdbcTemplate jdbc, ObjectMapper mapper, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.events = events;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long append(LiveEvent event) {
        String match = event.matchId();
        long id = jdbc.queryForObject("SELECT last_event_id FROM matches WHERE id=? FOR UPDATE",
                Long.class, match) + 1;
        var frame = mapper.valueToTree(event);
        Long seq = switch (event) {
            case LiveEvent.Ball ball -> ball.seq();
            case LiveEvent.Commentary line -> line.seq();
            default -> null;
        };
        try {
            jdbc.update("INSERT INTO events(match_id,event_id,kind,ball_seq,payload) VALUES(?,?,?,?,?)",
                    match, id, frame.required("type").asText(), seq, mapper.writeValueAsString(frame));
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Invalid event", ex);
        }
        jdbc.update("UPDATE matches SET last_event_id=? WHERE id=?", id, match);
        events.publishEvent(new Hint(match, id));
        return id;
    }
}
