package dev.chainguard.model;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** One context per request/application operation; never shared between threads. */
public final class TraceContext {
    private final UUID id = UUID.randomUUID();
    private final Instant timestamp = Instant.now();
    private final String kind;
    private final List<TraceEvent> events = new ArrayList<>();

    public TraceContext(String kind) {
        this.kind = kind;
    }

    public <T> T measure(
            Long blockIndex,
            String algorithm,
            String type,
            Map<String, String> safeDetails,
            Supplier<T> action,
            Predicate<T> successful) {
        Instant startedAt = Instant.now();
        long start = System.nanoTime();
        boolean success = false;
        Span span = GlobalOpenTelemetry.getTracer("dev.chainguard.cryptography")
                .spanBuilder("crypto." + type.toLowerCase(java.util.Locale.ROOT))
                .setAttribute("chainguard.operation.id", id.toString())
                .setAttribute("crypto.algorithm", algorithm)
                .setAttribute("crypto.operation", type)
                .startSpan();
        if (blockIndex != null) {
            span.setAttribute("chainguard.block.index", blockIndex);
        }
        // The Java agent supplies the current HTTP/JDBC trace. Without it, the API is a no-op.
        try (Scope scope = span.makeCurrent()) {
            T result = action.get();
            success = successful.test(result);
            return result;
        } finally {
            long elapsed = System.nanoTime() - start;
            span.setAttribute("crypto.success", success);
            span.setAttribute("crypto.duration_ns", elapsed);
            if (!success) {
                // Exception messages/arguments may contain secrets; they are deliberately omitted.
                span.setStatus(StatusCode.ERROR, "Cryptographic operation failed");
            }
            span.end();
            events.add(
                    new TraceEvent(
                            UUID.randomUUID(),
                            id,
                            events.size(),
                            blockIndex,
                            algorithm,
                            type,
                            success,
                            elapsed,
                            startedAt,
                            Map.copyOf(safeDetails)));
        }
    }

    public UUID id() {
        return id;
    }

    public Instant timestamp() {
        return timestamp;
    }

    public String kind() {
        return kind;
    }

    public List<TraceEvent> events() {
        return List.copyOf(events);
    }
}
