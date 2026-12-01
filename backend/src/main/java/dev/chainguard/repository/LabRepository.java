package dev.chainguard.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class LabRepository {
    private final JdbcClient jdbc;

    public LabRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public long clearHistory() {
        // This order matches normal reads/writes: blocks, operations, then traces.
        // Existing transactions finish first; other clients cannot see a partial reset.
        jdbc.sql("LOCK TABLE blocks, operations, crypto_traces IN ACCESS EXCLUSIVE MODE")
                .update();
        jdbc.sql("DELETE FROM crypto_traces").update();
        jdbc.sql("DELETE FROM operations").update();
        jdbc.sql("SET LOCAL chainguard.lab_reset = 'on'").update();
        long deletedBlocks = jdbc.sql("DELETE FROM blocks").update();
        jdbc.sql("SET LOCAL chainguard.lab_reset = 'off'").update();
        return deletedBlocks;
    }
}
