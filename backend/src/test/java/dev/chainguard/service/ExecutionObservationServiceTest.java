package dev.chainguard.service;

import dev.chainguard.exception.NotFoundException;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import dev.chainguard.exception.DebugExecutionCancelledException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExecutionObservationServiceTest {
    @Test
    void reportsTruncationAndClearsRequestContext() {
        ExecutionObservationService observations = new ExecutionObservationService();
        UUID identifier = UUID.randomUUID();
        observations.start(identifier, "GET /api/blocks");
        for (int index = 0; index < ExecutionObservationService.MAX_EVENTS + 100; index++) {
            observations.event("SQL_EXECUTED", "Executed", "SELECT 1", 0L, true);
        }
        observations.finish(200);

        ExecutionObservationService.Snapshot snapshot = observations.get(identifier);
        assertThat(snapshot.finished()).isTrue();
        assertThat(snapshot.events()).hasSize(ExecutionObservationService.MAX_EVENTS);
        assertThat(snapshot.droppedEvents()).isGreaterThan(0);
        assertThat(snapshot.events().getLast().type()).isEqualTo("HTTP_END");
        assertThat(snapshot.httpStatus()).isEqualTo(200);
        assertThat(observations.active()).isFalse();

        observations.event("SQL_EXECUTED", "Unrelated request", "SELECT 2", 0L, true);
        assertThat(observations.get(identifier).events()).isEqualTo(snapshot.events());
    }

    @Test
    void fullDetailBufferStillAllowsDistinctPausesAndSuccessfulCompletion() throws Exception {
        ExecutionObservationService observations = new ExecutionObservationService(Duration.ofSeconds(3));
        UUID identifier = UUID.randomUUID();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var request = executor.submit(() -> {
                observations.start(identifier, "GET /api/chain/verify", true);
                for (int index = 0; index < ExecutionObservationService.MAX_EVENTS + 10; index++) {
                    observations.event("SQL_EXECUTED", "Executed", "SELECT 1", 0L, true);
                }
                observations.checkpoint("SAVE_TRACES", "Guardar trazas", "First bounded pause.");
                observations.checkpoint("COMMIT_TRANSACTION", "Confirmar", "Second bounded pause.");
                observations.event("TRANSACTION_COMMIT", "Committed", null, null, true);
                observations.finish(200);
            });
            int previousSequence = -1;
            for (String phase : new String[] {"SAVE_TRACES", "COMMIT_TRANSACTION"}) {
                final int previous = previousSequence;
                org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(2)).until(() -> {
                    try {
                        var pause = observations.get(identifier).pause();
                        return pause != null && pause.sequence() > previous;
                    } catch (NotFoundException ignored) {
                        return false;
                    }
                });
                var pause = observations.get(identifier).pause();
                assertThat(pause.phase()).isEqualTo(phase);
                assertThat(observations.get(identifier).events()).anyMatch(event ->
                        event.sequence() == pause.sequence() && event.type().equals("STEP_READY"));
                observations.command(identifier, pause.sequence(), ExecutionObservationService.Command.NEXT);
                previousSequence = pause.sequence();
            }
            request.get(3, TimeUnit.SECONDS);
        }
        var snapshot = observations.get(identifier);
        assertThat(snapshot.cancelled()).isFalse();
        assertThat(snapshot.finished()).isTrue();
        assertThat(snapshot.httpStatus()).isEqualTo(200);
        assertThat(snapshot.events()).hasSize(ExecutionObservationService.MAX_EVENTS);
        assertThat(snapshot.events()).extracting(event -> event.sequence()).isSorted().doesNotHaveDuplicates();
        assertThat(snapshot.events()).filteredOn(event -> event.type().equals("STEP_READY")).hasSize(2);
        assertThat(snapshot.events()).extracting(event -> event.type())
                .contains("HTTP_START", "TRANSACTION_COMMIT", "HTTP_END");
        assertThat(snapshot.droppedEvents()).isPositive();
    }

    @Test
    void evictsOldFinishedCapturesInsteadOfGrowingWithoutLimit() {
        ExecutionObservationService observations = new ExecutionObservationService();
        UUID oldest = UUID.randomUUID();
        observations.start(oldest, "GET /api/blocks");
        observations.finish(200);
        for (int index = 0; index < 20; index++) {
            observations.start(UUID.randomUUID(), "GET /api/blocks");
            observations.finish(200);
        }
        assertThatThrownBy(() -> observations.get(oldest)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void abandonedPauseTimesOutAndReleasesItsRequestThread() throws Exception {
        ExecutionObservationService observations = new ExecutionObservationService(Duration.ofMillis(40));
        UUID identifier = UUID.randomUUID();
        try (java.util.concurrent.ExecutorService executor = Executors.newSingleThreadExecutor()) {
            java.util.concurrent.Future<?> request = executor.submit(() -> {
                observations.start(identifier, "POST /api/blocks", true);
                try {
                    observations.checkpoint("TEST", "Pausa", "No operator will resume this request.");
                } finally {
                    observations.finish(408);
                }
            });
            assertThatThrownBy(() -> request.get(3, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(DebugExecutionCancelledException.class);
        }
        assertThat(observations.get(identifier).cancelled()).isTrue();
        assertThat(observations.get(identifier).finished()).isTrue();
        assertThat(observations.get(identifier).pausedNanos()).isPositive();
    }
}
