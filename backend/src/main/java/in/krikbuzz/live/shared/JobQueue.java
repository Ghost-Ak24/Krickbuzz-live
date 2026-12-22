package in.krikbuzz.live.shared;

/** Agent 3 inserts durable work in the caller's ball transaction. */
@FunctionalInterface
public interface JobQueue {
    enum Kind { COMMENTARY, SUMMARY, PUSH }

    record Key(String matchId, long seq, Kind kind) {}

    /** Repeated enqueue for the same key must not reset or duplicate work. */
    void enqueue(Key key);
}
