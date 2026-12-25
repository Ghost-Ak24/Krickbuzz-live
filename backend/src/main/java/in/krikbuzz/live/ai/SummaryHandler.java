package in.krikbuzz.live.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.shared.*;
import in.krikbuzz.live.shared.LiveEvent.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Stream;

@Component
@Profile("!test")
record SummaryHandler(ScorecardQuery scores, EventWriter events, AiGateway ai,
                      JdbcTemplate db, ObjectMapper mapper, MatchAudience audience) implements JobHandler {
    public JobQueue.Kind kind() { return JobQueue.Kind.SUMMARY; }

    public Completion prepare(Claim claim) {
        var key = claim.key();
        var ball = scores.ball(key.matchId(), key.seq()).orElseThrow();
        if (!ball.inningsEnded()) throw new IllegalArgumentException("Summary requires terminal ball");
        var innings = scores.cycle(key.matchId(),ball.cycle()).orElseThrow().innings().stream()
                .filter(i -> i.innings()==ball.innings()).findFirst().orElseThrow();
        var facts = new LinkedHashMap<String,String>();
        facts.put("TOTAL", innings.battingTeam()+" finished on "+innings.runs()+"/"+innings.wickets()+".");
        innings.players().stream().filter(p -> p.team().equals(innings.battingTeam()) && p.ballsFaced()>0)
                .max(Comparator.comparingInt(ScorecardQuery.Figures::batRuns))
                .ifPresent(p -> facts.put("BAT",p.name()+" scored "+p.batRuns()+" from "+p.ballsFaced()+" balls."));
        innings.players().stream().filter(p -> p.wickets()>0)
                .max(Comparator.comparingInt(ScorecardQuery.Figures::wickets))
                .ifPresent(p -> facts.put("BOWL",p.name()+" took "+p.wickets()+" wickets."));
        int fours = innings.players().stream().mapToInt(ScorecardQuery.Figures::fours).sum();
        int sixes = innings.players().stream().mapToInt(ScorecardQuery.Figures::sixes).sum();
        if (fours+sixes>0) facts.put("BOUNDARIES","Boundaries accounted for "+(4*fours+6*sixes)+" runs.");
        facts.put("EXTRAS","Extras contributed "+innings.extras()+(innings.extras()==1?" run.":" runs."));
        facts.put("LENGTH","The innings lasted "+innings.legalBalls()+" legal balls.");
        var answer = ai.mode() == AiGateway.Mode.MOCK || claim.attempt() > 1
                || !audience.watching(key.matchId()) ? Optional.<String>empty()
                : ai.request(AiGateway.Client.COMMENTARY, "Select three distinct highlights. Return exactly "
                + "three supplied IDs separated by commas in importance order.", facts,true);
        var ids = answer.map(s -> Stream.of(s.split(",",-1)).map(String::strip).toList())
                .filter(list -> list.size()==3 && new HashSet<>(list).size()==3 && facts.keySet().containsAll(list));
        var lines = ids.orElseGet(() -> facts.keySet().stream().limit(3).toList()).stream().map(facts::get).toList();
        var source = ids.isPresent() ? Source.AI : ai.mode()==AiGateway.Mode.MOCK ? Source.MOCK : Source.FALLBACK;
        return () -> {
            try {
                db.update("INSERT INTO summaries(match_id,cycle_no,innings_no,highlights,source) VALUES (?,?,?,?,?)",
                        key.matchId(),ball.cycle(),ball.innings(),mapper.writeValueAsString(lines),source.name());
            } catch (JsonProcessingException impossible) {
                throw new IllegalStateException(impossible);
            }
            events.append(new Summary(key.matchId(),ball.cycle(),ball.innings(),ball.seq(),lines,source));
            // A slow summary still gets a reading window, without delaying later deliveries.
            db.update("""
                    UPDATE matches SET next_due_at=GREATEST(next_due_at,TIMESTAMPADD(SECOND,8,UTC_TIMESTAMP(6)))
                    WHERE id=? AND cycle_no=? AND last_seq=?
                    """,key.matchId(),ball.cycle(),ball.seq());
        };
    }
}
