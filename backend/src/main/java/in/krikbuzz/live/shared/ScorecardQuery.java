package in.krikbuzz.live.shared;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Agent 1 reads one consistent snapshot. Empty means unknown match or cycle. */
public interface ScorecardQuery {
    Optional<Scorecard> current(String matchId);
    Optional<Scorecard> cycle(String matchId, long cycle);

    /** Read the last closed over as of the supplied scorecard cursor, including a partial final over. */
    Optional<OverSettlement.ClosedOver> lastClosedOver(String matchId, long cycle, long throughSeq);

    /** Immutable facts for a job, even after a cycle rollover. */
    Optional<LiveEvent.Ball> ball(String matchId, long seq);

    enum Status { LIVE, COMPLETE }
    record Match(String id, long cycle, Status status, List<String> teams, int innings,
                 long lastSeq, String result) {}
    record Target(long cycle, int innings, int over) {}
    record Scorecard(Match match, long asOfSeq, List<Innings> innings,
                     List<LiveEvent.Ball> recent, Target eligible) {}
    record Innings(int innings, String battingTeam, String bowlingTeam, int runs, int wickets,
                   int extras, int legalBalls, String overs, BigDecimal runRate, Integer target,
                   Long strikerId, Long nonStrikerId, Long bowlerId, List<Figures> players,
                   List<String> highlights) {}
    record Figures(long playerId, String name, String team, int batRuns, int ballsFaced,
                   int fours, int sixes, boolean dismissed, BigDecimal strikeRate,
                   int ballsBowled, int conceded, int wickets, BigDecimal economy) {}
}
