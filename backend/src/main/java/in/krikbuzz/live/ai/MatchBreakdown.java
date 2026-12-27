package in.krikbuzz.live.ai;

import in.krikbuzz.live.shared.ScorecardQuery.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

import static in.krikbuzz.live.ai.AskController.REFUSAL;

/** One indexed innings read, pinned to the same cycle and cursor as the question. */
@Component
@Profile("!test")
record MatchBreakdown(JdbcTemplate db) {
    static final Set<String> TOPICS = Set.of("POWERPLAY","PARTNERSHIP","CURRENT_OVER","DISMISSAL","EXTRAS","DOTS");
    record Delivery(int over, String outcome, int runs, boolean legal, boolean wicket, String batter, String bowler) {}

    String read(String topic, MatchQuestion question, Scorecard card) {
        return describe(topic,question,deliveries(question.side(),card));
    }

    List<Delivery> deliveries(Innings side, Scorecard card) {
        return db.query("""
                SELECT b.over_no,b.outcome,b.bat_runs+b.extra_runs,b.legal,b.wicket,s.name,p.name
                FROM balls b JOIN players s ON s.id=b.striker_id JOIN players p ON p.id=b.bowler_id
                WHERE b.match_id=? AND b.cycle_no=? AND b.innings_no=? AND b.seq<=?
                ORDER BY b.seq
                """, (rs,n) -> new Delivery(rs.getInt(1),rs.getString(2),rs.getInt(3),rs.getBoolean(4),
                        rs.getBoolean(5),rs.getString(6),rs.getString(7)),card.match().id(),card.match().cycle(),
                side.innings(),card.asOfSeq());
    }

    static String describe(String topic, MatchQuestion question, List<Delivery> balls) {
        String team = question.side().battingTeam();
        if (topic.equals("EXTRAS")) {
            return team+" have "+question.side().extras()+" extras. Wides: "+count(balls,"WIDE")
                    +". No-balls: "+count(balls,"NO_BALL")+".";
        }
        if (topic.equals("DOTS")) return team+" have faced "+count(balls,"DOT")+" dot balls.";
        if (balls.isEmpty()) return "No deliveries yet for "+team+".";
        if (topic.equals("DISMISSAL")) {
            for (var ball : balls.reversed()) {
                if (ball.wicket() && (question.player()==null || question.player().name().equals(ball.batter()))) {
                    return ball.bowler()+" bowled "+ball.batter()+" in over "+ball.over()+".";
                }
            }
            return question.player()==null ? "No wickets yet for this innings."
                    : question.player().name()+" has not been dismissed.";
        }
        if (topic.equals("PARTNERSHIP")) {
            int start = balls.size();
            while (start>0 && !balls.get(start-1).wicket()) start--;
            var stand = balls.subList(start,balls.size());
            return team+" partnership: "+runs(stand)+" runs from "+legalBalls(stand)+".";
        }
        int over = balls.getLast().over();
        var section = switch (topic) {
            case "POWERPLAY" -> balls.stream().filter(b -> b.over()<=6).toList();
            case "CURRENT_OVER" -> balls.stream().filter(b -> b.over()==over).toList();
            default -> List.<Delivery>of();
        };
        if (section.isEmpty()) return REFUSAL;
        long wickets = section.stream().filter(Delivery::wicket).count();
        return team+(topic.equals("POWERPLAY")?" powerplay":" over "+over)+": "+runs(section)
                +" runs, "+wickets+(wickets==1?" wicket":" wickets")+" in "+legalBalls(section)+".";
    }

    private static String legalBalls(List<Delivery> balls) {
        long count = balls.stream().filter(Delivery::legal).count();
        return count+(count==1?" legal ball":" legal balls");
    }

    private static int runs(List<Delivery> balls) {
        return balls.stream().mapToInt(Delivery::runs).sum();
    }

    private static long count(List<Delivery> balls, String outcome) {
        return balls.stream().filter(b -> outcome.equals(b.outcome())).count();
    }
}
