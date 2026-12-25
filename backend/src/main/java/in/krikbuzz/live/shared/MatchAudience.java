package in.krikbuzz.live.shared;

/** Positive confirmation from a node serving this match. Call outside scoring transactions. */
@FunctionalInterface
public interface MatchAudience {
    boolean watching(String matchId);
}
