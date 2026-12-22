package in.krikbuzz.live.shared;

import java.time.Instant;

/** Agent 2 joins the caller's tick transaction with match and over locked. */
@FunctionalInterface
public interface OverSettlement {
    /** Settle pending picks once, void unused picks at innings end and append the board event. */
    void settle(ClosedOver over);

    record ClosedOver(String matchId, long cycle, int innings, int over, int runs,
                      long throughSeq, boolean inningsEnded, Instant endedAt) {}
}
