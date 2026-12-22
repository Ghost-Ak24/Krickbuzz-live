package in.krikbuzz.live.shared;

/** Agent 1 persists a frame under the match lock. Redis wakeups may occur only after commit. */
@FunctionalInterface
public interface EventWriter {
    /** Join the caller's mutation transaction and return the allocated per-match event ID. */
    long append(LiveEvent event);
}
