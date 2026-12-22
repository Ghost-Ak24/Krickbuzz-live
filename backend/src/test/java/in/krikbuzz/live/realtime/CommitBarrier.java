package in.krikbuzz.live.realtime;

import in.krikbuzz.live.KrikbuzzApplication;
import in.krikbuzz.live.match.TickService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Test process only. Its parent terminates this JVM at a synchronization barrier.
 * Never load the probe into the running application or a non-fixture schema.
 */
public final class CommitBarrier {
    public static void main(String[] args) {
        if (!"gate_crash".equals(System.getenv("MYSQL_DATABASE"))
                || !"127.0.0.1".equals(System.getenv("MYSQL_HOST"))
                || !"13309".equals(System.getenv("MYSQL_PORT"))
                || !"MOCK".equals(System.getenv("AI_MODE"))
                || !"false".equals(System.getenv("SIMULATION_ENABLED"))) {
            throw new IllegalStateException("Expected isolated crash-test configuration");
        }
        String stage = args[0];
        try (var context = SpringApplication.run(KrikbuzzApplication.class,
                "--server.port=0", "--server.address=127.0.0.1", "--app.jobs.enabled=false")) {
            var db = context.getBean(JdbcTemplate.class);
            var ticks = context.getBean(TickService.class);
            context.getBean(TransactionTemplate.class).executeWithoutResult(status -> {
                db.update("UPDATE matches SET next_due_at=UTC_TIMESTAMP(6) WHERE id='demo'");
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public int getOrder() { return Ordered.HIGHEST_PRECEDENCE; }
                    @Override public void beforeCommit(boolean readOnly) { pause("before"); }
                    @Override public void afterCommit() { pause("after"); }

                    private void pause(String phase) {
                        if (!stage.equals(phase)) return;
                        System.out.println("GATE_BARRIER_" + phase);
                        System.out.flush();
                        try {
                            new CountDownLatch(1).await(60, TimeUnit.SECONDS);
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                        }
                        throw new IllegalStateException("Parent did not terminate child");
                    }
                });
                if (!ticks.advance("demo").advanced()) throw new IllegalStateException("Expected a due tick");
            });
        }
    }
}
