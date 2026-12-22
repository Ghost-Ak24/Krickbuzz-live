package in.krikbuzz.live.match;

import in.krikbuzz.live.shared.LiveEvent.Outcome;

import static in.krikbuzz.live.shared.LiveEvent.Outcome.*;

final class DeliveryEngine {
    record State(int runs, int wickets, int legal, Integer target, long striker, long partner, int nextSlot) {}
    record Delivery(State after, int bat, int extras, boolean wicket, boolean overEnded, boolean inningsEnded) {
        int total() { return bat + extras; }
        boolean legal() { return extras == 0; }
    }

    static Outcome draw(int percent) {
        if (percent < 0 || percent >= 100) throw new IllegalArgumentException("Expected [0, 100)");
        if (percent < 29) return DOT;
        if (percent < 62) return ONE;
        if (percent < 72) return TWO;
        if (percent < 73) return THREE;
        if (percent < 86) return FOUR;
        if (percent < 92) return SIX;
        if (percent < 97) return WICKET;
        if (percent < 99) return WIDE;
        return NO_BALL;
    }

    static Delivery apply(State before, Outcome outcome, Long replacement) {
        int bat = switch (outcome) {
            case ONE -> 1;
            case TWO -> 2;
            case THREE -> 3;
            case FOUR -> 4;
            case SIX -> 6;
            default -> 0;
        };
        int extras = outcome == WIDE || outcome == NO_BALL ? 1 : 0;
        int runs = before.runs + bat + extras;
        int legal = before.legal + 1 - extras;
        boolean wicket = outcome == WICKET;
        int wickets = before.wickets + (wicket ? 1 : 0);
        boolean end = wickets == 10 || legal == 120 || before.target != null && runs >= before.target;
        boolean sixLegal = extras == 0 && legal % 6 == 0;
        long striker = before.striker;
        int next = before.nextSlot;
        if (wicket && !end) {
            striker = replacement;
            next++;
        }
        boolean swap = !end && ((bat % 2 == 1) ^ sixLegal);
        var after = new State(runs, wickets, legal, before.target,
                swap ? before.partner : striker, swap ? striker : before.partner, next);
        return new Delivery(after, bat, extras, wicket, sixLegal || end, end);
    }
}
