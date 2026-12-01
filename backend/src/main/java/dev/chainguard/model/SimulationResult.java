package dev.chainguard.model;

import java.util.UUID;

public record SimulationResult(
        UUID operationId,
        Block originalBlock,
        Block alteredBlock,
        ValidationReport originalVerification,
        ValidationReport simulatedVerification) {}
