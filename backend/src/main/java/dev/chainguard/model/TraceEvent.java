package dev.chainguard.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record TraceEvent(
        UUID id,
        UUID operationId,
        int sequence,
        Long blockIndex,
        String algorithm,
        String operationType,
        boolean success,
        long durationNanos,
        Instant timestamp,
        Map<String, String> details) {}
