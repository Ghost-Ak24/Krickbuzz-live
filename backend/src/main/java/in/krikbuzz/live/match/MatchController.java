package in.krikbuzz.live.match;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import in.krikbuzz.live.shared.CurrentUser;
import in.krikbuzz.live.shared.ScorecardQuery.Match;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/matches")
@Profile("!test")
class MatchController {
    private final MatchReads reads;
    private final BallHistory history;
    private final TickService ticks;
    private final CurrentUser currentUser;
    private final ObjectMapper mapper;

    MatchController(MatchReads reads, BallHistory history, TickService ticks,
                    CurrentUser currentUser, ObjectMapper mapper) {
        this.reads = reads;
        this.history = history;
        this.ticks = ticks;
        this.currentUser = currentUser;
        this.mapper = mapper;
    }

    @GetMapping
    Map<String, List<Match>> matches() {
        return Map.of("matches", reads.all());
    }

    @GetMapping("/{id}/scorecard")
    ObjectNode card(@PathVariable String id, @RequestParam(required = false) Long cycle) {
        return reads.annotated(id, cycle);
    }

    @GetMapping("/{id}/balls")
    void balls(@PathVariable String id, @RequestParam(defaultValue = "0") long since,
               HttpServletResponse response) throws IOException {
        long end = reads.watermark(id);
        if (since < 0 || since > end) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        try (var out = mapper.getFactory().createGenerator(response.getOutputStream())) {
            out.writeStartObject();
            out.writeArrayFieldStart("balls");
            while (since < end) {
                var page = history.annotated(id, since, end, 256);
                if (page.isEmpty()) throw new IllegalStateException("Missing delivery");
                for (var ball : page) {
                    if (ball.path("seq").asLong() != ++since) throw new IllegalStateException("Noncontiguous history");
                    out.writeTree(ball);
                }
            }
            out.writeEndArray();
            out.writeEndObject();
        }
    }

    @PostMapping("/{id}/simulate")
    TickService.Tick simulate(@PathVariable String id) {
        if (currentUser.require().role() != CurrentUser.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return ticks.advance(id);
    }
}
