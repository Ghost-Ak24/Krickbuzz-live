package in.krikbuzz.live.ai.catalog;

import in.krikbuzz.live.shared.LiveEvent.Outcome;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@Profile("!test")
public class CommentaryCatalog implements ApplicationRunner {
    public static final String VERSION = "offline-v1";
    private final JdbcTemplate db;

    public CommentaryCatalog(JdbcTemplate db) { this.db = db; }

    /** Fixed reviewed tokens only. No claims about technique, placement or weather. */
    public static List<String> patterns(Outcome outcome) {
        String action = switch (outcome) {
            case DOT -> "a dot ball";
            case ONE -> "a single";
            case TWO -> "two runs";
            case THREE -> "three runs";
            case FOUR -> "four runs";
            case SIX -> "six runs";
            case WICKET -> "a wicket (bowled)";
            case WIDE -> "a wide";
            case NO_BALL -> "a no-ball";
        };
        return List.of(
                "{bowler} to {striker}, " + action + ".",
                "{striker} faces {bowler} and it's " + action + ".",
                "It's " + action + " from {bowler} to {striker}.",
                "{bowler} delivers to {striker}. The result is " + action + ".",
                "With {striker} on strike, {bowler} delivers " + action + ".",
                "The score reads {score} after " + action + " from {bowler} to {striker}.",
                "{striker} against {bowler}. Mark down " + action + ".",
                "That's " + action + " as {bowler} bowls to {striker}.",
                "{bowler} bowls, {striker} on strike. It's " + action + ".",
                "{striker} takes strike to {bowler} for " + action + ".",
                "From {bowler} to {striker} comes " + action + ".",
                "The verdict on {bowler}'s delivery to {striker} is " + action + ".",
                "{bowler} bowls to {striker}. It's " + action + " and the score is {score}.",
                "Put " + action + " in the book for {bowler} to {striker}.",
                "{striker} facing {bowler}. Record " + action + " with the score now {score}.");
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (var outcome : Outcome.values()) {
            var patterns = patterns(outcome);
            db.batchUpdate("""
                    INSERT INTO commentary_templates(catalog_version,outcome,variant,pattern,provenance,approved)
                    VALUES (?,?,?,?,?,TRUE) ON DUPLICATE KEY UPDATE id=id
                    """, patterns, patterns.size(), (statement, pattern) -> {
                statement.setString(1, VERSION);
                statement.setString(2, outcome.name());
                statement.setInt(3, patterns.indexOf(pattern)+1);
                statement.setString(4, pattern);
                statement.setString(5, "Codex offline generation, Phase 5, immutable roster tokens");
            });
        }
    }
}
