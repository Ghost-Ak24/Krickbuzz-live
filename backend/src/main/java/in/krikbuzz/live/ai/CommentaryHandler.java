package in.krikbuzz.live.ai;

import in.krikbuzz.live.ai.catalog.CommentaryCatalog;
import in.krikbuzz.live.shared.*;
import in.krikbuzz.live.shared.LiveEvent.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
@Profile("!test")
class CommentaryHandler implements JobHandler {
    private final ScorecardQuery scores;
    private final EventWriter writer;
    private final AiGateway ai;
    private final JdbcTemplate db;
    private final Set<Outcome> important;
    private final int recent;

    CommentaryHandler(ScorecardQuery scores, EventWriter writer, AiGateway ai, JdbcTemplate db,
                      @Value("${AI_LIVE_EVENTS:WICKET}") Set<Outcome> important,
                      @Value("${AI_TEMPLATE_RECENT_COUNT:5}") int recent) {
        this.scores = scores;
        this.writer = writer;
        this.ai = ai;
        this.db = db;
        this.important = important;
        if (recent < 0 || recent >= 15) throw new IllegalArgumentException("Invalid template exclusion count");
        this.recent = recent;
    }

    public JobQueue.Kind kind() { return JobQueue.Kind.COMMENTARY; }

    private record Template(long id, String pattern) {}

    public Completion prepare(Claim claim) {
        var key = claim.key();
        var ball = scores.ball(key.matchId(), key.seq()).orElseThrow();
        var striker = name(ball.strikerId());
        var bowler = name(ball.bowlerId());
        var patterns = CommentaryCatalog.patterns(ball.outcome());
        boolean live = ai.mode() == AiGateway.Mode.FULL_AI
                || (ai.mode() == AiGateway.Mode.HYBRID && important.contains(ball.outcome()));
        // Recovery must not spend more provider attempts on the same job.
        var result = live && claim.attempt() == 1 ? ai.request(AiGateway.Client.COMMENTARY,
                "Write one cricket commentary line using a supplied intro and ending. "
                + "Return the line only. Do not add other facts or text.",
                Map.of("ball",ball,"intros",List.of("","On this delivery, ","Here we go. "),
                        "endings",patterns.subList(0,3)),false)
                .filter(line -> List.of("","On this delivery, ","Here we go. ").stream()
                        .anyMatch(prefix -> patterns.stream().anyMatch(p -> line.equals(prefix + p))))
                : Optional.<String>empty();

        return () -> {
            Long id = null;
            String pattern = result.orElse(patterns.getFirst());
            Source source = result.isPresent() ? Source.AI : Source.FALLBACK;
            if (!live) {
                var candidate = next(key, ball.outcome());
                if (candidate.isPresent() && patterns.contains(candidate.get().pattern())) {
                    pattern = candidate.get().pattern();
                    if (ai.mode() == AiGateway.Mode.MOCK) source = Source.MOCK;
                    else {
                        source = Source.HYBRID;
                        id = candidate.get().id();
                    }
                }
            }
            String line = pattern.replace("{score}",ball.runsAfter()+"/"+ball.wicketsAfter())
                    .replace("{striker}",striker).replace("{bowler}",bowler);
            db.update("INSERT INTO commentary(match_id,seq,line,source,template_id,outcome) VALUES (?,?,?,?,?,?)",
                    key.matchId(),key.seq(),line,source.name(),id,ball.outcome().name());
            writer.append(new Commentary(key.matchId(),key.seq(),line,source));
        };
    }

    private String name(long player) {
        return db.queryForObject("SELECT name FROM players WHERE id=?",String.class,player);
    }

    // Invoked with the match lock held. Completion order defines the exclusion window.
    private Optional<Template> next(JobQueue.Key key, Outcome outcome) {
        var catalog = db.query("""
                SELECT id,pattern FROM commentary_templates
                WHERE catalog_version=? AND outcome=? AND approved ORDER BY variant
                """,(row,i) -> new Template(row.getLong("id"),row.getString("pattern")),
                CommentaryCatalog.VERSION,outcome.name());
        if (catalog.size() != 15) return Optional.empty();
        if (ai.mode() == AiGateway.Mode.MOCK) {
            // MOCK rows cannot reference a template_id. Rotate by prior completion count.
            long used = db.queryForObject("SELECT COUNT(*) FROM commentary WHERE match_id=? AND outcome=? AND source='MOCK'",
                    Long.class,key.matchId(),outcome.name());
            return Optional.of(catalog.get((int)(used % catalog.size())));
        }
        var skip = db.queryForList("""
                SELECT template_id FROM commentary WHERE match_id=? AND outcome=? AND template_id IS NOT NULL
                ORDER BY created_at DESC,seq DESC LIMIT ?
                """,Long.class,key.matchId(),outcome.name(),recent);
        catalog.removeIf(template -> skip.contains(template.id()));
        return Optional.of(catalog.get(Math.floorMod(key.seq(),catalog.size())));
    }
}
