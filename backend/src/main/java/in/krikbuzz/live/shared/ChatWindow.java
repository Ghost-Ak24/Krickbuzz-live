package in.krikbuzz.live.shared;

import java.time.Duration;

/** Agent 1 Redis port used by Agent 3 before moderation. Backend failures must propagate. */
@FunctionalInterface
public interface ChatWindow {
    /** Atomically admit at most five requests per user in ten seconds across all nodes. */
    Decision acquire(long userId);

    record Decision(Duration retryAfter) {
        public Decision {
            if (retryAfter.isNegative()) {
                throw new IllegalArgumentException("Negative retry delay");
            }
        }

        public boolean allowed() {
            return retryAfter.isZero();
        }
    }
}
