package in.krikbuzz.live.match;

import in.krikbuzz.live.shared.LiveEvent.Outcome;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static in.krikbuzz.live.match.DeliveryEngine.*;
import static in.krikbuzz.live.shared.LiveEvent.Outcome.*;
import static org.assertj.core.api.Assertions.*;

class DeliveryEngineTest {
    @Test
    void exactDistributionAndSixthBallRotation() {
        int[] weights = new int[Outcome.values().length];
        IntStream.range(0,100).forEach(i -> weights[draw(i).ordinal()]++);
        assertThat(weights).containsExactly(29,33,10,1,13,6,5,2,1);
        var before = new State(4,0,5,null,1,2,3);
        assertThat(apply(before, ONE, null).after().striker()).isEqualTo(1);
        assertThat(apply(before, DOT, null).after().striker()).isEqualTo(2);
        assertThat(apply(before, WICKET, 3L).after()).isEqualTo(new State(4,1,6,null,2,3,4));
        assertThat(apply(before, WIDE, null).after()).isEqualTo(new State(5,0,5,null,1,2,3));
    }

    @Test
    void extrasOnlyCloseOverWhenChaseEnds() {
        var start = new State(0,0,0,2,1,2,3);
        var wide = apply(start, WIDE, null);
        assertThat(wide.overEnded()).isFalse();
        var won = apply(wide.after(), NO_BALL, null);
        assertThat(won.inningsEnded()).isTrue();
        assertThat(won.overEnded()).isTrue();
        assertThat(won.after().legal()).isZero();
        assertThat(apply(new State(55,0,119,null,1,2,3), DOT, null).inningsEnded()).isTrue();
        assertThat(apply(new State(55,9,98,null,1,2,12), WICKET, null).inningsEnded()).isTrue();
    }

    @Test
    void oneHundredSeededMatchesConserveTotals() {
        Random random = new Random(13);
        for (int match = 0; match < 100; match++) {
            Integer target = null;
            for (int innings = 1; innings <= 2; innings++) {
                var state = new State(0,0,0,target,1,2,3);
                int runs = 0, wickets = 0, legal = 0, overs = 0;
                while (true) {
                    var outcome = draw(random.nextInt(100));
                    var d = apply(state, outcome, (long) state.nextSlot());
                    state = d.after();
                    runs += d.total();
                    if (outcome == WICKET) wickets++;
                    if (outcome != WIDE && outcome != NO_BALL) legal++;
                    if (d.overEnded()) overs++;
                    if (d.inningsEnded()) break;
                    assertThat(state.striker()).isBetween(1L,11L).isNotEqualTo(state.partner());
                }
                assertThat(state.runs()).isEqualTo(runs);
                assertThat(state.legal()).isEqualTo(legal).isLessThanOrEqualTo(120);
                assertThat(state.wickets()).isEqualTo(wickets).isLessThanOrEqualTo(10);
                assertThat(overs).isLessThanOrEqualTo(20);
                assertThat(wickets == 10 || legal == 120 || target != null && runs >= target).isTrue();
                target = runs + 1;
            }
        }
    }
}
