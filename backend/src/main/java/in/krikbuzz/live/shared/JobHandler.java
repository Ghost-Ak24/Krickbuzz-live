package in.krikbuzz.live.shared;

import java.time.Instant;
import java.util.UUID;

/** Agent 3 dispatches commentary/summary work and Agent 1 handles push. */
public interface JobHandler {
    JobQueue.Kind kind();

    /** Run external work outside DB transactions. Throw on failure for runner-managed recovery. */
    Completion prepare(Claim claim);

    record Claim(long jobId, JobQueue.Key key, int attempt, UUID leaseToken, Instant leaseUntil) {}

    @FunctionalInterface
    interface Completion {
        /** DB writes only. Runner locks match, verifies lease and marks DONE in the same transaction. */
        void persist();
    }
}
