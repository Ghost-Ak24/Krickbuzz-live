package in.krikbuzz.live.ai;

import in.krikbuzz.live.shared.JobHandler;
import in.krikbuzz.live.shared.JobQueue;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.TransactionDefinition;

import java.util.*;
import java.util.concurrent.*;

@Component
@Profile("!test")
class JobRunner implements JobQueue {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    @Value("${app.jobs.enabled:true}")
    private boolean enabled;
    private final Map<Kind, JobHandler> handlers = new EnumMap<>(Kind.class);
    private final Map<Kind, ThreadPoolExecutor> workers = new EnumMap<>(Kind.class);

    JobRunner(JdbcTemplate db, TransactionTemplate tx, List<JobHandler> registered,
              @Value("${COMMENTARY_QUEUE_SIZE:64}") int capacity) {
        this.db = db;
        this.tx = new TransactionTemplate(Objects.requireNonNull(tx.getTransactionManager()));
        this.tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        for (var handler : registered) {
            Kind kind = handler.kind();
            if (handlers.put(kind, handler) != null) throw new IllegalStateException("Duplicate handler " + kind);
            int size = kind == Kind.COMMENTARY ? 4 : 1;
            workers.put(kind, new ThreadPoolExecutor(size, size, 0, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(capacity), Thread.ofPlatform().name("jobs-" + kind + "-",0).factory()));
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(Key key) {
        db.update("""
                INSERT INTO jobs(match_id,seq,kind) VALUES (?,?,?)
                ON DUPLICATE KEY UPDATE id=id
                """, key.matchId(), key.seq(), key.kind().name());
    }

    @Scheduled(fixedDelay = 200)
    void dispatch() {
        if (!enabled) return;
        // Poll in dedicated workers. A blocked database or provider never occupies the simulator thread.
        workers.forEach((kind, pool) -> {
            if (pool.getQueue().isEmpty() && pool.getActiveCount() < pool.getMaximumPoolSize()
                    && !pool.isShutdown()) pool.execute(() -> drain(kind));
        });
    }

    private void drain(Kind kind) {
        for (int i=0; i<8; i++) {
            var claim = tx.execute(status -> claim(kind));
            if (claim == null) return;
            try {
                var finish = handlers.get(kind).prepare(claim);
                tx.executeWithoutResult(state -> {
                    db.queryForObject("SELECT id FROM matches WHERE id=? FOR UPDATE", String.class, claim.key().matchId());
                    int updated = db.update("""
                            UPDATE jobs SET status='DONE',lease_token=NULL,lease_until=NULL,error_code=NULL
                            WHERE id=? AND status='RUNNING' AND lease_token=? AND lease_until>UTC_TIMESTAMP(6)
                            """, claim.jobId(), claim.leaseToken().toString());
                    if (updated == 1) finish.persist();
                });
            } catch (RuntimeException failure) {
                db.update("""
                        UPDATE jobs SET status=IF(attempts>=4,'FAILED','READY'),lease_token=NULL,lease_until=NULL,
                            error_code='HANDLER_ERROR',available_at=TIMESTAMPADD(SECOND,attempts,UTC_TIMESTAMP(6))
                        WHERE id=? AND lease_token=?
                        """, claim.jobId(), claim.leaseToken().toString());
            }
        }
    }

    private JobHandler.Claim claim(Kind kind) {
        UUID token = UUID.randomUUID();
        var claims = db.query("""
                SELECT id,match_id,seq,attempts,TIMESTAMPADD(SECOND,60,UTC_TIMESTAMP(6)) AS expiry
                FROM jobs FORCE INDEX (ix_job_claim,ix_job_expiry)
                WHERE kind=? AND ((status='READY' AND available_at<=UTC_TIMESTAMP(6))
                    OR (status='RUNNING' AND lease_until<=UTC_TIMESTAMP(6)))
                ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (row,index) -> new JobHandler.Claim(row.getLong("id"),
                new Key(row.getString("match_id"),row.getLong("seq"),kind),row.getInt("attempts")+1,
                token,row.getObject("expiry",java.time.LocalDateTime.class).toInstant(java.time.ZoneOffset.UTC)),
                kind.name());
        if (claims.isEmpty()) return null;
        var claim = claims.getFirst();
        db.update("""
                UPDATE jobs SET status='RUNNING',attempts=attempts+1,lease_token=?,lease_until=? WHERE id=?
                """,token.toString(),java.sql.Timestamp.from(claim.leaseUntil()),claim.jobId());
        return claim;
    }

    @PreDestroy
    void shutdown() { workers.values().forEach(ThreadPoolExecutor::shutdownNow); }
}
