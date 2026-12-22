package in.krikbuzz.live.match;

import in.krikbuzz.live.shared.LiveEvent.Outcome;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

@Component
class OutcomeSource {
    Outcome next() {
        return DeliveryEngine.draw(ThreadLocalRandom.current().nextInt(100));
    }
}
