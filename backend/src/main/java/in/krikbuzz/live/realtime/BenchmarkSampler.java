package in.krikbuzz.live.realtime;

import com.zaxxer.hikari.HikariDataSource;
import java.lang.management.ManagementFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Opt-in, aggregate-only local load measurements. No public monitoring endpoint. */
@Component
@Profile("!test")
@ConditionalOnProperty(name = "app.benchmark.enabled", havingValue = "true")
record BenchmarkSampler(LiveSockets sockets, HikariDataSource pool) {
    private static final Logger LOG = LoggerFactory.getLogger(BenchmarkSampler.class);

    @Scheduled(fixedDelay = 5000)
    void sample() {
        var stats = pool.getHikariPoolMXBean();
        if (stats == null) return;
        var os = ManagementFactory.getPlatformMXBean(com.sun.management.OperatingSystemMXBean.class);
        LOG.info("gate sockets={} backlog={} heapMiB={} cpuPct={} activeDb={} waitingDb={}",
                sockets.connected(), sockets.largestBacklog(),
                ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() / 1048576,
                Math.round(100 * os.getProcessCpuLoad()), stats.getActiveConnections(),
                stats.getThreadsAwaitingConnection());
    }
}
