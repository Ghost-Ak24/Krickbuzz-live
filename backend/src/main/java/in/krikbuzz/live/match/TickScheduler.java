package in.krikbuzz.live.match;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
@ConditionalOnProperty(name = "app.simulation.enabled", havingValue = "true", matchIfMissing = true)
class TickScheduler {
    private final TickService ticks;

    TickScheduler(TickService ticks) {
        this.ticks = ticks;
    }

    @Scheduled(fixedDelay = 200)
    void poll() {
        if (ticks.isDue("demo")) ticks.advance("demo");
    }
}
