package in.krikbuzz.live.shared;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.time.Instant;
import java.util.List;

/** Persisted frames only. The session-specific ready frame never enters the event ledger. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = LiveEvent.Ball.class, name = "ball"),
        @JsonSubTypes.Type(value = LiveEvent.Commentary.class, name = "commentary"),
        @JsonSubTypes.Type(value = LiveEvent.Leaderboard.class, name = "leaderboard"),
        @JsonSubTypes.Type(value = LiveEvent.Chat.class, name = "chat"),
        @JsonSubTypes.Type(value = LiveEvent.InningsEnd.class, name = "inningsEnd"),
        @JsonSubTypes.Type(value = LiveEvent.Summary.class, name = "summary"),
        @JsonSubTypes.Type(value = LiveEvent.CycleEnd.class, name = "cycleEnd"),
        @JsonSubTypes.Type(value = LiveEvent.CycleStart.class, name = "cycleStart")
})
public sealed interface LiveEvent {
    String matchId();

    enum Outcome { DOT, ONE, TWO, THREE, FOUR, SIX, WICKET, WIDE, NO_BALL }
    enum Source { AI, HYBRID, MOCK, FALLBACK }

    record Ball(String matchId, long seq, long cycle, int innings, int over, int attempt,
                Outcome outcome, boolean legal, boolean wicket, int batRuns, int extraRuns,
                long strikerId, long nonStrikerId, long bowlerId, int runsAfter, int wicketsAfter,
                int legalAfter, Integer target, boolean overEnded, boolean inningsEnded,
                Instant occurredAt) implements LiveEvent {}

    record Commentary(String matchId, long seq, String line, Source source) implements LiveEvent {}
    record Entry(int rank, long userId, String name, long points) {}
    record Leaderboard(String matchId, long cycle, long throughSeq, List<Entry> entries)
            implements LiveEvent {}
    record Message(long id, String matchId, long userId, String name, String text, Instant createdAt) {}
    record Chat(String matchId, Message message) implements LiveEvent {}
    record InningsEnd(String matchId, long cycle, int innings, long throughSeq,
                      int runs, int wickets) implements LiveEvent {}
    record Summary(String matchId, long cycle, int innings, long throughSeq,
                   List<String> highlights, Source source) implements LiveEvent {}
    record CycleEnd(String matchId, long cycle, long throughSeq, String result) implements LiveEvent {}
    record CycleStart(String matchId, long cycle, long throughSeq) implements LiveEvent {}
}
